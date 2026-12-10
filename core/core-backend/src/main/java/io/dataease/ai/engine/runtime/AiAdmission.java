package io.dataease.ai.engine.runtime;

import io.dataease.ai.dao.entity.CoreAiSetting;
import io.dataease.ai.dao.repository.CoreAiSettingRepository;
import io.dataease.ai.support.AiErrors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.*;

/** Whole foreground attempts. All Redis keys use the same cluster hash slot. */
@Component
public class AiAdmission {
    public record State(long revision, String name) { }
    // The session registry already bounds a node to 200 active conversations. Apply the same bound
    // to waiting attempts across the deployment, including direct SDK calls without a conversation.
    private static final int MAX_WAITING = 200;
    private static final long LEASE_MS = 15000;
    private int capacity;
    private final Map<String, Ticket> local = new LinkedHashMap<>();
    private final Map<String, Ticket> leased = new java.util.concurrent.ConcurrentHashMap<>();
    private final boolean cluster;
    private final StringRedisTemplate redis;
    private final CoreAiSettingRepository settings;
    private String updating;
    private long appliedRevision = -1;
    private final List<String> keys;
    private final org.springframework.transaction.support.TransactionTemplate transactions;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;
    private static final String SCRIPT = """
            local t=redis.call('TIME'); local now=t[1]*1000+math.floor(t[2]/1000)
            local op=ARGV[1]; local rev=tonumber(ARGV[2]); local p=KEYS[1]
            if redis.call('EXISTS',p)==0 then
              redis.call('HSET',p,'state','RECOVERING','ready',now+15000,'revision',rev,'epoch',ARGV[#ARGV])
            end
            local state=redis.call('HGET',p,'state'); local epoch=redis.call('HGET',p,'epoch')
            local intact=redis.call('ZSCORE',KEYS[2],'__sentinel:'..epoch) and redis.call('ZSCORE',KEYS[3],'__sentinel:'..epoch) and redis.call('ZSCORE',KEYS[4],'__sentinel:'..epoch) and redis.call('ZSCORE',KEYS[5],'__sentinel:'..epoch)
            if not intact and state~='RECOVERING' then
              redis.call('HSET',p,'state','RECOVERING','ready',now+15000); state='RECOVERING'
            end
            if op=='state' then return state..':'..redis.call('HGET',p,'revision') end
            if op=='release' then
              if ARGV[4]~=epoch then return 'STALE' end
              redis.call('ZREM',KEYS[2],ARGV[3]); redis.call('ZREM',KEYS[3],ARGV[3]); redis.call('ZREM',KEYS[4],ARGV[3]); redis.call('ZREM',KEYS[5],ARGV[3]); return 'OK'
            end
            if op=='renew' then
              if state=='RECOVERING' or ARGV[3]~=epoch then return 'STALE' end
              local id=ARGV[4]; local untilTime=now+tonumber(ARGV[5])
              local expiry=tonumber(redis.call('ZSCORE',KEYS[2],id))
              if expiry and expiry>now then redis.call('ZADD',KEYS[2],untilTime,id); return 'OK' end
              local waiting=tonumber(redis.call('ZSCORE',KEYS[4],id))
              local deadline=tonumber(redis.call('ZSCORE',KEYS[5],id))
              if not waiting or waiting<=now or not deadline or deadline<=now then return 'STALE' end
              redis.call('ZADD',KEYS[4],math.min(deadline,untilTime),id); return 'OK'
            end
            if op=='recover' then
              if state=='ACTIVE' and tonumber(redis.call('HGET',p,'revision'))~=rev then
                redis.call('HSET',p,'state','UPDATING','ready',now); return 'NEEDS_DB'
              end
              if (state=='RECOVERING' or state=='UPDATING') and now>=tonumber(redis.call('HGET',p,'ready')) then return 'NEEDS_DB' end
              return 'WAIT'
            end
            if op=='recover_locked' then
              if (state~='RECOVERING' and state~='UPDATING') or now<tonumber(redis.call('HGET',p,'ready')) then return 'WAIT' end
              if state=='RECOVERING' then
                epoch=ARGV[#ARGV]; redis.call('DEL',KEYS[2],KEYS[3],KEYS[4],KEYS[5])
                redis.call('ZADD',KEYS[2],'+inf','__sentinel:'..epoch); redis.call('ZADD',KEYS[3],'+inf','__sentinel:'..epoch); redis.call('ZADD',KEYS[4],'+inf','__sentinel:'..epoch); redis.call('ZADD',KEYS[5],'+inf','__sentinel:'..epoch)
              end
              redis.call('HSET',p,'state','ACTIVE','revision',rev,'epoch',epoch,'capacity',ARGV[3]); redis.call('HDEL',p,'owner'); return 'OK'
            end
            if op=='assert_owner' then
              if state~='UPDATING' or redis.call('HGET',p,'owner')~=ARGV[3] then return 'BLOCKED' end
              return 'OK'
            end
            if op=='finish' then
              if state~='UPDATING' or redis.call('HGET',p,'owner')~=ARGV[3] then return 'BLOCKED' end
              redis.call('HSET',p,'state','ACTIVE','revision',rev,'capacity',ARGV[4]); redis.call('HDEL',p,'owner'); return 'OK'
            end
            local id=ARGV[3]
            if op=='poll' and (epoch~=ARGV[4] or state=='RECOVERING') then return 'STALE' end
            if op~='poll' and (state~='ACTIVE' or tonumber(redis.call('HGET',p,'revision'))~=rev) then return 'BLOCKED' end
            if op=='begin' then
              redis.call('HSET',p,'state','UPDATING','owner',id,'ready',now+60000); return 'OK'
            end
            redis.call('ZREMRANGEBYSCORE',KEYS[2],'-inf',now)
            for _,expired in ipairs(redis.call('ZRANGEBYSCORE',KEYS[4],'-inf',now)) do
              redis.call('ZREM',KEYS[3],expired); redis.call('ZREM',KEYS[4],expired); redis.call('ZREM',KEYS[5],expired)
            end
            local cap=tonumber(redis.call('HGET',p,'capacity'))
            local free=cap and redis.call('ZCARD',KEYS[2])-1<cap
            if op=='enter' then
              if cap~=tonumber(ARGV[5]) then return 'BLOCKED' end
              if free and redis.call('ZCARD',KEYS[3])==1 then
                redis.call('ZADD',KEYS[2],now+tonumber(ARGV[6]),id); return 'RUN:'..epoch
              end
              if tonumber(ARGV[4])<=0 or redis.call('ZCARD',KEYS[3])-1>=tonumber(ARGV[7]) then return 'FULL' end
              redis.call('ZADD',KEYS[3],redis.call('HINCRBY',p,'sequence',1),id)
              redis.call('ZADD',KEYS[4],now+math.min(tonumber(ARGV[4]),tonumber(ARGV[6])),id)
              redis.call('ZADD',KEYS[5],now+tonumber(ARGV[4]),id); return 'WAIT:'..epoch
            end
            if op=='poll' then
              local deadline=tonumber(redis.call('ZSCORE',KEYS[5],id))
              if not deadline then return 'EXPIRED' end
              redis.call('ZADD',KEYS[4],math.min(deadline,now+tonumber(ARGV[5])),id)
              if state~='ACTIVE' or not free or redis.call('ZRANK',KEYS[3],id)~=0 then return 'WAIT' end
              redis.call('ZREM',KEYS[3],id); redis.call('ZREM',KEYS[4],id); redis.call('ZREM',KEYS[5],id)
              redis.call('ZADD',KEYS[2],now+tonumber(ARGV[5]),id); return 'RUN'
            end
            return 'BLOCKED'
            """;
    public AiAdmission(@Value("${spring.cache.type:ehcache}") String cache,
                       @Value("${spring.profiles.active:standalone}") String profiles,
                       ObjectProvider<RedisConnectionFactory> factories, CoreAiSettingRepository settings,
                       @Value("${dataease.ai.namespace:}") String namespace,
                       org.springframework.transaction.PlatformTransactionManager manager) {
        cluster = "redis".equalsIgnoreCase(cache) || Arrays.asList(profiles.split(",")).contains("distributed");
        RedisConnectionFactory factory = factories.getIfAvailable();
        redis = factory == null ? null : new StringRedisTemplate(factory);
        this.settings = settings;
        String prefix = namespace.matches("[A-Za-z0-9_-]{1,64}") ? "de:ai:{" + namespace + ":admission}:" : null;
        keys = prefix == null ? List.of() : List.of(prefix + "policy-v2", prefix + "running", prefix + "waiting", prefix + "expires", prefix + "wait-deadline");
        transactions = new org.springframework.transaction.support.TransactionTemplate(manager);
        transactions.setTimeout(30);
    }
    private String run(String operation, CoreAiSetting s, String... rest) {
        if (redis == null || keys.isEmpty()) throw AiErrors.error("policy_blocked");
        List<String> args = new ArrayList<>(List.of(operation, s.getRevision().toString())); args.addAll(List.of(rest)); args.add(UUID.randomUUID().toString());
        try { return redis.execute(new DefaultRedisScript<>(SCRIPT, String.class), keys, args.toArray()); }
        catch (Exception e) { throw AiErrors.error("policy_blocked"); }
    }
    public State state(CoreAiSetting s) {
        if (!cluster) { synchronized (this) { if (appliedRevision < 0) appliedRevision = s.getRevision(); return new State(appliedRevision, updating == null ? "ACTIVE" : "UPDATING"); } }
        try { String[] parts = run("state", s).split(":"); long applied = Long.parseLong(parts[1]); return new State(applied, "ACTIVE".equals(parts[0]) && applied != s.getRevision() ? "BLOCKED" : parts[0]); }
        catch (RuntimeException e) { return new State(0, "BLOCKED"); }
    }
    public String beginUpdate(CoreAiSetting s) {
        String owner = UUID.randomUUID().toString();
        if (cluster) { if (!"OK".equals(run("begin", s, owner))) throw AiErrors.error("policy_blocked"); }
        else synchronized (this) { if (updating != null) throw AiErrors.error("conflict"); updating = owner; }
        return owner;
    }
    /** 必须在配置事务 CAS 已实际执行并持有配置行锁后调用。 */
    public void assertUpdateOwner(String owner, CoreAiSetting s) {
        if (cluster) { if (!"OK".equals(run("assert_owner", s, owner))) throw AiErrors.error("policy_blocked"); }
        else synchronized (this) { if (!Objects.equals(owner, updating)) throw AiErrors.error("conflict"); }
    }
    public void finishUpdate(String owner, CoreAiSetting current, boolean committed) {
        if (cluster) { if (!"OK".equals(run("finish", current, owner, current.getInteractiveConcurrency().toString()))) throw AiErrors.error("policy_blocked"); }
        else synchronized (this) { if (Objects.equals(owner, updating)) { appliedRevision = current.getRevision(); capacity = current.getInteractiveConcurrency(); updating = null; } }
    }
    public final class Ticket implements AutoCloseable {
        private final CoreAiSetting settings;
        private final String id = UUID.randomUUID().toString();
        private final long acceptedAt, queueDeadline, duration;
        private String epoch;
        private volatile long startedAt, leaseUntil;
        private volatile boolean closed;
        private Ticket(CoreAiSetting settings) {
            this.settings = settings;
            acceptedAt = System.currentTimeMillis();
            queueDeadline = acceptedAt + 1000L * settings.getInteractiveMaxWaitSeconds();
            duration = 1000L * settings.getInteractiveTimeoutSeconds();
        }
        public long acceptedAt() { return acceptedAt; }
        public long queueDeadline() { return queueDeadline; }
        public long startedAt() { return startedAt; }
        public long deadline() { return startedAt == 0 ? queueDeadline : startedAt + duration; }
        private void start(long beforeAcquire) {
            startedAt = beforeAcquire;
            if (cluster) leaseUntil = beforeAcquire + LEASE_MS;
        }
        public synchronized boolean tryStart() {
            if (closed) throw AiErrors.error("cancelled");
            if (startedAt != 0) { check(); return true; }
            long now = System.currentTimeMillis();
            if (now >= queueDeadline) throw AiErrors.error("interactive_queue_timeout");
            if (cluster) {
                String result = run("poll", settings, id, epoch, "" + LEASE_MS);
                if ("RUN".equals(result)) start(now);
                else if ("WAIT".equals(result)) leaseUntil = now + LEASE_MS;
                else throw AiErrors.error("EXPIRED".equals(result) && System.currentTimeMillis() >= queueDeadline ? "interactive_queue_timeout" : "policy_blocked");
            } else synchronized (AiAdmission.this) {
                retire(now);
                if (!local.containsKey(id)) throw AiErrors.error("interactive_queue_timeout");
                if (updating == null && local.values().stream().filter(t -> t.startedAt != 0).count() < capacity
                        && local.values().stream().filter(t -> t.startedAt == 0).findFirst().orElse(null) == this) start(now);
            }
            return startedAt != 0;
        }
        public void check() {
            long now = System.currentTimeMillis();
            if (closed) throw AiErrors.error("cancelled");
            if (startedAt != 0 && now >= deadline()) throw AiErrors.error("execution_timeout");
            if (cluster && startedAt != 0 && now >= leaseUntil) throw AiErrors.error("policy_blocked");
        }
        @Override public synchronized void close() {
            if (closed) return;
            closed = true; leased.remove(id);
            if (!cluster) { synchronized (AiAdmission.this) { local.remove(id); } }
            else try { run("release", settings, id, epoch); } catch (RuntimeException unavailable) { /* finite lease or wait */ }
        }
    }
    private void retire(long now) {
        local.values().removeIf(t -> t.closed || now >= t.deadline());
    }
    public Ticket enter(CoreAiSetting s) {
        return transactions.execute(tx -> {
            // Model and organization writes also advance this row, even when the capacity revision stays unchanged.
            // Hold its read lock until the local or shared queue has accepted this exact snapshot.
            CoreAiSetting current = settings.admissionPolicy(s.getRowVersion()).orElseThrow(() -> AiErrors.error("scope_changed"));
            if (!Objects.equals(current.getRevision(), s.getRevision())
                    || !Objects.equals(current.getInteractiveConcurrency(), s.getInteractiveConcurrency())
                    || !Objects.equals(current.getInteractiveMaxWaitSeconds(), s.getInteractiveMaxWaitSeconds()))
                throw AiErrors.error("policy_blocked");
            if (cluster) {
                var t = new Ticket(s);
                String result = run("enter", s, t.id, "" + (t.queueDeadline - t.acceptedAt), "" + s.getInteractiveConcurrency(), "" + LEASE_MS, "" + MAX_WAITING);
                if (result == null || !result.contains(":")) throw AiErrors.error("FULL".equals(result) ? "interactive_queue_full" : "policy_blocked");
                t.epoch = result.substring(result.indexOf(':') + 1);
                if (result.startsWith("RUN:")) t.start(t.acceptedAt);
                else t.leaseUntil = t.acceptedAt + LEASE_MS;
                // Keep queue ownership independent of slow resource checks. Renewal never promotes a waiter.
                leased.put(t.id, t);
                return t;
            }
            synchronized (this) {
                if (updating != null) throw AiErrors.error("policy_blocked");
                capacity = current.getInteractiveConcurrency(); appliedRevision = current.getRevision();
                Ticket t = new Ticket(s); retire(t.acceptedAt);
                long queued = local.values().stream().filter(x -> x.startedAt == 0).count();
                if (queued == 0 && local.size() < capacity) t.start(t.acceptedAt);
                else if (s.getInteractiveMaxWaitSeconds() == 0 || queued >= MAX_WAITING) throw AiErrors.error("interactive_queue_full");
                local.put(t.id, t); return t;
            }
        });
    }
    @Scheduled(fixedDelay = 2500)
    public void renew() {
        for (var t : leased.values()) synchronized (t) {
            long now = System.currentTimeMillis();
            if (t.closed || now >= t.deadline() || now >= t.leaseUntil) { leased.remove(t.id); continue; }
            try {
                if ("OK".equals(run("renew", t.settings, t.epoch, t.id, "" + LEASE_MS))) t.leaseUntil = now + LEASE_MS;
                else t.leaseUntil = now;
            } catch (RuntimeException unavailable) { /* Fail closed at the last confirmed lease. */ }
        }
    }
    @Scheduled(fixedDelay = 10000)
    public void recover() {
        if (!cluster) return;
        settings.findById(1L).ifPresent(s -> {
            try {
                if (!"NEEDS_DB".equals(run("recover", s))) return;
                transactions.executeWithoutResult(tx -> {
                    CoreAiSetting before = settings.findById(1L).orElseThrow();
                    int changed = em.createQuery("update CoreAiSetting s set s.rowVersion = s.rowVersion + 1 where s.id = 1 and s.rowVersion = :v")
                            .setParameter("v", before.getRowVersion()).executeUpdate();
                    if (changed != 1) throw AiErrors.error("conflict");
                    em.refresh(before);
                    run("recover_locked", before, before.getInteractiveConcurrency().toString());
                });
            } catch (RuntimeException ignored) { /* 不解除屏障；设置接口持续报告运行状态。 */ }
        });
    }
}

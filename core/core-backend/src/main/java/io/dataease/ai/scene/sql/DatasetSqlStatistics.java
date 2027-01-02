package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.scene.sql.DatasetSqlSampleReader.Profile;
import io.dataease.ai.scene.sql.DatasetSqlSampleReader.Read;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiIdentityScope;
import io.dataease.ai.security.identity.AiOwnerContext;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
import io.dataease.api.ai.conversation.AiConversationDtos.TableEvidence;
import io.dataease.constant.AuthConstant;
import io.dataease.datasource.manage.DataSourceManage;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.PhysicalTableCatalog;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.ServletUtils;
import jakarta.annotation.PreDestroy;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.TransactionException;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.concurrent.*;

/** Optional dataset-sql evidence. Only field tools can populate the cache. */
@Component
final class DatasetSqlStatistics {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final int MAX_PROFILE_BYTES = 2048;
    private final AiAccess access;
    private final AiIdentityScope identities;
    private final AiDatasourceTools metadata;
    private final DataSourceManage physical;
    private final CalciteProvider provider;
    private final ThreadPoolExecutor readers = workers("dataset-sql-sample-");
    private final ThreadPoolExecutor cancellations = workers("dataset-sql-cancel-");
    private final Set<String> busy = ConcurrentHashMap.newKeySet();

    // Only this process and this authorization class can reuse the bounded, already reduced JSON.
    private record Key(AiAccess.Identity owner, String resource, String revision, DatasetSqlSample sample) {}
    private final Cache<Key, String> cache = CacheBuilder.newBuilder()
            .maximumSize(128).expireAfterWrite(2, TimeUnit.MINUTES).build();

    DatasetSqlStatistics(AiAccess access, AiDatasourceTools metadata, DataSourceManage physical, CalciteProvider provider) {
        this.access = access;
        this.identities = new AiIdentityScope(access);
        this.metadata = metadata;
        this.physical = physical;
        this.provider = provider;
    }

    private static ThreadPoolExecutor workers(String name) {
        return new ThreadPoolExecutor(0, 2, 10, TimeUnit.SECONDS, new SynchronousQueue<>(),
                Thread.ofPlatform().daemon().inheritInheritableThreadLocals(false).name(name, 0).factory());
    }

    @PreDestroy
    void close() {
        readers.shutdownNow();
        cancellations.shutdownNow();
    }

    // Request markers are unavailable on the detached tool worker. Do not retain the request or headers.
    static boolean directRequest() {
        return ServletUtils.request() != null && !ServletUtils.isEmbeddedRequest()
                && ServletUtils.getHead(AuthConstant.EMBEDDED_TOKEN_KEY) == null
                && ServletUtils.getHead(AuthConstant.LINK_TOKEN_KEY) == null
                && V3UserUtil.getLink() == null && V3UserUtil.isSysAdmin(V3UserUtil.getUid()) && !V3UserUtil.getProxy().isProxy();
    }

    record Permit(AiAccess.Identity owner, AiAccess.AcceptedUsage usage) {}

    Permit permit() {
        if (!directRequest() || !AiOwnerContext.active(V3UserUtil.getUid())) return null;
        try {
            var owner = access.capture();
            // Only the direct system account is exempt from dataset row, column and masking policies.
            if (!V3UserUtil.isSysAdmin(owner.actor()) || owner.organization() != null || owner.proxy() != null) return null;
            // Detached reads must not recheck user enablement after the question has been accepted.
            return new Permit(owner, access.acceptUsage(owner));
        } catch (AiErrors.Failure unavailable) {
            // This only disables sampling. The conversation checks its own permission independently.
            return null;
        }
    }

    final class Turn {
        private final AiDatasourceTools.Scope scope;
        private final Permit permit;
        private final DatasetSqlLiterals literals;
        private int attempts;
        private int coverageChecks;
        private long remainingMillis = 1500;

        Turn(AiDatasourceTools.Scope scope, Permit permit, DatasetSqlLiterals literals) {
            this.scope = scope;
            this.permit = permit;
            this.literals = literals;
        }

        // The tool runs in a verified owner scope. Keep storage-backed deployment and grant checks
        // on the bounded reader, including when a search walks several unrelated candidates.
        private boolean sameOwner() {
            Long actor = permit.owner().actor();
            return actor.equals(V3UserUtil.getUid()) && AiOwnerContext.active(actor)
                    && AiOwnerContext.organization(actor, null) == null
                    && !V3UserUtil.getProxy().isProxy() && V3UserUtil.getLink() == null;
        }

        private boolean eligible(long deadline) {
            return sameOwner() && !scope.isCross() && !scope.systemNamespace() && attempts < 4 && remainingMillis > 0
                    && !busy.contains(scope.resourceId()) && deadline - System.currentTimeMillis() >= 5000;
        }

        // A registration search may not have opened the physical catalog. The worker always checks
        // the configured namespace, exact base table, columns and grants, even on cache hits.
        String coverage(String original, Runnable active, long deadline) {
            if (coverageChecks >= 2 || cache.size() == 0 || !eligible(deadline)
                    || original.getBytes(StandardCharsets.UTF_8).length > AiToolProtocol.MAX_RESULTS - MAX_PROFILE_BYTES)
                return original;
            try {
                var result = JSON.readTree(original);
                var candidates = result.has("tables") ? result.path("tables") : result.path("candidates");
                var checked = new LinkedHashMap<Key, Profile>();
                for (var candidate : candidates) {
                    if (coverageChecks >= 2 || !eligible(deadline)) break;
                    String table = candidate.path("table").asText("");
                    if (!scope.isCandidate(table)) continue;
                    var key = cache.asMap().keySet().stream()
                            .filter(k -> k.owner().equals(permit.owner()) && k.resource().equals(scope.resourceId())
                                    && k.revision().equals(scope.revision()) && k.sample().table().equals(table))
                            .max(Comparator.comparingInt(k -> k.sample().dateColumns())).orElse(null);
                    if (key == null || scope.ambiguousTable(table, !key.sample().postgres())
                            || !scope.executionNamespace().isEmpty() && !scope.executionNamespace().contains(key.sample().namespace()))
                        continue;
                    coverageChecks++;
                    var profile = fetch(key, active, deadline, Read.COVERAGE, null);
                    if (profile != null) checked.put(key, profile);
                }
                if (!sameOwner()) return original;
                var coverage = JSON.createObjectNode();
                for (var entry : checked.entrySet()) {
                    if (!entry.getValue().json().equals(cache.getIfPresent(entry.getKey()))) continue;
                    var summary = (ObjectNode) JSON.readTree(entry.getValue().json());
                    summary.retain("sampleRows", "months");
                    coverage.set(entry.getKey().sample().table(), summary);
                }
                return coverage.isEmpty() ? original : attach(original, "tableCoverage", coverage.toString());
            } catch (JsonProcessingException invalid) {
                return original;
            }
        }

        boolean literalsEnabled() { return literals != null; }

        String append(AiDatasourceTools.Datasource source, String original, Runnable active, long deadline, TableEvidence named) {
            if (!eligible(deadline) || scope.executionNamespace().size() != 1
                    || original.getBytes(StandardCharsets.UTF_8).length > AiToolProtocol.MAX_RESULTS - MAX_PROFILE_BYTES) return original;
            ObjectNode result;
            try {
                if (!(JSON.readTree(original) instanceof ObjectNode read) || read.has("status")
                        || read.path("fields").isEmpty()) return original;
                result = read;
            } catch (JsonProcessingException invalid) {
                return original;
            }

            active.run();
            var sample = DatasetSqlSample.from(source.type(), scope, result);
            if (sample == null) return original;

            var key = new Key(permit.owner(), source.id(), source.revision(), sample);
            long fieldStop = System.currentTimeMillis() + Read.PROFILE.millis;
            var profile = fetch(key, active, deadline, Read.PROFILE, null);
            if (profile == null) return original;
            if (!profile.cached()) cache.put(key, profile.json());
            String base = attach(original, "sampleProfile", profile.json());
            // Matching has its own cancellable read within the same budget. A timeout cannot erase P0.
            if (literals == null || remainingMillis < Read.MATCH.millis || !eligible(deadline)) return base;
            var projection = literals.projection(sample, result, named);
            if (projection == null || fieldStop - System.currentTimeMillis() < Read.MATCH.millis) return base;
            var matches = fetch(key, active, deadline, Read.MATCH, projection);
            if (!sameOwner() || !profile.json().equals(cache.getIfPresent(key))) return original;
            if (matches == null) return base;
            String combined = attach(base, "literalSupport", matches.json());
            return combined.getBytes(StandardCharsets.UTF_8).length - original.getBytes(StandardCharsets.UTF_8).length
                    <= MAX_PROFILE_BYTES ? combined : base;
        }

        private Profile fetch(Key key, Runnable active, long deadline, Read purpose, DatasetSqlSample projection) {
            active.run();
            attempts++;
            long start = System.currentTimeMillis();
            long stop = Math.min(deadline - 4000, start + Math.min(purpose.millis, remainingMillis));
            var query = new DatasetSqlSampleReader(key.sample(), stop, purpose, literals, projection);
            Profile profile = read(key, permit.usage(), active, stop, query);
            // A cancelled driver can still be rolling back after an explicit denial.
            if (query.denied()) forget(key);
            remainingMillis -= Math.max(0, System.currentTimeMillis() - start);
            active.run();
            if (profile == null || System.currentTimeMillis() >= stop || !sameOwner()) return null;
            return !profile.cached() || profile.json().equals(cache.getIfPresent(key)) ? profile : null;
        }

        private String attach(String original, String name, String json) {
            String extra = ",\"" + name + "\":" + json + "}";
            if (extra.getBytes(StandardCharsets.UTF_8).length > MAX_PROFILE_BYTES) return original;
            // Preserve the already size-checked evidence byte for byte and keep each FieldEvidence unchanged.
            return original.substring(0, original.length() - 1) + extra;
        }
    }

    private DatasourceDTO snapshot(Key key) {
        var source = physical.getCoreDatasource(Long.valueOf(key.resource()));
        if (source == null || !key.resource().equals(String.valueOf(source.getId())) || !key.sample().engine().equals(source.getType())
                || !key.sample().namespace().equals(PhysicalTableCatalog.configuredNamespace(source.getType(), source.getConfiguration())))
            return null;
        var expected = new DatasourceDTO();
        expected.setId(source.getId());
        expected.setType(source.getType());
        expected.setConfiguration(source.getConfiguration());
        return expected;
    }

    // Only immutable inputs cross threads, never the turn's mutable catalog.
    private Profile sample(Key key, DatasetSqlSampleReader query) {
        var resource = new AiDatasourceTools.Scope(key.resource(), key.revision());
        var expected = identities.call(key.owner(), () -> {
            if (query.expired()) return null;
            var source = snapshot(key);
            if (source == null) forget(key);
            else if (!query.expired()) metadata.authorize(resource);
            return source;
        });
        if (expected == null || query.expired()) return null;
        Profile profile;
        try {
            profile = query.read(provider, expected, () -> cache.getIfPresent(key));
        } catch (SQLException | RuntimeException unavailable) {
            // Keep driver diagnostics out of tool results. Resource authorization failures propagate separately.
            profile = null;
        } finally {
            if (query.denied()) forget(key);
        }
        // A completed match can still deliver the earlier profile even when there are no hits.
        if (query.expired() || query.denied() || profile == null && !query.matching()) return null;
        identities.call(key.owner(), () -> metadata.authorize(resource));
        return profile;
    }

    // A failed grant or structure check also invalidates other projections of this table.
    private void forget(Key key) {
        cache.asMap().keySet().removeIf(k -> k.owner().equals(key.owner()) && k.resource().equals(key.resource())
                && k.revision().equals(key.revision()) && k.sample().table().equals(key.sample().table()));
    }

    private Profile read(Key key, AiAccess.AcceptedUsage usage, Runnable active, long stop, DatasetSqlSampleReader query) {
        Future<Profile> future;
        try {
            future = readers.submit(() -> {
                if (query.expired() || !busy.add(key.resource())) return null;
                try {
                    return access.withAcceptedUsage(usage, () -> sample(key, query));
                } catch (AiErrors.Failure | SecurityException denied) {
                    forget(key);
                    throw denied;
                } catch (DataAccessException | TransactionException unavailable) {
                    return null;
                } finally {
                    busy.remove(key.resource());
                }
            });
        } catch (RejectedExecutionException full) {
            return null;
        }
        try {
            while (true) {
                active.run();
                long wait = stop - System.currentTimeMillis();
                if (wait <= 0) return null;
                try {
                    return future.get(Math.min(50, wait), TimeUnit.MILLISECONDS);
                } catch (TimeoutException pending) {
                    // Check the foreground lease and cancellation while a driver is blocked.
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw AiErrors.error("cancelled");
        } catch (ExecutionException failed) {
            if (failed.getCause() instanceof Error error) throw error;
            if (failed.getCause() instanceof RuntimeException denied) throw denied;
            throw AiErrors.error("upstream_failed");
        } finally {
            if (future.cancel(true)) query.cancel(cancellations);
        }
    }
}

package io.dataease.ai.scene.sql;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.scene.sql.DatasetSqlSampleReader.Profile;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiIdentityScope;
import io.dataease.ai.security.identity.AiOwnerContext;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.tool.datasource.AiDatasourceTools;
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
import java.util.Set;
import java.util.concurrent.*;

/** Optional, SQL-editor-only evidence. Never invoked by directory, preview or shared metadata operations. */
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
        private int attempts;
        private long remainingMillis = 1500;

        Turn(AiDatasourceTools.Scope scope, Permit permit) {
            this.scope = scope;
            this.permit = permit;
        }

        String append(AiDatasourceTools.Datasource source, String original, Runnable active, long deadline) {
            if (!AiOwnerContext.active(permit.owner().actor()) || V3UserUtil.getProxy().isProxy() || V3UserUtil.getLink() != null
                    || scope.isCross() || scope.systemNamespace() || scope.executionNamespace().size() != 1
                    || attempts >= 4 || remainingMillis <= 0 || busy.contains(source.id())
                    || original.getBytes(StandardCharsets.UTF_8).length > AiToolProtocol.MAX_RESULTS - MAX_PROFILE_BYTES
                    || deadline - System.currentTimeMillis() < 5000) return original;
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
            attempts++;
            long start = System.currentTimeMillis();
            long stop = Math.min(deadline - 4000, start + Math.min(900, remainingMillis));
            Profile profile = read(key, permit.usage(), active, stop);
            remainingMillis -= Math.max(0, System.currentTimeMillis() - start);
            active.run();
            if (profile == null || System.currentTimeMillis() >= stop) return original;
            String extra = ",\"sampleProfile\":" + profile.json() + "}";
            if (extra.getBytes(StandardCharsets.UTF_8).length > MAX_PROFILE_BYTES) return original;
            if (!profile.cached()) cache.put(key, profile.json());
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

    // Only immutable identity and resource coordinates cross threads, never the turn's mutable catalog.
    private Profile sample(Key key, DatasetSqlSampleReader query) {
        var resource = new AiDatasourceTools.Scope(key.resource(), key.revision());
        var expected = identities.call(key.owner(), () -> {
            if (query.expired()) return null;
            var source = snapshot(key);
            if (source != null && !query.expired()) metadata.authorize(resource);
            return source;
        });
        if (expected == null || query.expired()) return null;
        Profile profile;
        try {
            profile = query.read(provider, expected, () -> cache.getIfPresent(key));
        } catch (SQLException | RuntimeException unavailable) {
            // Keep driver diagnostics out of tool results. Resource authorization failures propagate separately.
            return null;
        }
        if (profile == null || query.expired()) return null;
        identities.call(key.owner(), () -> metadata.authorize(resource));
        return profile;
    }

    private Profile read(Key key, AiAccess.AcceptedUsage usage, Runnable active, long stop) {
        var query = new DatasetSqlSampleReader(key.sample(), stop);
        Future<Profile> future;
        try {
            future = readers.submit(() -> {
                if (query.expired() || !busy.add(key.resource())) return null;
                try {
                    return access.withAcceptedUsage(usage, () -> sample(key, query));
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

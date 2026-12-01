import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.manage.DataSourceManage;
import io.dataease.datasource.manage.DatasourceMetadataAccess;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.resource.DatabaseResourceMoveGuard;
import org.h2.jdbcx.JdbcDataSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;

import static org.mockito.Mockito.*;

/** Real Spring transaction and H2 guard. The external datasource and cleanup are synthetic. */
public class DatasourceDeletionRegression {
    public static void main(String[] args) throws Exception {
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:delete_move;DB_CLOSE_DELAY=-1");
        var jdbc = new JdbcTemplate(db);
        jdbc.execute("create table core_resource_move_guard(id int primary key, revision bigint not null)");
        jdbc.update("insert into core_resource_move_guard values(1,0)");
        var service = new DatasourceServer();
        var repos = mock(CoreDatasourceRepository.class);
        var metadata = mock(DatasourceMetadataAccess.class);
        var manager = mock(DataSourceManage.class);
        var external = mock(CalciteProvider.class);
        CanvasFilingRegression.field(service, "resourceMoveGuard", new DatabaseResourceMoveGuard(jdbc));
        CanvasFilingRegression.field(service, "coreDatasourceRepository", repos);
        CanvasFilingRegression.field(service, "dataSourceManage", manager);
        CanvasFilingRegression.field(service, "calciteProvider", external);
        CanvasFilingRegression.field(service, "datasourceMetadataAccess", metadata);
        var proxy = new ProxyFactory(service);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(new DataSourceTransactionManager(db), new AnnotationTransactionAttributeSource()));
        var server = (DatasourceServer) proxy.getProxy();
        var ds = new CoreDatasource(); ds.setId(12L); ds.setType("mysql");
        List<String> steps = new ArrayList<>();
        Runnable requireLock = () -> {
            if (!TransactionSynchronizationManager.isActualTransactionActive()
                    || jdbc.queryForObject("select revision from core_resource_move_guard", Long.class) != 1L) {
                throw new AssertionError("the transaction must own the guard before cleanup");
            }
        };
        when(repos.findAll(any(Specification.class))).thenAnswer(call -> {
            requireLock.run(); steps.add("enumerate"); return List.of(ds);
        });
        when(manager.getDatasource(12L)).thenAnswer(call -> {
            requireLock.run(); steps.add("lookup"); return ds;
        });
        doAnswer(call -> { requireLock.run(); steps.add("metadata"); return null; })
                .when(metadata).deleteDatasource(12L);
        doAnswer(call -> { requireLock.run(); steps.add("external"); return null; })
                .when(external).delete(ds);
        server.delete(7L, true);
        if (!steps.equals(List.of("enumerate", "lookup", "metadata", "external"))) throw new AssertionError(steps);
        jdbc.update("update core_resource_move_guard set revision=0");
        steps.clear();
        doAnswer(call -> { requireLock.run(); throw new IllegalStateException("cleanup failed"); })
                .when(external).delete(ds);
        try {
            server.delete(12L, false);
            throw new AssertionError("expected cleanup failure");
        } catch (IllegalStateException expected) {
            if (!"cleanup failed".equals(expected.getMessage())) throw expected;
        }
        if (!steps.equals(List.of("lookup", "metadata"))
                || jdbc.queryForObject("select revision from core_resource_move_guard", Long.class) != 0L) {
            throw new AssertionError("guard update must roll back");
        }
        System.out.println("PASS datasource organization enumeration, synchronous external cleanup, rollback under one structure lock");
    }
}

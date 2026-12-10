import com.querydsl.core.Tuple;
import com.querydsl.core.types.Predicate;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.material.MaterialLifecycle;
import io.dataease.api.material.MaterialResourceAccess;
import io.dataease.api.material.dto.MaterialContext;
import io.dataease.api.visualization.request.DataVisualizationBaseRequest;
import io.dataease.chart.manage.ChartViewManege;
import io.dataease.config.MaterialInheritanceAspect;
import io.dataease.dao.auto.entity.QCoreChartView;
import io.dataease.dao.auto.entity.DataVisualizationInfo;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.i18n.Translator;
import io.dataease.resource.ConsistentResourcePermissionRead;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.utils.IDUtils;
import io.dataease.utils.SnowFlake;
import io.dataease.visualization.dao.auto.mapper.DataVisualizationInfoRepository;
import io.dataease.visualization.manage.CoreVisualizationManage;
import io.dataease.visualization.manage.VisualizationLinkJumpManage;
import io.dataease.visualization.manage.VisualizationLinkageManage;
import io.dataease.visualization.server.DataVisualizationServer;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.NameMatchTransactionAttributeSource;
import org.springframework.transaction.interceptor.RuleBasedTransactionAttribute;
import org.springframework.transaction.interceptor.TransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.Mockito.*;

/** Exercise the real copy entry point and material aspect in the advisor order observed in production. */
public class CanvasCopyTransactionRegression {
    public static void main(String[] args) throws Exception {
        new Translator().setMessageSource(new StaticMessageSource());
        new IDUtils().setSnowFlake(new SnowFlake(1, 1));
        var source = new DriverManagerDataSource("jdbc:h2:mem:copy_tx;DB_CLOSE_DELAY=-1") {
            @Override
            public Connection getConnection() throws SQLException {
                var connection = super.getConnection();
                connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
                return connection;
            }
        };
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("create table copy_fixture (id bigint primary key, pid bigint)");
        var manager = new DataSourceTransactionManager(source);
        var reader = new ConsistentResourcePermissionRead(manager, mock(ResourceMoveGuard.class), jdbc);
        var lifecycle = mock(MaterialLifecycle.class);
        var provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(lifecycle);
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(1).run();
            return null;
        }).when(lifecycle).inherit(eq(Set.of(33L)), any());
        var access = mock(MaterialResourceAccess.class);
        when(access.authorize(any(MaterialContext.class), eq(true))).thenAnswer(invocation -> reader.consistent(() -> {
            MaterialContext context = invocation.getArgument(0);
            if (!Long.valueOf(10L).equals(context.getResourceId())) {
                throw DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden");
            }
            return Set.of(33L);
        }));
        var aspect = new MaterialInheritanceAspect(provider, access);

        var target = new DataVisualizationServer();
        var repository = mock(DataVisualizationInfoRepository.class);
        when(repository.findById(10L)).thenReturn(Optional.of(new DataVisualizationInfo()));
        var copies = mock(CoreVisualizationManage.class);
        when(copies.preInnerSave(any())).thenAnswer(invocation -> {
            DataVisualizationInfo copy = invocation.getArgument(0);
            jdbc.update("insert into copy_fixture values (?, ?)", copy.getId(), copy.getPid());
            return copy.getId();
        });
        CanvasFilingRegression.field(target, "dataVisualizationInfoRepository", repository);
        CanvasFilingRegression.field(target, "coreVisualizationManage", copies);
        CanvasFilingRegression.field(target, "chartViewManege", mock(ChartViewManege.class));
        var query = mock(JPAQueryFactory.class);
        var charts = mock(JPAQuery.class);
        var chart = QCoreChartView.coreChartView;
        when(query.select(chart.id, chart.copyFrom)).thenReturn(charts);
        when(charts.from(chart)).thenReturn(charts);
        when(charts.where(any(Predicate.class))).thenReturn(charts);
        when(charts.fetch()).thenReturn(List.<Tuple>of());
        CanvasFilingRegression.field(target, "queryFactory", query);
        CanvasFilingRegression.field(target, "visualizationLinkageManage", mock(VisualizationLinkageManage.class));
        CanvasFilingRegression.field(target, "visualizationLinkJumpManage", mock(VisualizationLinkJumpManage.class));

        var oldAttributes = new NameMatchTransactionAttributeSource();
        oldAttributes.addTransactionalMethod("copy", new RuleBasedTransactionAttribute());
        var old = proxy(target, aspect, manager, oldAttributes);
        expect(ErrorCategory.FORBIDDEN, () -> old.copy(request(11L)));
        verifyNoInteractions(copies, lifecycle);

        var current = proxy(target, aspect, manager, new AnnotationTransactionAttributeSource());
        expect(ErrorCategory.FORBIDDEN, () -> current.copy(request(11L)));
        verifyNoInteractions(copies, lifecycle);
        long legacyId = Long.parseLong(old.copy(request(10L)));
        if (jdbc.queryForObject("select pid from copy_fixture where id = ?", Long.class, legacyId) != -1L)
            throw new AssertionError("RR copy must commit as a provisional draft");
        clearInvocations(lifecycle);
        long id = Long.parseLong(current.copy(request(10L)));
        long parent = jdbc.queryForObject("select pid from copy_fixture where id = ?", Long.class, id);
        if (parent != -1L) throw new AssertionError("copy must commit as a provisional draft");
        verify(lifecycle).inherit(eq(Set.of(33L)), any());
        System.out.println("PASS default-RR canvas copy: RR allowed, denied before copy, RC material authorization and provisional commit");
    }

    private static DataVisualizationServer proxy(DataVisualizationServer target, MaterialInheritanceAspect aspect,
                                                  DataSourceTransactionManager manager, TransactionAttributeSource attributes) {
        var proxy = new AspectJProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAspect(aspect);
        proxy.addAdvice(0, new TransactionInterceptor(manager, attributes));
        return proxy.getProxy();
    }

    private static DataVisualizationBaseRequest request(long id) {
        var request = new DataVisualizationBaseRequest();
        request.setId(id);
        request.setName("copy regression");
        return request;
    }

    private static void expect(ErrorCategory category, Runnable operation) {
        try {
            operation.run();
            throw new AssertionError("expected " + category);
        } catch (DEException error) {
            if (error.getCategory() != category) throw error;
        }
    }
}

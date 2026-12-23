package io.dataease.resource;

import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.operation.manage.CoreOptRecentManage;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.resource.move.ResourceMoveCoordinator;
import io.dataease.resource.move.ResourceMoveCommand;
import io.dataease.resource.move.ResourceMovePlan;
import io.dataease.resource.move.ResourceMovePermissionProvider;
import org.h2.jdbcx.JdbcDataSource;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.mockito.Mockito.*;

public class ConcurrentMoveRegression {
    public static void main(String[] args) throws Exception {
        JdbcDataSource db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:concurrent_move;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000");
        LocalContainerEntityManagerFactoryBean config = new LocalContainerEntityManagerFactoryBean();
        config.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        config.setDataSource(db);
        config.setManagedTypes(org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes.of(
                io.dataease.dao.auto.entity.CoreDatasetGroup.class.getName(),
                io.dataease.dao.auto.entity.PerBusiResource.class.getName()));
        config.setJpaPropertyMap(java.util.Map.of("hibernate.hbm2ddl.auto", "create-drop"));
        config.afterPropertiesSet();
        new Translator().setMessageSource(new StaticMessageSource());
        new io.dataease.license.utils.CommonBeanFactory().setApplicationContext(
                mock(org.springframework.context.ApplicationContext.class));
        try (var factory = config.getObject(); var pool = Executors.newFixedThreadPool(2)) {
            JdbcTemplate jdbc = new JdbcTemplate(db);
            jdbc.execute("create table core_resource_move_guard(id int primary key, revision bigint not null)");
            jdbc.update("insert into core_resource_move_guard values(1,0)");
            jdbc.update("insert into core_dataset_group(id,pid,node_type,name) values(10,0,'folder','A'),(20,0,'folder','B')");
            var tm = new JpaTransactionManager(factory);
            tm.setDataSource(db);
            var guard = new DatabaseResourceMoveGuard(jdbc);
            var coordinator = new LocalResourceMoveCoordinator(guard,
                    new DefaultListableBeanFactory().getBeanProvider(ResourceMovePermissionProvider.class));
            ProxyFactory proxy = new ProxyFactory(coordinator);
            proxy.addAdvice(new TransactionInterceptor(tm, new AnnotationTransactionAttributeSource()));
            CoreResourceMoveStore store = new CoreResourceMoveStore(new JPAQueryFactory(SharedEntityManagerCreator.createSharedEntityManager(factory)),
                    (ResourceMoveCoordinator) proxy.getProxy(), mock(CoreOptRecentManage.class), guard);
            CyclicBarrier start = new CyclicBarrier(2);
            var first = pool.submit(() -> move(store, 10, 20, start));
            var second = pool.submit(() -> move(store, 20, 10, start));
            if (first.get(20, TimeUnit.SECONDS) == second.get(20, TimeUnit.SECONDS)) throw new AssertionError("expected exactly one accepted move");
            if (jdbc.queryForObject("select count(*) from core_dataset_group where pid=0", Integer.class) != 1
                    || jdbc.queryForObject("select revision from core_resource_move_guard", Long.class) != 0) {
                throw new AssertionError("failed move was not rolled back");
            }
            System.out.println("PASS opposing moves: one committed, second rejected, no cycle");
            try (var identity = mockStatic(V3UserUtil.class); var license = mockStatic(LicenseUtil.class)) {
                identity.when(V3UserUtil::getUid).thenReturn(1L);
                license.when(LicenseUtil::licenseValid).thenReturn(false);
                long parent = jdbc.queryForObject("select pid from core_dataset_group where id=10", Long.class);
                store.move(BusiResourceEnum.DATASET, 10L, parent, new DatasetGroupInfoDTO());
                if (guard.version() != 0) throw new AssertionError("same-parent community move changed revision");
            }
            verifyPostFailure(jdbc, tm);
        }
    }

    private static void verifyPostFailure(JdbcTemplate jdbc, JpaTransactionManager tm) {
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("permissions", new ResourceMovePermissionProvider() {
            public ResourceMovePlan prepare(ResourceMoveCommand cmd) {
                return new ResourceMovePlan(0L, 1L, 1L, java.util.List.of(30L), cmd.pid() == 0, false);
            }

            public void apply(ResourceMoveCommand cmd, ResourceMovePlan plan) {
                if (!cmd.pid().equals(jdbc.queryForObject("select pid from core_dataset_group where id=30", Long.class))) {
                    throw new AssertionError("post hook cannot see business write");
                }
                jdbc.update("insert into move_test_acl values(30)");
                if (cmd.pid() == 10L) throw new IllegalStateException("injected post failure");
            }
        });
        jdbc.execute("create table move_test_acl(id bigint primary key)");
        jdbc.update("insert into core_dataset_group(id,pid,node_type,name) values(30,0,'dataset','C')");
        var coordinator = new LocalResourceMoveCoordinator(new DatabaseResourceMoveGuard(jdbc),
                beans.getBeanProvider(ResourceMovePermissionProvider.class));
        var proxy = new ProxyFactory(coordinator);
        proxy.addAdvice(new TransactionInterceptor(tm, new AnnotationTransactionAttributeSource()));
        var move = (ResourceMoveCoordinator) proxy.getProxy();
        try (var identity = mockStatic(V3UserUtil.class); var license = mockStatic(LicenseUtil.class)) {
            identity.when(V3UserUtil::getUid).thenReturn(1L);
            license.when(LicenseUtil::licenseValid).thenReturn(true);
            move.execute(ResourceMoveCommand.of(BusiResourceEnum.DATASET, 30L, 0L, new DatasetGroupInfoDTO()),
                    plan -> { if (!plan.noop()) throw new AssertionError("expected a checked no-op"); });
            if (jdbc.queryForObject("select revision from core_resource_move_guard", Long.class) != 0L)
                throw new AssertionError("same-parent enterprise move changed revision");
            try {
                move.execute(ResourceMoveCommand.of(BusiResourceEnum.DATASET, 30L, 10L, new DatasetGroupInfoDTO()),
                        plan -> jdbc.update("update core_dataset_group set pid=10 where id=30"));
                throw new AssertionError("injected failure did not reach caller");
            } catch (IllegalStateException expected) {
                if (!"injected post failure".equals(expected.getMessage())) throw expected;
            }
            if (jdbc.queryForObject("select pid from core_dataset_group where id=30", Long.class) != 0L
                    || jdbc.queryForObject("select count(*) from move_test_acl", Integer.class) != 0
                    || jdbc.queryForObject("select revision from core_resource_move_guard", Long.class) != 0L) {
                throw new AssertionError("business data, ACL and revision must all roll back");
            }
            move.execute(ResourceMoveCommand.of(BusiResourceEnum.DATASET, 30L, 20L, new DatasetGroupInfoDTO()),
                    plan -> jdbc.update("update core_dataset_group set pid=20 where id=30"));
            if (jdbc.queryForObject("select count(*) from move_test_acl", Integer.class) != 1
                    || jdbc.queryForObject("select revision from core_resource_move_guard", Long.class) != 0L) {
                throw new AssertionError("successful enterprise post must preserve the retired revision");
            }
        }
        System.out.println("PASS local enterprise post failure rolls back business parent and ACL without revision writes");
    }

    private static boolean move(CoreResourceMoveStore store, long source, long target, CyclicBarrier start) throws Exception {
        try (var identity = mockStatic(V3UserUtil.class); var license = mockStatic(LicenseUtil.class)) {
            identity.when(V3UserUtil::getUid).thenReturn(1L);
            license.when(LicenseUtil::licenseValid).thenReturn(false);
            start.await(10, TimeUnit.SECONDS);
            store.move(BusiResourceEnum.DATASET, source, target, new DatasetGroupInfoDTO());
            return true;
        } catch (DEException expected) {
            if (expected.getCategory() != io.dataease.exception.ErrorCategory.VALIDATION) throw expected;
            return false;
        }
    }
}

import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.visualization.request.DataVisualizationBaseRequest;
import io.dataease.chart.manage.ChartDataManage;
import io.dataease.commons.constants.DataVisualizationConstants;
import io.dataease.config.JpaUpdateNonNullAspect;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.entity.DataVisualizationInfo;
import io.dataease.dao.auto.entity.PerBusiResource;
import io.dataease.dao.auto.repo.PerBusiResourceRepository;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.operation.manage.CoreOptRecentManage;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.resource.DatabaseResourceMoveGuard;
import io.dataease.resource.LocalResourceMoveCoordinator;
import io.dataease.resource.move.*;
import io.dataease.visualization.dao.auto.entity.SnapshotDataVisualizationInfo;
import io.dataease.visualization.dao.auto.mapper.DataVisualizationInfoRepository;
import io.dataease.visualization.dao.auto.mapper.SnapshotDataVisualizationInfoRepository;
import io.dataease.visualization.manage.CoreVisualizationManage;
import io.dataease.visualization.manage.VisualizationDraftManage;
import io.dataease.visualization.server.DataVisualizationServer;
import org.h2.jdbcx.JdbcDataSource;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.jpa.*;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;

import static org.mockito.Mockito.*;

/** Real preflight, committed business move, save transaction and main/draft persistence in isolated H2. */
public class CanvasNameAdmissionRegression {
    static void check(boolean value) { if (!value) throw new AssertionError(); }
    static <T> T transactional(T target, JpaTransactionManager manager) {
        var proxy = new ProxyFactory(target);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        return (T) proxy.getProxy();
    }
    static <T> T merging(T repository) {
        var proxy = new AspectJProxyFactory(repository);
        proxy.addAspect(new JpaUpdateNonNullAspect());
        return (T) proxy.getProxy();
    }
    static void set(Object target, String name, Object value) throws Exception {
        CanvasFilingRegression.field(target, name, value);
    }
    static DataVisualizationBaseRequest edit(long id, long parent, String type, String name, boolean content) {
        var r = new DataVisualizationBaseRequest();
        r.setId(id); r.setPid(parent); r.setName(name); r.setType(type); r.setNodeType("leaf");
        r.setOpt(content ? DataVisualizationConstants.RESOURCE_OPT_TYPE.EDIT : DataVisualizationConstants.RESOURCE_OPT_TYPE.RENAME);
        if (content) {
            r.setCanvasViewInfo(Map.of()); r.setComponentData("[]");
            r.setCheckHistory(true); r.setExpectedContentId("original"); r.setContentId("edited");
        }
        return r;
    }
    public static void main(String[] args) throws Exception {
        new io.dataease.license.utils.CommonBeanFactory().setApplicationContext(
                mock(org.springframework.context.ApplicationContext.class));
        new io.dataease.i18n.Translator().setMessageSource(new org.springframework.context.support.StaticMessageSource());
        var db = new JdbcDataSource();
        db.setURL("jdbc:h2:mem:canvas_name_admission;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=5000");
        var config = new LocalContainerEntityManagerFactoryBean();
        config.setJpaVendorAdapter(new HibernateJpaVendorAdapter()); config.setDataSource(db);
        config.setManagedTypes(PersistenceManagedTypes.of(DataVisualizationInfo.class.getName(),
                SnapshotDataVisualizationInfo.class.getName(), PerBusiResource.class.getName()));
        config.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "create-drop")); config.afterPropertiesSet();
        try (var factory = config.getObject(); var actor = mockStatic(V3UserUtil.class);
             var license = mockStatic(LicenseUtil.class)) {
            actor.when(V3UserUtil::getUid).thenReturn(1L);
            license.when(LicenseUtil::licenseValid).thenReturn(false);
            var jdbc = new JdbcTemplate(db);
            jdbc.execute("create table core_resource_move_guard(id int primary key, revision bigint not null)");
            jdbc.update("insert into core_resource_move_guard values(1,0)");
            var tm = new JpaTransactionManager(factory); tm.setDataSource(db);
            var tx = new TransactionTemplate(tm);
            var em = SharedEntityManagerCreator.createSharedEntityManager(factory);
            var repos = new JpaRepositoryFactory(em);
            var rows = merging(repos.getRepository(DataVisualizationInfoRepository.class));
            var drafts = merging(repos.getRepository(SnapshotDataVisualizationInfoRepository.class));
            var resources = repos.getRepository(PerBusiResourceRepository.class);
            var beans = new DefaultListableBeanFactory();
            var guard = new DatabaseResourceMoveGuard(jdbc);
            var coordinator = transactional(new LocalResourceMoveCoordinator(guard,
                    beans.getBeanProvider(ResourceMovePermissionProvider.class)), tm);
            var store = new CoreResourceMoveStore(new JPAQueryFactory(em), coordinator, mock(CoreOptRecentManage.class), guard);
            var manage = new CoreVisualizationManage();
            set(manage, "dataVisualizationInfoRepository", rows);
            set(manage, "snapshotDataVisualizationInfoRepository", drafts);
            set(manage, "coreOptRecentManage", mock(CoreOptRecentManage.class));
            var revisions = new VisualizationDraftManage();
            set(revisions, "dataVisualizationInfoRepository", rows);
            set(revisions, "snapshotDataVisualizationInfoRepository", drafts);
            set(revisions, "coreVisualizationManage", manage);
            set(revisions, "resourceMoveGuard", guard);
            var target = new DataVisualizationServer();
            set(target, "resourceMoveGuard", guard); set(target, "queryFactory", new JPAQueryFactory(em));
            set(target, "visualizationDraftManage", revisions); set(target, "coreVisualizationManage", manage);
            set(target, "dataVisualizationInfoRepository", rows);
            set(target, "lockedResourceManageCheck", new LockedResourceManageCheck(guard, resources,
                    beans.getBeanProvider(LockedResourceManageCheck.Provider.class)));
            var charts = mock(ChartDataManage.class); set(target, "chartDataManage", charts);
            var server = transactional(target, tm);
            set(target, "perBusiResourceRepository", resources);
            int cases = 0;
            for (String type : new String[]{"dashboard", "dataV"}) for (boolean content : new boolean[]{true, false})
                for (boolean collision : new boolean[]{true, false}) {
                    long base = 100L + 10L * cases++;
                    long a = base, b = base + 1, id = base + 2;
                    String proposed = "proposed-" + base;
                    tx.executeWithoutResult(status -> {
                        for (long folder : new long[]{a, b}) {
                            CoreBusinessMoveRegression.visualization(em, folder, 0, "folder-" + folder, true);
                            em.find(DataVisualizationInfo.class, folder).setType(type);
                        }
                        CoreBusinessMoveRegression.visualization(em, id, a, "original-" + base, false);
                        var source = em.find(DataVisualizationInfo.class, id);
                        source.setType(type); source.setStatus(0); source.setContentId("original");
                        var draft = new SnapshotDataVisualizationInfo();
                        io.dataease.utils.BeanUtils.copyBean(draft, source); em.persist(draft);
                        if (collision) {
                            CoreBusinessMoveRegression.visualization(em, base + 3, b, proposed, false);
                            em.find(DataVisualizationInfo.class, base + 3).setType(type);
                        }
                    });
                    // The name is free in A; the preflight is a separate completed request.
                    server.nameCheck(edit(id, a, type, proposed, content));
                    var move = new DataVisualizationBaseRequest(); move.setExpectedSourcePid(a);
                    store.move("dashboard".equals(type) ? BusiResourceEnum.PANEL : BusiResourceEnum.SCREEN, id, b, move);
                    check(jdbc.queryForObject("select pid from data_visualization_info where id=?", Long.class, id) == b);
                    var request = edit(id, a, type, proposed, content);
                    clearInvocations(charts);
                    if (collision) {
                        try {
                            if (content) server.updateCanvas(request); else server.updateBase(request);
                            throw new AssertionError("preflight in A must not admit a duplicate in B: " + type + "/" + content);
                        } catch (DEException failure) {
                            check("当前名称已经存在".equals(failure.getMessage()));
                        }
                        check(jdbc.queryForObject("select name from data_visualization_info where id=?", String.class, id).equals("original-" + base));
                        check(jdbc.queryForObject("select name from snapshot_data_visualization_info where id=?", String.class, id).equals("original-" + base));
                        check(jdbc.queryForObject("select content_id from data_visualization_info where id=?", String.class, id).equals("original"));
                        verifyNoInteractions(charts);
                    } else {
                        if (content) server.updateCanvas(request); else server.updateBase(request);
                        for (String table : new String[]{"data_visualization_info", "snapshot_data_visualization_info"}) {
                            check(jdbc.queryForObject("select name from " + table + " where id=?", String.class, id).equals(proposed));
                            check(jdbc.queryForObject("select pid from " + table + " where id=?", Long.class, id) == b);
                        }
                        if (content) {
                            try { server.updateCanvas(edit(id, a, type, proposed, true)); throw new AssertionError("stale content version accepted"); }
                            catch (DEException failure) {
                                check(failure.getCategory() == ErrorCategory.CONFLICT);
                                check(Map.of("currentContentId", "edited").equals(failure.getErrorData()));
                            }
                        }
                    }
                }
            check(cases == 8);
            for (int state : new int[]{0, 1, 2}) {
                long id = 3000L + state;
                tx.executeWithoutResult(s -> {
                    CoreBusinessMoveRegression.visualization(em, id, 44, "association", false);
                    var canvas = em.find(DataVisualizationInfo.class, id);
                    canvas.setContentId("published");
                    canvas.setStatus(state);
                    canvas.setComponentData("[]");
                    em.persist(io.dataease.utils.BeanUtils.copyBean(new SnapshotDataVisualizationInfo(), canvas));
                });
                var revision = new io.dataease.api.visualization.request.VisualizationDraftRevision(true, "published", "edited");
                tx.executeWithoutResult(s -> revisions.lockForAssociation(id, revision));
                for (String table : new String[]{"data_visualization_info", "snapshot_data_visualization_info"}) {
                    check(jdbc.queryForObject("select status from " + table + " where id=?", Integer.class, id) == (state == 0 ? 0 : 2));
                    check("edited".equals(jdbc.queryForObject("select content_id from " + table + " where id=?", String.class, id)));
                    check("[]".equals(jdbc.queryForObject("select component_data from " + table + " where id=?", String.class, id)));
                }
            }
            System.out.println("PASS association edit updates draft and published status/revision, retaining unpublished canvases");
            // Enterprise folders exist in the registry only. The extension receives the name and
            // existing flags after authorization, even if an old form sends other metadata.
            var folderManage = spy(manage);
            set(target, "coreVisualizationManage", folderManage);
            var permitted = mock(LockedResourceManageCheck.Provider.class);
            beans.registerSingleton("folderManagePermission", permitted);
            for (var kind : new BusiResourceEnum[]{BusiResourceEnum.PANEL, BusiResourceEnum.SCREEN}) {
                long id = 2000L + kind.getFlag();
                String type = kind == BusiResourceEnum.PANEL ? "dashboard" : "dataV";
                tx.executeWithoutResult(status -> {
                    CoreBusinessMoveRegression.aclNode(em, id, 42);
                    var folder = em.find(PerBusiResource.class, id);
                    folder.setRtId(kind.getFlag()); folder.setOrgRoot(true); folder.setLeaf(false);
                    folder.setExtraFlag(1); folder.setExtraFlag1(2);
                });
                var rename = edit(id, 99L, type, " new folder ", false);
                rename.setOrgRoot(true); rename.setStatus(0); rename.setMobileLayout(false);
                try { server.updateBase(rename); throw new AssertionError("community accepted organization folder"); }
                catch (DEException denied) { check(denied.getCategory() == ErrorCategory.FORBIDDEN); }
                license.when(LicenseUtil::licenseValid).thenReturn(true);
                doThrow(DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden"))
                        .doNothing().when(permitted).check(id, kind, true);
                try { server.updateBase(rename); throw new AssertionError("revoked management accepted"); }
                catch (DEException denied) { check(denied.getCategory() == ErrorCategory.FORBIDDEN); }
                verify(folderManage, never()).innerEdit(any());
                server.updateBase(rename);
                verify(folderManage).innerEdit(argThat(info -> info.getId().equals(id)
                        && Boolean.TRUE.equals(info.getOrgRoot()) && "new folder".equals(info.getName())
                        && info.getStatus() == 2 && info.getMobileLayout()));
                verify(permitted, times(2)).check(id, kind, true);
                check(!rows.existsById(id) && !drafts.existsById(id));
                clearInvocations(folderManage);
                license.when(LicenseUtil::licenseValid).thenReturn(false);
            }
            set(target, "coreVisualizationManage", manage);
            System.out.println("PASS registry-only dashboard and screen folder rename, preserved flags and authorization refusals");
            // First filing keeps its selected destination even though the persisted draft is at -1.
            set(target, "resourceMoveStore", mock(CoreResourceMoveStore.class));
            for (String type : new String[]{"dashboard", "dataV"}) {
                long id = "dashboard".equals(type) ? 1000L : 1010L;
                long destination = id + 1;
                String name = "first-filing-" + id;
                tx.executeWithoutResult(status -> {
                    CoreBusinessMoveRegression.visualization(em, id, -1, "provisional", false);
                    var source = em.find(DataVisualizationInfo.class, id);
                    source.setType(type); source.setCreateBy("1"); source.setContentId("original"); source.setStatus(0);
                    var draft = new SnapshotDataVisualizationInfo();
                    io.dataease.utils.BeanUtils.copyBean(draft, source); em.persist(draft);
                    CoreBusinessMoveRegression.visualization(em, id + 2, destination, name, false);
                    em.find(DataVisualizationInfo.class, id + 2).setType(type);
                });
                try {
                    server.updateCanvas(edit(id, destination, type, name, true));
                    throw new AssertionError("first filing skipped destination name check");
                } catch (DEException failure) { check("当前名称已经存在".equals(failure.getMessage())); }
                check(jdbc.queryForObject("select pid from data_visualization_info where id=?", Long.class, id) == -1L);
                tx.executeWithoutResult(status -> em.remove(em.find(DataVisualizationInfo.class, id + 2)));
                server.updateCanvas(edit(id, destination, type, name, true));
                check(jdbc.queryForObject("select pid from data_visualization_info where id=?", Long.class, id) == destination);
                check(jdbc.queryForObject("select pid from snapshot_data_visualization_info where id=?", Long.class, id) == destination);
            }
            System.out.println("PASS canvas final-name admission: 8 dashboard/screen save/rename cases after committed moves, duplicate rollback, old-directory success, original revision protection and provisional filing destinations");
        }
    }
}

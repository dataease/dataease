import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.visualization.request.DataVisualizationBaseRequest;
import io.dataease.chart.manage.ChartDataManage;
import io.dataease.dao.auto.entity.*;
import io.dataease.dao.auto.repo.PerBusiResourceRepository;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.resource.RootFolderCreatePermissionManage;
import io.dataease.resource.move.LockedResourceManageCheck;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.visualization.manage.CoreVisualizationManage;
import io.dataease.visualization.manage.VisualizationDraftManage;
import io.dataease.visualization.server.DataVisualizationServer;
import org.hibernate.cfg.Configuration;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static org.mockito.Mockito.*;

/** Exercise the public save endpoint with a real metadata projection and simulated enterprise stages. */
public class CanvasFilingRegression {
    static void field(Object target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    static void expectConflict(Runnable work) {
        try { work.run(); throw new AssertionError("expected conflict"); }
        catch (DEException expected) {
            if (expected.getCategory() != ErrorCategory.CONFLICT) throw expected;
        }
    }

    public static void main(String[] args) throws Exception {
        var messages = new io.dataease.i18n.DeReloadableResourceBundleMessageSource();
        messages.setBasename("classpath:i18n/core");
        new io.dataease.i18n.Translator().setMessageSource(messages);
        new io.dataease.license.utils.CommonBeanFactory().setApplicationContext(
                mock(org.springframework.context.ApplicationContext.class));
        var cfg = new Configuration().addAnnotatedClass(DataVisualizationInfo.class).addAnnotatedClass(PerBusiResource.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:canvas_save")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");
        try (var factory = cfg.buildSessionFactory(); var em = factory.createEntityManager();
             var license = mockStatic(LicenseUtil.class); var actor = mockStatic(V3UserUtil.class)) {
            actor.when(V3UserUtil::getUid).thenReturn(7L);
            license.when(LicenseUtil::licenseValid).thenReturn(true);
            em.getTransaction().begin();
            CoreBusinessMoveRegression.visualization(em, 10L, 42L, "Dashboard", false);
            var info = em.find(DataVisualizationInfo.class, 10L);
            info.setStatus(2); info.setCreateBy("7");
            CoreBusinessMoveRegression.aclNode(em, 10, 42);
            var p = em.find(PerBusiResource.class, 10L);
            p.setName("Dashboard"); p.setExtraFlag1(2);
            em.flush();
            var server = new DataVisualizationServer();
            field(server, "dataVisualizationInfoRepository",
                    mock(io.dataease.visualization.dao.auto.mapper.DataVisualizationInfoRepository.class));
            var guard = mock(ResourceMoveGuard.class);
            var manage = mock(CoreVisualizationManage.class);
            var draft = mock(VisualizationDraftManage.class);
            var per = mock(PerBusiResourceRepository.class);
            var destination = mock(RootFolderCreatePermissionManage.class);
            field(server, "queryFactory", new JPAQueryFactory(em));
            field(server, "resourceMoveGuard", guard); field(server, "coreVisualizationManage", manage);
            var writeCheck = mock(LockedResourceManageCheck.class);
            field(server, "lockedResourceManageCheck", writeCheck);
            field(server, "visualizationDraftManage", draft); field(server, "perBusiResourceRepository", per);
            field(server, "rootFolderCreatePermissionManage", destination);
            field(server, "resourceMoveStore", mock(io.dataease.resource.CoreResourceMoveStore.class));
            var charts = mock(ChartDataManage.class);
            field(server, "chartDataManage", charts);
            var request = new DataVisualizationBaseRequest();
            request.setId(10L); request.setPid(42L); request.setType("dashboard");
            request.setName("Dashboard"); request.setCanvasViewInfo(Map.of());
            when(draft.lockAndCheck(request)).thenReturn(info);
            server.updateCanvas(request);
            var order = inOrder(guard, draft, writeCheck, manage);
            order.verify(guard).lock();
            order.verify(draft).lockAndCheck(request);
            order.verify(writeCheck).check(10L, io.dataease.constant.BusiResourceEnum.PANEL, false);
            order.verify(manage).saveDraftContent(any());
            verify(guard, never()).markChanged();
            // Removing the extra metadata projection conflict must not bypass the original
            // content revision check. Use the production checker and a real pessimistic JPA read.
            var revisions = new VisualizationDraftManage();
            var rows = new org.springframework.data.jpa.repository.support.JpaRepositoryFactory(em)
                    .getRepository(io.dataease.visualization.dao.auto.mapper.DataVisualizationInfoRepository.class);
            field(revisions, "dataVisualizationInfoRepository", rows);
            field(server, "visualizationDraftManage", revisions);
            info.setContentId("current-content");
            request.setCheckHistory(true);
            request.setExpectedContentId("old-content");
            clearInvocations(manage, charts);
            try {
                server.updateCanvas(request);
                throw new AssertionError("stale canvas content revision must still be rejected");
            } catch (DEException expected) {
                if (expected.getCategory() != ErrorCategory.CONFLICT
                        || !Map.of("currentContentId", "current-content").equals(expected.getErrorData())) throw expected;
            }
            verifyNoInteractions(manage, charts);
            request.setExpectedContentId("current-content");
            server.updateCanvas(request);
            verify(manage).saveDraftContent(any());
            field(server, "visualizationDraftManage", draft);
            request.setCheckHistory(false);
            System.out.println("PASS canvas save preserves the original revision check and current-version confirmation");

            // The projection and content revision still match after moving the ancestor.
            clearInvocations(manage, charts, guard);
            p.setOrgId(9L);
            info.setOrgId(9L);
            doThrow(DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden")).when(writeCheck)
                    .check(10L, io.dataease.constant.BusiResourceEnum.PANEL, false);
            try {
                server.updateCanvas(request);
                throw new AssertionError("revoked canvas access must stop all writes");
            } catch (DEException expected) {
                if (expected.getCategory() != ErrorCategory.FORBIDDEN) throw expected;
            }
            verifyNoInteractions(manage, charts);
            verify(guard, never()).markChanged();

            info.setType("dataV");
            p.setRtId(io.dataease.constant.BusiResourceEnum.SCREEN.getFlag());
            doThrow(DEException.of(ErrorCategory.FORBIDDEN, "i18n_error_forbidden")).when(writeCheck)
                    .check(10L, io.dataease.constant.BusiResourceEnum.SCREEN, false);
            try {
                server.updateCanvas(request); // Client type remains dashboard.
                throw new AssertionError("the persisted screen type must drive the check");
            } catch (DEException expected) {
                if (expected.getCategory() != ErrorCategory.FORBIDDEN) throw expected;
            }
            verify(writeCheck).check(10L, io.dataease.constant.BusiResourceEnum.SCREEN, false);
            verifyNoInteractions(manage, charts);
            info.setType("dashboard");
            p.setRtId(io.dataease.constant.BusiResourceEnum.PANEL.getFlag());

            doNothing().when(writeCheck).check(10L, io.dataease.constant.BusiResourceEnum.PANEL, false);
            request.setPid(25L);
            server.updateCanvas(request);
            if (!Objects.equals(request.getPid(), 42L)) throw new AssertionError("old directory was not normalized");
            verify(manage).innerEdit(argThat(v -> Objects.equals(v.getPid(), 42L)));
            when(draft.lock(10L)).thenReturn(info);
            request.setPid(25L);
            server.updateBase(request);
            if (!Objects.equals(request.getPid(), 42L)) throw new AssertionError("rename used an old directory");
            verify(manage, times(2)).innerEdit(argThat(v -> Objects.equals(v.getPid(), 42L)));
            field(server, "dataVisualizationInfoRepository", rows);
            request.setOpt(io.dataease.commons.constants.DataVisualizationConstants.RESOURCE_OPT_TYPE.RENAME);
            request.setNodeType("leaf"); request.setPid(25L);
            server.nameCheck(request);
            if (!Objects.equals(request.getPid(), 42L)) throw new AssertionError("name precheck used an old directory");
            request.setOpt(io.dataease.commons.constants.DataVisualizationConstants.RESOURCE_OPT_TYPE.MOVE);
            request.setPid(25L);
            server.nameCheck(request);
            if (!Objects.equals(request.getPid(), 25L)) throw new AssertionError("move lost its target directory");
            request.setOpt(null);

            clearInvocations(manage, charts);
            request.setPid(25L);


            info.setPid(-1L);
            info.setCreateBy("other");
            expectConflict(() -> server.updateCanvas(request));
            verify(manage, never()).registerProvisional(any());
            info.setCreateBy("7");
            when(per.existsById(10L)).thenReturn(true);
            expectConflict(() -> server.updateCanvas(request));
            verify(manage, never()).registerProvisional(any());
            when(per.existsById(10L)).thenReturn(false);
            p.setPid(25L); p.setOrgId(9L);
            when(per.findById(10L)).thenReturn(Optional.of(p));
            server.updateCanvas(request);
            verify(guard, never()).markChanged();
            verify(manage).registerProvisional(any());
            verify(manage).innerEdit(argThat(v -> Objects.equals(v.getOrgId(), 9L) && Objects.equals(v.getPid(), 25L)));
            var store = new io.dataease.resource.CoreResourceMoveStore(new JPAQueryFactory(em), null, null, guard);
            field(store, "createPermission", destination);
            field(store, "permissionRead", new io.dataease.resource.move.ResourcePermissionRead() {
                @Override public <T> T consistent(java.util.function.Supplier<T> read) { return read.get(); }
            });
            p.setOrgRoot(true);
            var type = io.dataease.constant.BusiResourceEnum.PANEL;
            if (!Objects.equals(store.checkCreationDestination(type, 10L), 9L)) throw new AssertionError("org root");
            p.setOrgRoot(false);
            expectConflict(() -> store.checkCreationDestination(type, 10L)); // business row is a leaf
            CoreBusinessMoveRegression.visualization(em, 100, 0, "community folder", true);
            expectConflict(() -> store.checkCreationDestination(type, 100L)); // missing enterprise projection
            license.when(LicenseUtil::licenseValid).thenReturn(false);
            if (store.checkCreationDestination(type, 100L) != null) throw new AssertionError("community provenance");
            try {
                store.checkCreationDestination(type, 10L);
                throw new AssertionError("enterprise metadata must remain outside community");
            } catch (DEException expected) {
                if (expected.getCategory() != io.dataease.exception.ErrorCategory.FORBIDDEN) throw expected;
            }
            em.getTransaction().rollback();
            System.out.println("PASS pure draft save, stale parent normalization, provisional owner, first organization filing and business creation destinations");
        }
    }
}

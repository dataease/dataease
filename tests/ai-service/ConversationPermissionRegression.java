package io.dataease.ai;

import io.dataease.ai.configuration.AiConfigurationManage;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.engine.conversation.AiConversationScene;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.scene.sql.ToolSceneFixture;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.server.AiConversationServer;
import io.dataease.ai.support.AiErrors;

import io.dataease.api.ds.DatasourceApi;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.permissions.auth.dto.BusiPerCheckDTO;
import io.dataease.constant.AuthEnum;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.license.bo.F2CLicResult;
import io.dataease.model.BusiNodeVO;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.system.manage.CorePermissionManage;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Actual SQL scene/dialogue HTTP; synthetic current deployment, DE API and authorization SPI. */
public final class ConversationPermissionRegression {
    private static final String OPEN = "{\"scene\":\"dataset-sql\",\"resourceId\":\"11\",\"editorId\":\"parity\",\"sql\":\"select 1\"}";
    private static int open(MockMvc mvc) throws Exception {
        try {
            return mvc.perform(post("/ai/conversations").contentType(MediaType.APPLICATION_JSON).content(OPEN))
                    .andReturn().getResponse().getStatus();
        } catch (jakarta.servlet.ServletException failure) {
            if (failure.getCause() instanceof AiErrors.Failure) return 403;
            throw failure;
        }
    }
    public static void run() throws Exception {
        var fixture = new ModeRegression.Fixture();
        fixture.status.set(F2CLicResult.Status.expired);
        var allowed = new AtomicBoolean(true);
        var identityAllowed = new AtomicBoolean(true);
        var api = (InteractiveAuthApi) Proxy.newProxyInstance(ConversationPermissionRegression.class.getClassLoader(), new Class<?>[]{InteractiveAuthApi.class}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "checkAiCommunityAllowed":
                case "checkAiCommunityAccess":
                    throw new AssertionError("community SQL assistant must not call XPack AI identity checks");
                case "checkAiAllowed":
                    return identityAllowed.get() && Objects.equals(args[0], 1L);
                case "checkAiAccess":
                    if (!identityAllowed.get() || !Objects.equals(args[0], 1L)) throw AiErrors.error("forbidden");
                    return null;
                case "checkAuth":
                    // An installed enterprise endpoint can be unavailable in verified community mode.
                    if (fixture.status.get() != F2CLicResult.Status.valid) throw AiErrors.error("unsupported");
                    var request = (BusiPerCheckDTO) args[0];
                    if (!allowed.get() || !Objects.equals(request.getId(), 11L) || request.getBusiEnum() != BusiResourceEnum.DATASOURCE || request.getAuthEnum() != AuthEnum.READ)
                        throw AiErrors.error("forbidden");
                    return null;
                default: throw new UnsupportedOperationException(method.getName());
            }
        });
        var datasource = (DatasourceApi) Proxy.newProxyInstance(ConversationPermissionRegression.class.getClassLoader(), new Class<?>[]{DatasourceApi.class}, (proxy, method, args) -> {
            if (method.getName().equals("tree")) {
                var node = new BusiNodeVO(); node.setId(11L); node.setName("Community resource"); node.setLeaf(true); return List.of(node);
            }
            if (method.getName().equals("getSimpleDs")) {
                var value = new DatasourceDTO(); value.setId(11L); value.setName("Community resource"); value.setType("mysql"); value.setUpdateTime(1L); return value;
            }
            if (method.getName().equals("getTables")) {
                if (!allowed.get() || !identityAllowed.get()) throw new AssertionError("denied metadata operation executed");
                var table = new DatasetTableDTO(); table.setTableName("AI_PROBE"); return List.of(table);
            }
            throw new UnsupportedOperationException(method.getName());
        });
        var permissions = new CorePermissionManage();
        if (!permissions.checkAuth(new BusiPerCheckDTO(11L, BusiResourceEnum.DATASOURCE, AuthEnum.READ))) throw new AssertionError("existing community operation denied");
        var beans = new StaticListableBeanFactory(new HashMap<>(Map.of("authorization", api)));
        var access = new AiAccess(beans.getBeanProvider(InteractiveAuthApi.class), fixture.mode);
        var metadata = new ToolSceneFixture.Metadata(datasource, beans.getBeanProvider(InteractiveAuthApi.class), access, permissions);
        var scene = DatasetSqlSemanticRegression.scene(metadata);
        beans.addBean("scene", scene);
        var usageConfiguration = new AiConfigurationManage(null) {
            public io.dataease.ai.dao.entity.CoreAiSetting setting() { var setting = new io.dataease.ai.dao.entity.CoreAiSetting(); setting.setEnabled(true); return setting; }
        };
        beans.addBean("runtime", new AiRuntimeManage(beans.getBeanProvider(io.dataease.api.ai.runtime.AiFeature.class), usageConfiguration, null, null, null, new com.fasterxml.jackson.databind.ObjectMapper(), access));
        var manage = new AiConversationManage(beans.getBeanProvider(AiConversationScene.class), beans.getBeanProvider(AiRuntimeManage.class), access);
        var mvc = MockMvcBuilders.standaloneSetup(new AiConversationServer(manage)).setControllerAdvice(new io.dataease.exception.GlobalExceptionHandler()).build();
        V3UserUtil.clear(); V3UserUtil.setUid(1L);
        try {
            var response = mvc.perform(get("/ai/conversations/resources")).andReturn().getResponse();
            var resources = new com.fasterxml.jackson.databind.ObjectMapper().readTree(response.getContentAsByteArray());
            if (response.getStatus() != 200 || resources.size() != 1 || !"11".equals(resources.at("/0/id").asText())
                    || !"Community resource".equals(resources.at("/0/name").asText()))
                throw new AssertionError("The dataset SQL scene must list the readable conversation resources");
            if (open(mvc) != 200) throw new AssertionError("SQL assistant must preserve existing expired-license community operation access");
            var context = scene.resolve("11", "select 1");
            if (!scene.execute(context, "search_physical_tables", Map.of("terms", "AI_PROBE")).contains("AI_PROBE")) throw new AssertionError("installed expired-license community metadata must match existing business permission path");
            V3UserUtil.setUid(2L);
            if (mvc.perform(get("/ai/conversations/resources")).andReturn().getResponse().getStatus() != 403)
                throw new AssertionError("A denied identity must not list conversation resources");
            if (open(mvc) != 403) throw new AssertionError("community identity denial must retain HTTP403 through real global error advice");
            V3UserUtil.setUid(1L);
            fixture.status.set(F2CLicResult.Status.valid);
            if (open(mvc) != 200) throw new AssertionError("licensed authorized operation denied");
            if (!scene.execute(context, "search_physical_tables", Map.of("terms", "AI_PROBE")).contains("AI_PROBE")) throw new AssertionError("licensed authorized metadata denied");
            allowed.set(false);
            try { scene.execute(context, "search_physical_tables", Map.of("terms", "AI_PROBE")); throw new AssertionError("licensed metadata READ refusal bypassed"); }
            catch (AiErrors.Failure expected) { }
            if (open(mvc) < 400) throw new AssertionError("licensed READ denial used community fallback");
            allowed.set(true);
            var empty = new StaticListableBeanFactory();
            var missingAccess = new AiAccess(empty.getBeanProvider(InteractiveAuthApi.class), fixture.mode);
            var missingMetadata = new ToolSceneFixture.Metadata(datasource, empty.getBeanProvider(InteractiveAuthApi.class), missingAccess, permissions);
            empty.addBean("scene", DatasetSqlSemanticRegression.scene(missingMetadata));
            // Only the authorization provider is missing; retain the normal runtime dependency.
            empty.addBean("runtime", new AiRuntimeManage(empty.getBeanProvider(io.dataease.api.ai.runtime.AiFeature.class), usageConfiguration, null, null, null, new com.fasterxml.jackson.databind.ObjectMapper(), missingAccess));
            var missing = new AiConversationManage(empty.getBeanProvider(AiConversationScene.class), empty.getBeanProvider(AiRuntimeManage.class), missingAccess);
            try {
                if (open(MockMvcBuilders.standaloneSetup(new AiConversationServer(missing)).build()) < 400)
                    throw new AssertionError("licensed missing provider used community fallback");
            } finally { missing.destroy(); missingMetadata.closeVersionReaders(); }
            System.out.println("PASS SQL dialogue and real scene metadata operation parity for installed expired-license community, current identity denial, licensed READ allow/deny and missing-provider rejection");
        } finally { manage.destroy(); metadata.closeVersionReaders(); V3UserUtil.clear(); V3UserUtil.setUid(1L); }
    }
}

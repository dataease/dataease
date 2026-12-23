package io.dataease.visualization.manage;

import com.querydsl.jpa.impl.JPAQueryFactory;
import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.api.visualization.request.DataVisualizationBaseRequest;
import io.dataease.chart.manage.ChartDataManage;
import io.dataease.chart.manage.ChartViewManege;
import io.dataease.dao.auto.entity.CoreChartView;
import io.dataease.dao.auto.entity.DataVisualizationInfo;
import io.dataease.dao.auto.repo.PerBusiResourceRepository;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.utils.BeanUtils;
import io.dataease.utils.IDUtils;
import io.dataease.utils.JsonUtil;
import io.dataease.utils.SnowFlake;
import io.dataease.visualization.dao.auto.entity.*;
import io.dataease.visualization.dao.auto.mapper.DataVisualizationInfoRepository;
import io.dataease.visualization.dao.auto.mapper.SnapshotDataVisualizationInfoRepository;
import io.dataease.visualization.server.DataVisualizationServer;
import io.dataease.visualization.utils.VisualizationUtils;
import jakarta.persistence.EntityManager;
import org.hibernate.cfg.Configuration;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static org.mockito.Mockito.*;

/** Exercise the editor's provisional copy and first save using the real published and snapshot tables. */
public class CanvasCopyBindingsRegression {
    private static final String COMPONENTS = """
            [{"component":"Group","propValue":[
              {"id":"101","component":"UserView","name":"Sales 101"},
              {"component":"DeTabs","propValue":[{"componentData":[
                {"id":"102","component":"UserView","name":"Sales 102"},
                {"id":"103","component":"VQuery","propValue":[
                  {"chartId":"101","checkedFields":["101","102"],"checkedFieldsMap":{"101":801,"102":802},"parametersArr":{"101":["101 preserved value"],"900":"unchanged"}}
                ],"linkage":{"data":[{"id":"101"}]}}
              ]}]}
            ]}]
            """;

    public static void main(String[] args) throws Exception {
        new IDUtils().setSnowFlake(new SnowFlake(1, 1));
        var cfg = new Configuration()
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:canvas_copy_bindings")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");
        for (var type : List.of(DataVisualizationInfo.class, SnapshotDataVisualizationInfo.class,
                CoreChartView.class, SnapshotCoreChartView.class, VisualizationLinkage.class,
                SnapshotVisualizationLinkage.class, VisualizationLinkageField.class, SnapshotVisualizationLinkageField.class,
                VisualizationLinkJump.class, SnapshotVisualizationLinkJump.class, VisualizationLinkJumpInfo.class,
                SnapshotVisualizationLinkJumpInfo.class, VisualizationLinkJumpTargetViewInfo.class,
                SnapshotVisualizationLinkJumpTargetViewInfo.class, VisualizationOuterParams.class,
                SnapshotVisualizationOuterParams.class, VisualizationOuterParamsInfo.class,
                SnapshotVisualizationOuterParamsInfo.class, VisualizationOuterParamsTargetViewInfo.class,
                SnapshotVisualizationOuterParamsTargetViewInfo.class)) {
            cfg.addAnnotatedClass(type);
        }
        try (var factory = cfg.buildSessionFactory(); var em = factory.createEntityManager();
             var actor = mockStatic(V3UserUtil.class)) {
            actor.when(V3UserUtil::getUid).thenReturn(7L);
            var server = server(em);
            em.getTransaction().begin();
            seed(em);
            em.getTransaction().commit();
            for (String type : List.of("dashboard", "dataV")) {
                em.getTransaction().begin();
                var source = em.find(DataVisualizationInfo.class, 10L);
                source.setType(type);
                var request = new DataVisualizationBaseRequest();
                request.setId(10L);
                request.setType(type);
                request.setPid(44L);
                request.setName("Copy");
                long id = Long.parseLong(server.copy(request));
                em.getTransaction().commit();
                em.clear();
                em.getTransaction().begin();
                var draft = em.find(SnapshotDataVisualizationInfo.class, id);
                equal(-1L, draft.getPid(), "provisional parent");
                checkBindings(em, "snapshot_", id, true);
                checkBindings(em, "", id, true);
                request.setId(id);
                request.setOptType("copy");
                request.setComponentData(draft.getComponentData());
                request.setCanvasViewInfo(Map.of());
                equal(String.valueOf(id), server.saveCanvas(request), "first save retains provisional id");
                em.getTransaction().commit();
                em.clear();
                em.getTransaction().begin();
                equal(44L, em.find(SnapshotDataVisualizationInfo.class, id).getPid(), "filed copy parent");
                checkBindings(em, "snapshot_", id, true);
                checkBindings(em, "", 10L, false);
                equal("Unpublished draft", em.find(SnapshotDataVisualizationInfo.class, 10L).getName(), "source draft");
                em.getTransaction().commit();
            }
            em.getTransaction().begin();
            var emptySource = new DataVisualizationInfo();
            emptySource.setId(11L);
            emptySource.setName("Published resource without a draft");
            emptySource.setPid(44L);
            emptySource.setNodeType("leaf");
            emptySource.setType("dashboard");
            emptySource.setComponentData("[]");
            em.persist(emptySource);
            em.getTransaction().commit();
            em.getTransaction().begin();
            var emptyRequest = new DataVisualizationBaseRequest();
            emptyRequest.setId(11L);
            emptyRequest.setType("dashboard");
            emptyRequest.setPid(44L);
            emptyRequest.setName("Empty copy");
            long emptyCopyId = Long.parseLong(server.copy(emptyRequest));
            em.getTransaction().commit();
            em.clear();
            em.getTransaction().begin();
            var emptyCopy = em.find(SnapshotDataVisualizationInfo.class, emptyCopyId);
            equal("[]", emptyCopy.getComponentData(), "copy without a source draft");
            equal(0L, count(em, "select count(*) from snapshot_core_chart_view where scene_id=?1", emptyCopyId),
                    "empty canvas chart count");
            equal(0L, count(em, "select count(*) from snapshot_visualization_linkage where dv_id=?1", emptyCopyId),
                    "empty canvas linkage count");
            equal(0L, count(em, "select count(*) from snapshot_visualization_link_jump where source_dv_id=?1", emptyCopyId),
                    "empty canvas jump count");
            equal(0L, count(em, "select count(*) from snapshot_visualization_outer_params where visualization_id=?1",
                    String.valueOf(emptyCopyId)), "empty canvas external parameter count");
            em.getTransaction().commit();
        }
        System.out.println("PASS dashboard and screen copy, independent linkages, jumps and outer parameters at open and first save");
    }

    private static DataVisualizationServer server(EntityManager em) throws Exception {
        var copies = new VisualizationResourceStore();
        var repos = new JpaRepositoryFactory(em);
        var rows = repos.getRepository(DataVisualizationInfoRepository.class);
        var drafts = repos.getRepository(SnapshotDataVisualizationInfoRepository.class);
        field(copies, "entityManager", em);
        field(copies, "queryFactory", new JPAQueryFactory(em));
        field(copies, "dataVisualizationInfoRepository", rows);
        field(copies, "snapshotDataVisualizationInfoRepository", drafts);
        field(copies, "chartViewManege", mock(ChartViewManege.class));
        var manage = spy(new CoreVisualizationManage());
        field(manage, "visualizationResourceStore", copies);
        // Keep resource persistence real while omitting notifications and the enterprise menu.
        doAnswer(invocation -> {
            DataVisualizationInfo resource = invocation.getArgument(0);
            resource.setCreateBy("7");
            rows.saveAndFlush(resource);
            drafts.saveAndFlush(BeanUtils.copyBean(new SnapshotDataVisualizationInfo(), resource));
            return resource.getId();
        }).when(manage).preInnerSave(any());
        var server = new DataVisualizationServer();
        field(server, "coreVisualizationManage", manage);
        field(server, "dataVisualizationInfoRepository", rows);
        field(server, "snapshotDataVisualizationInfoRepository", drafts);
        var draftManage = new VisualizationDraftManage();
        field(draftManage, "dataVisualizationInfoRepository", rows);
        field(server, "visualizationDraftManage", draftManage);
        field(server, "perBusiResourceRepository", mock(PerBusiResourceRepository.class));
        field(server, "resourceMoveGuard", mock(ResourceMoveGuard.class));
        field(server, "resourceMoveStore", mock(CoreResourceMoveStore.class));
        field(server, "chartDataManage", mock(ChartDataManage.class));
        return server;
    }

    private static void seed(EntityManager em) {
        var source = new DataVisualizationInfo();
        source.setId(10L);
        source.setName("Source");
        source.setPid(44L);
        source.setNodeType("leaf");
        source.setComponentData(COMPONENTS);
        em.persist(source);
        var draft = BeanUtils.copyBean(new SnapshotDataVisualizationInfo(), source);
        draft.setName("Unpublished draft");
        draft.setComponentData("[]");
        em.persist(draft);
        for (String sql : List.of(
                "insert into core_chart_view (id,scene_id,title,type) values (101,10,'left','bar'),(102,10,'right','bar'),(103,10,'query','VQuery')",
                "insert into visualization_linkage (id,dv_id,source_view_id,target_view_id,linkage_active) values (201,10,101,102,true)",
                "insert into visualization_linkage_field (id,linkage_id,source_field,target_field) values (202,201,101,802)",
                "insert into visualization_link_jump (id,source_dv_id,source_view_id,checked) values (301,10,101,true)",
                "insert into visualization_link_jump_info (id,link_jump_id,link_type,target_dv_id,source_field_id) values (302,301,'inner',10,801),(303,301,'inner',20,802),(306,301,'inner',10,803)",
                "insert into visualization_link_jump_target_view_info (target_id,link_jump_info_id,target_view_id,target_field_id,target_type) values (304,302,'102','801','view'),(305,303,'701','802','view'),(307,306,'402','803','outerParams')",
                "insert into visualization_outer_params (params_id,visualization_id,checked) values ('401','10',true)",
                "insert into visualization_outer_params_info (params_info_id,params_id,param_name,required,enabled_default,default_value) values ('402','401','region',true,true,'west')",
                "insert into visualization_outer_params_target_view_info (target_id,params_info_id,target_view_id,target_field_id,target_ds_id,match_mode) values ('403','402','102','801','800','self')")) {
            em.createNativeQuery(sql).executeUpdate();
        }
    }

    private static void checkBindings(EntityManager em, String prefix, long canvas, boolean copied) {
        String charts = prefix + "core_chart_view";
        long left = chart(em, charts, canvas, "left");
        long right = chart(em, charts, canvas, "right");
        long query = chart(em, charts, canvas, "query");
        if (copied && (left == 101L || right == 102L)) throw new AssertionError("copy must own its charts");
        var componentData = prefix.isEmpty() ? em.find(DataVisualizationInfo.class, canvas).getComponentData()
                : em.find(SnapshotDataVisualizationInfo.class, canvas).getComponentData();
        equal(Set.of(left, right, query), VisualizationUtils.canvasViewIds(componentData), "canvas chart references");
        if (!componentData.contains("Sales 101")) throw new AssertionError("non-reference text changed");
        String p = prefix + "visualization_";
        var linkage = row(em, "select l.id, l.source_view_id,l.target_view_id,f.source_field,f.target_field from "
                + p + "linkage l join " + p + "linkage_field f on f.linkage_id=l.id where l.dv_id=?1 and l.linkage_active", canvas);
        equal(List.of(left, right, 101L, 802L), List.of(linkage).subList(1, 5), "linkage and dataset fields");
        if (copied && linkage[0].equals(201L)) throw new AssertionError("linkage must have an independent id");
        String expectedParamInfoId = copied ? paramInfoId(em, p, canvas) : "402";
        var jumps = em.createNativeQuery("select j.source_view_id,i.target_dv_id,t.target_view_id,t.target_field_id,t.target_type from "
                + p + "link_jump j join " + p + "link_jump_info i on i.link_jump_id=j.id join "
                + p + "link_jump_target_view_info t on t.link_jump_info_id=i.id where j.source_dv_id=?1 order by i.source_field_id")
                .setParameter(1, canvas).getResultList();
        equal(3, jumps.size(), "jump target count");
        equal(List.of(left, canvas, Long.toString(right), "801", "view"),
                List.of((Object[]) jumps.get(0)), "same-canvas chart jump");
        equal(List.of(left, 20L, "701", "802", "view"),
                List.of((Object[]) jumps.get(1)), "external canvas jump");
        equal(List.of(left, canvas, expectedParamInfoId, "803", "outerParams"),
                List.of((Object[]) jumps.get(2)), "same-canvas outer parameter jump");
        var param = row(em, "select o.params_id,i.params_info_id,i.param_name,i.required,i.enabled_default,i.default_value,t.target_view_id,t.target_field_id,t.target_ds_id,t.match_mode from "
                + p + "outer_params o join " + p + "outer_params_info i on i.params_id=o.params_id join "
                + p + "outer_params_target_view_info t on t.params_info_id=i.params_info_id where o.visualization_id=?1 and o.checked", String.valueOf(canvas));
        equal(List.of("region", true, true, Long.toString(right), "801", "800", "self"),
                List.of(param[2], param[3], param[4], param[6], param[7], param[8], param[9]), "outer parameter options and target");
        if (!String.valueOf(param[5]).contains("west")) throw new AssertionError("default value was not retained");
        if (copied && (param[0].equals("401") || param[1].equals("402"))) {
            throw new AssertionError("outer parameter rows must have independent IDs");
        }
        JsonNode components = JsonUtil.parseObject(componentData, JsonNode.class);
        JsonNode group = components.get(0);
        JsonNode tabs = group.path("propValue").get(1);
        JsonNode views = tabs.path("propValue").get(0).path("componentData");
        JsonNode queryView = views.get(1);
        JsonNode queryConfig = queryView.path("propValue").get(0);
        equal("Sales 101", group.path("propValue").get(0).path("name").asText(), "text containing a chart ID");
        equal(Long.toString(query), queryView.path("id").asText(), "nested query chart ID");
        equal(Long.toString(left), queryView.path("linkage").path("data").get(0).path("id").asText(), "nested linkage chart binding");
        equal(Long.toString(left), queryConfig.path("chartId").asText(), "nested query source chart");
        equal(Long.toString(left), queryConfig.path("checkedFields").get(0).asText(), "nested query first chart binding");
        equal(Long.toString(right), queryConfig.path("checkedFields").get(1).asText(), "nested query second chart binding");
        equal(801, queryConfig.path("checkedFieldsMap").path(Long.toString(left)).asInt(), "query field value remains a dataset field ID");
        equal(802, queryConfig.path("checkedFieldsMap").path(Long.toString(right)).asInt(), "query field value remains a dataset field ID");
        equal("101 preserved value", queryConfig.path("parametersArr").path(Long.toString(left)).get(0).asText(),
                "query parameter binding value");
        equal("unchanged", queryConfig.path("parametersArr").path("900").asText(),
                "non-chart query parameter key");
    }

    private static long chart(EntityManager em, String table, long canvas, String title) {
        return (long) em.createNativeQuery("select id from " + table + " where scene_id=?1 and title=?2")
                .setParameter(1, canvas).setParameter(2, title).getSingleResult();
    }

    private static String paramInfoId(EntityManager em, String prefix, long canvas) {
        return (String) em.createNativeQuery("select i.params_info_id from " + prefix
                        + "outer_params o join " + prefix
                        + "outer_params_info i on i.params_id=o.params_id where o.visualization_id=?1")
                .setParameter(1, String.valueOf(canvas)).getSingleResult();
    }

    private static long count(EntityManager em, String sql, Object value) {
        return ((Number) em.createNativeQuery(sql).setParameter(1, value).getSingleResult()).longValue();
    }

    private static Object[] row(EntityManager em, String sql, Object value) {
        var rows = em.createNativeQuery(sql).setParameter(1, value).getResultList();
        equal(1, rows.size(), sql);
        return (Object[]) rows.getFirst();
    }

    private static void field(Object target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void equal(Object expected, Object actual, String label) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(label + ": expected " + expected + ", got " + actual);
    }
}

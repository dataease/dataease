import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.visualization.request.DataVisualizationBaseRequest;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.entity.*;
import io.dataease.exception.DEException;
import io.dataease.operation.manage.CoreOptRecentManage;
import io.dataease.resource.CoreResourceMoveStore;
import io.dataease.resource.move.*;
import io.dataease.visualization.dao.auto.entity.SnapshotDataVisualizationInfo;
import jakarta.persistence.EntityManager;
import org.hibernate.cfg.Configuration;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;

/** Run against an isolated H2 schema using the real QueryDSL business reads and writes. */
public class CoreBusinessMoveRegression {
    static void require(boolean value) {
        if (!value) throw new AssertionError();
    }

    static void failure(Runnable work) {
        try {
            work.run();
            throw new AssertionError("expected rejection");
        } catch (DEException expected) {
            // Transaction rollback is exercised separately after an injected post-stage failure.
        }
    }

    static void expectConflict(String key, Runnable work) {
        try {
            work.run();
            throw new AssertionError("expected " + key);
        } catch (DEException expected) {
            require(expected.getCategory() == io.dataease.exception.ErrorCategory.CONFLICT);
            require(key.equals(expected.getMessageKey()));
        }
    }

    static void visualization(EntityManager em, long id, long pid, String name, boolean folder) {
        DataVisualizationInfo v = new DataVisualizationInfo();
        v.setId(id); v.setPid(pid); v.setOrgId(1L); v.setType("dashboard");
        v.setNodeType(folder ? "folder" : "leaf"); v.setDeleteFlag(false); v.setName(name);
        v.setContentId("published"); em.persist(v);
    }

    static void aclNode(EntityManager em, long id, long pid) {
        PerBusiResource p = new PerBusiResource();
        p.setId(id); p.setPid(pid); p.setName("test"); p.setOrgId(1L); p.setRtId(1);
        p.setLeaf(false); p.setExtraFlag(0); p.setExtraFlag1(1); p.setCreator(1L); p.setCreateTime(1L);
        em.persist(p);
    }

    static void legacyDashboardFolders(EntityManager em, CoreResourceMoveStore store, ResourceMovePlan[] plan,
                                       AtomicInteger writes, AtomicInteger recentCount) {
        var options = new DataVisualizationBaseRequest();
        // Source 10 and target 20 are top-level folders. Keep each scenario in a rolled-back transaction.
        for (long targetOrg : List.of(1L, 2L)) {
            em.getTransaction().begin();
            aclNode(em, 1000, 0);
            em.find(PerBusiResource.class, 1000L).setOrgRoot(true);
            long targetRoot = 1000;
            if (targetOrg != 1) {
                targetRoot = 2000;
                aclNode(em, targetRoot, 0);
                var root = em.find(PerBusiResource.class, targetRoot);
                root.setOrgRoot(true);
                root.setOrgId(targetOrg);
            }
            em.find(PerBusiResource.class, 10L).setPid(1000L);
            var target = em.find(PerBusiResource.class, 20L);
            target.setOrgId(targetOrg);
            target.setPid(targetRoot);
            em.find(DataVisualizationInfo.class, 20L).setOrgId(targetOrg);
            em.flush();
            options.setExpectedSourcePid(1000L);
            plan[0] = new ResourceMovePlan(1000L, 1L, 1L, List.of(10L, 11L), true, true);
            writes.set(0);
            store.move(BusiResourceEnum.PANEL, 10L, 1000L, options);
            require(writes.get() == 0 && recentCount.get() == 0);

            plan[0] = new ResourceMovePlan(1000L, 1L, targetOrg, List.of(10L, 11L), false, false);
            options.setExpectedSourcePid(0L);
            expectConflict("i18n_error_conflict", () -> store.move(BusiResourceEnum.PANEL, 10L, 20L, options));
            require(writes.get() == 0);
            options.setExpectedSourcePid(1000L);
            store.move(BusiResourceEnum.PANEL, 10L, 20L, options);
            em.clear();
            var moved = em.find(DataVisualizationInfo.class, 10L);
            var draft = em.find(SnapshotDataVisualizationInfo.class, 10L);
            require(moved.getPid() == 20 && moved.getOrgId() == targetOrg);
            require(draft.getPid() == 20 && draft.getOrgId() == targetOrg);
            require(em.find(DataVisualizationInfo.class, 11L).getOrgId() == targetOrg);
            require(em.find(DataVisualizationInfo.class, 20L).getPid() == 0);
            require(em.find(PerBusiResource.class, 20L).getPid() == targetRoot);
            em.getTransaction().rollback();
            em.clear();
            recentCount.set(0);
        }

        // A normal leaf moving into a legacy folder; reject ambiguous roots and divergent metadata.
        for (String mutation : List.of("",
                "update per_busi_resource set org_root=false where id=1000",
                "update per_busi_resource set org_root=true where id=10",
                "update per_busi_resource set leaf=true where id=1000",
                "update per_busi_resource set leaf=true where id=20",
                "update per_busi_resource set org_id=2 where id=20",
                "update per_busi_resource set rt_id=2 where id=1000",
                "update per_busi_resource set org_id=2 where id=1000",
                "insert into snapshot_data_visualization_info (id,pid,org_id) values (20,77,1)")) {
            em.getTransaction().begin();
            aclNode(em, 1000, 0);
            em.find(PerBusiResource.class, 1000L).setOrgRoot(true);
            em.find(PerBusiResource.class, 20L).setPid(1000L);
            em.flush();
            plan[0] = new ResourceMovePlan(10L, 1L, 1L, List.of(11L), false, false);
            options.setExpectedSourcePid(10L);
            if (mutation.isEmpty()) {
                store.move(BusiResourceEnum.PANEL, 11L, 20L, options);
                em.clear();
                require(em.find(DataVisualizationInfo.class, 11L).getPid() == 20);
            } else {
                em.createNativeQuery(mutation).executeUpdate();
                writes.set(0);
                expectConflict("i18n_move_visualization_metadata_mismatch",
                        () -> store.move(BusiResourceEnum.PANEL, 11L, 20L, options));
                require(writes.get() == 0 && recentCount.get() == 0);
            }
            em.getTransaction().rollback();
            em.clear();
            recentCount.set(0);
        }
        // Screens are out of scope. A dashboard leaf cannot own child 11 in either tree.
        for (var type : List.of(BusiResourceEnum.SCREEN, BusiResourceEnum.PANEL)) {
            em.getTransaction().begin();
            aclNode(em, 1000, 0);
            em.find(PerBusiResource.class, 1000L).setOrgRoot(true);
            em.find(PerBusiResource.class, 10L).setPid(1000L);
            if (type == BusiResourceEnum.SCREEN) {
                em.createQuery("update DataVisualizationInfo set type='dataV'").executeUpdate();
                em.createQuery("update PerBusiResource set rtId=2").executeUpdate();
            } else {
                em.find(DataVisualizationInfo.class, 10L).setNodeType("leaf");
                em.find(PerBusiResource.class, 10L).setLeaf(true);
            }
            em.flush();
            plan[0] = new ResourceMovePlan(1000L, 1L, 1L, List.of(10L), false, false);
            options.setExpectedSourcePid(1000L);
            writes.set(0);
            expectConflict("i18n_move_visualization_metadata_mismatch", () -> store.move(type, 10L, 20L, options));
            require(writes.get() == 0);
            em.getTransaction().rollback();
            em.clear();
        }
        // Historical dashboard and destination folder both use pid=0 in the business tables.
        for (String mutation : List.of("",
                "update per_busi_resource set leaf=false where id=11",
                "update per_busi_resource set pid=10 where id=11",
                "update snapshot_data_visualization_info set pid=10 where id=11",
                "update per_busi_resource set pid=11 where id=10",
                "update data_visualization_info set pid=11 where id=10")) {
            em.getTransaction().begin();
            aclNode(em, 1000, 0);
            em.find(PerBusiResource.class, 1000L).setOrgRoot(true);
            var leaf = em.find(PerBusiResource.class, 11L);
            leaf.setPid(1000L);
            leaf.setLeaf(true);
            em.find(DataVisualizationInfo.class, 11L).setPid(0L);
            em.find(PerBusiResource.class, 20L).setPid(1000L);
            em.flush();
            em.createNativeQuery("insert into snapshot_data_visualization_info (id,pid,org_id) values (11,0,1),(20,0,1)")
                    .executeUpdate();
            if (!mutation.isEmpty()) em.createNativeQuery(mutation).executeUpdate();
            em.clear();
            writes.set(0);
            plan[0] = new ResourceMovePlan(1000L, 1L, 1L, List.of(11L), false, false);
            options.setExpectedSourcePid(1000L);
            if (mutation.isEmpty()) {
                store.move(BusiResourceEnum.PANEL, 11L, 20L, options);
                em.clear();
                require(em.find(DataVisualizationInfo.class, 11L).getPid() == 20);
                require(em.find(SnapshotDataVisualizationInfo.class, 11L).getPid() == 20);
                require(em.find(DataVisualizationInfo.class, 20L).getPid() == 0);
            } else {
                expectConflict("i18n_move_visualization_metadata_mismatch",
                        () -> store.move(BusiResourceEnum.PANEL, 11L, 20L, options));
                require(writes.get() == 0 && recentCount.get() == 0);
            }
            em.getTransaction().rollback();
            em.clear();
            recentCount.set(0);
        }
        System.out.println("PASS legacy dashboard folders and leaves, cross-org subtree, same-root no-op and invalid metadata");
    }

    static void globalRootNameConflict(EntityManager em, CoreResourceMoveStore store, ResourceMovePlan[] plan,
                                       AtomicInteger writes) {
        var options = new DataVisualizationBaseRequest();
        options.setExpectedSourcePid(10L);
        plan[0] = new ResourceMovePlan(10L, 1L, null, List.of(11L), false, true);
        for (String scenario : List.of("legacy folder", "legacy leaf", "true global duplicate", "missing registry", "divergent draft")) {
            em.getTransaction().begin();
            aclNode(em, 2000, 0);
            var root = em.find(PerBusiResource.class, 2000L);
            root.setOrgId(2L);
            root.setOrgRoot(true);
            boolean leaf = scenario.equals("legacy leaf");
            visualization(em, 30, 0, "child", !leaf);
            em.find(DataVisualizationInfo.class, 30L).setOrgId(2L);
            if (!scenario.equals("missing registry")) {
                aclNode(em, 30, 2000);
                em.find(PerBusiResource.class, 30L).setOrgId(2L);
                em.find(PerBusiResource.class, 30L).setLeaf(leaf);
            }
            if (scenario.equals("true global duplicate")) {
                visualization(em, 31, 0, "child", false);
                em.find(DataVisualizationInfo.class, 31L).setOrgId(null);
                aclNode(em, 31, 0);
                em.find(PerBusiResource.class, 31L).setOrgId(null);
            }
            if (scenario.equals("divergent draft")) {
                var draft = new SnapshotDataVisualizationInfo();
                draft.setId(30L); draft.setPid(99L); draft.setOrgId(2L);
                em.persist(draft);
            }
            em.flush();
            writes.set(0);
            if (scenario.equals("legacy folder") || leaf) {
                store.move(BusiResourceEnum.PANEL, 11L, 0L, options);
                em.clear();
                var moved = em.find(DataVisualizationInfo.class, 11L);
                require(moved.getPid() == 0 && moved.getOrgId() == null);
                require(em.find(PerBusiResource.class, 30L).getPid() == 2000);
            } else {
                expectConflict("i18n_resource_name_repeat", () -> store.move(BusiResourceEnum.PANEL, 11L, 0L, options));
                require(writes.get() == 0);
            }
            em.getTransaction().rollback();
            em.clear();
        }
    }

    static void batchGlobalNameChecks(EntityManager em, CoreResourceMoveStore store, ResourceMovePlan[] plan) {
        var statistics = em.getEntityManagerFactory().unwrap(org.hibernate.SessionFactory.class).getStatistics();
        var options = new DataVisualizationBaseRequest();
        options.setExpectedSourcePid(10L);
        plan[0] = new ResourceMovePlan(10L, 1L, null, List.of(11L), false, true);
        long singleOrgMoveStatements = 0;
        for (int count : List.of(1, 40)) {
            em.getTransaction().begin();
            for (int i = 0; i < count; i++) {
                long org = 4000L + i, root = 5000L + i, folder = 6000L + i;
                aclNode(em, root, 0);
                var rootRow = em.find(PerBusiResource.class, root);
                rootRow.setOrgId(org); rootRow.setOrgRoot(true);
                visualization(em, folder, 0, "child", true);
                em.find(DataVisualizationInfo.class, folder).setOrgId(org);
                aclNode(em, folder, root);
                em.find(PerBusiResource.class, folder).setOrgId(org);
            }
            em.flush(); em.clear();
            statistics.clear();
            store.move(BusiResourceEnum.PANEL, 11L, 0L, options);
            long statements = statistics.getPrepareStatementCount();
            if (count == 1) singleOrgMoveStatements = statements;
            else require(statements == singleOrgMoveStatements);
            em.getTransaction().rollback(); em.clear();
        }
        System.out.println("PASS 1 vs 40 same-name organizations: move uses "
                + singleOrgMoveStatements + " in both cases");
    }

    public static void main(String[] args) {
        var cfg = new Configuration().addAnnotatedClass(DataVisualizationInfo.class)
                .addAnnotatedClass(CoreDatasetGroup.class).addAnnotatedClass(CoreDatasource.class)
                .addAnnotatedClass(SnapshotDataVisualizationInfo.class).addAnnotatedClass(PerBusiResource.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:core_move;DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.generate_statistics", "true");
        AtomicInteger writes = new AtomicInteger();
        cfg.setStatementInspector(sql -> {
            String statement = sql.stripLeading().toLowerCase(java.util.Locale.ROOT);
            if (statement.startsWith("insert ") || statement.startsWith("update ") || statement.startsWith("delete ")) {
                writes.incrementAndGet();
            }
            return sql;
        });
        io.dataease.permission.util.V3UserUtil.setUid(77L);
        var messages = new io.dataease.i18n.DeReloadableResourceBundleMessageSource();
        messages.setBasename("classpath:i18n/core");
        new io.dataease.i18n.Translator().setMessageSource(messages);
        try (var factory = cfg.buildSessionFactory(); var em = factory.createEntityManager()) {
            AtomicInteger recentCount = new AtomicInteger();
            var recent = new CoreOptRecentManage() {
                @Override public void saveOpt(Long id, int type, int opt) { recentCount.incrementAndGet(); }
            };
            ResourceMovePlan[] plan = {null};
            var changed = new AtomicInteger();
            var guard = new ResourceMoveGuard() {
                public void lock() { }
                public void markChanged() { changed.incrementAndGet(); }
                public long version() { return changed.get(); }
            };
            var store = new CoreResourceMoveStore(new JPAQueryFactory(em), (cmd, work) -> work.accept(plan[0]), recent, guard);
            var opts = new DataVisualizationBaseRequest();
            em.getTransaction().begin();
            visualization(em, 10, 0, "source", true);
            visualization(em, 11, 10, "child", false);
            visualization(em, 20, 0, "target", true);
            visualization(em, 21, 20, "source", false);
            var draft = new SnapshotDataVisualizationInfo();
            draft.setId(10L); draft.setPid(0L); draft.setOrgId(1L); draft.setContentId("unpublished");
            em.persist(draft); em.flush(); em.clear();
            failure(() -> store.move(BusiResourceEnum.PANEL, 10L, 20L, opts)); // same name, different node type
            failure(() -> store.move(BusiResourceEnum.PANEL, 10L, 11L, opts));
            em.remove(em.find(DataVisualizationInfo.class, 21L)); em.flush(); em.clear();
            aclNode(em, 11, 10); em.flush();
            failure(() -> store.move(BusiResourceEnum.PANEL, 10L, 20L, opts)); // mixed enterprise descendant
            aclNode(em, 10, 0); aclNode(em, 20, 0); em.flush(); em.clear();
            plan[0] = new ResourceMovePlan(0L, 1L, 2L, List.of(10L, 11L), false, true);
            em.getTransaction().commit();

            batchGlobalNameChecks(em, store, plan);
            globalRootNameConflict(em, store, plan, writes);
            recentCount.set(0);
            legacyDashboardFolders(em, store, plan, writes, recentCount);
            em.getTransaction().begin();
            plan[0] = new ResourceMovePlan(10L, 1L, 1L, List.of(11L), true, false);
            writes.set(0);
            store.move(BusiResourceEnum.PANEL, 11L, 10L, opts);
            require(writes.get() == 0 && recentCount.get() == 0 && changed.get() == 0);
            em.getTransaction().commit();
            plan[0] = new ResourceMovePlan(0L, 1L, 1L, List.of(10L, 11L), false, false);
            // A stale client parent and inconsistent stored parents require different guidance.
            opts.setExpectedSourcePid(9L);
            em.getTransaction().begin();
            writes.set(0);
            try {
                store.move(BusiResourceEnum.PANEL, 10L, 20L, opts);
                throw new AssertionError("expected stale parent rejection");
            } catch (DEException expected) {
                require(expected.getCode() == 50005 && "i18n_error_conflict".equals(expected.getMessageKey()));
            }
            require(writes.get() == 0);
            em.getTransaction().rollback(); em.clear();
            opts.setExpectedSourcePid(0L);
            for (String mutation : List.of(
                    "update data_visualization_info set pid=9 where id=10",
                    "update data_visualization_info set org_id=null where id=10",
                    "update data_visualization_info set org_id=3 where id=11",
                    "update per_busi_resource set org_id=null where id=11",
                    "update per_busi_resource set pid=9 where id=11",
                    "update snapshot_data_visualization_info set org_id=null where id=10",
                    "insert into snapshot_data_visualization_info (id,pid,org_id) values (11,77,1)",
                    "insert into snapshot_data_visualization_info (id,pid,org_id) values (11,10,3)",
                    "update data_visualization_info set org_id=null where id=20",
                    "update per_busi_resource set pid=9 where id=20",
                    "update per_busi_resource set org_id=3 where id=20",
                    "insert into snapshot_data_visualization_info (id,pid,org_id) values (20,0,null)",
                    "insert into snapshot_data_visualization_info (id,pid,org_id) values (20,77,1)")) {
                em.getTransaction().begin();
                em.createNativeQuery(mutation).executeUpdate();
                writes.set(0);
                try {
                    store.move(BusiResourceEnum.PANEL, 10L, 20L, opts);
                    throw new AssertionError("expected inconsistency: " + mutation);
                } catch (DEException expected) {
                    require(expected.getCategory() == io.dataease.exception.ErrorCategory.CONFLICT);
                    require("i18n_move_visualization_metadata_mismatch".equals(expected.getMessageKey()));
                }
                require(writes.get() == 0 && recentCount.get() == 0 && changed.get() == 0);
                em.getTransaction().rollback(); em.clear();
            }
            em.getTransaction().begin();
            opts.setExpectedSourcePid(null);
            em.createQuery("update DataVisualizationInfo set orgId=null").executeUpdate();
            em.createQuery("update SnapshotDataVisualizationInfo set orgId=null").executeUpdate();
            em.createQuery("update PerBusiResource set orgId=null").executeUpdate();
            plan[0] = new ResourceMovePlan(0L, null, null, List.of(10L, 11L), false, false);
            store.move(BusiResourceEnum.PANEL, 10L, 20L, opts);
            require(recentCount.get() == 1);
            em.getTransaction().rollback(); em.clear();
            recentCount.set(0);
            plan[0] = new ResourceMovePlan(0L, 1L, 2L, List.of(10L, 11L), false, true);
            em.getTransaction().begin();
            store.move(BusiResourceEnum.PANEL, 10L, 999L, opts); // virtual organization root
            em.getTransaction().rollback(); em.clear();
            require(em.find(DataVisualizationInfo.class, 10L).getPid() == 0);
            require(em.find(SnapshotDataVisualizationInfo.class, 10L).getPid() == 0);

            em.getTransaction().begin();
            store.move(BusiResourceEnum.PANEL, 10L, 999L, opts);
            em.getTransaction().commit(); em.clear();
            require(recentCount.get() == 2); // first invocation rolled back after the business stage
            var moved = em.find(DataVisualizationInfo.class, 10L);
            var movedDraft = em.find(SnapshotDataVisualizationInfo.class, 10L);
            var child = em.find(DataVisualizationInfo.class, 11L);
            require(moved.getPid() == 999 && moved.getOrgId() == 2 && moved.getContentId().equals("published"));
            require(movedDraft.getPid() == 999 && movedDraft.getOrgId() == 2 && movedDraft.getContentId().equals("unpublished"));
            require(child.getPid() == 10 && child.getOrgId() == 2);
            require(moved.getUpdateTime() != null && Objects.equals(moved.getUpdateTime(), movedDraft.getUpdateTime()));
            require(child.getUpdateTime() == null);
            require(em.find(SnapshotDataVisualizationInfo.class, 11L) == null);
            plan[0] = null;
            em.getTransaction().begin();
            for (long number : List.of(100L, 101L)) {
                CoreDatasetGroup dataset = new CoreDatasetGroup();
                dataset.setId(number); dataset.setName("ds-" + number); dataset.setPid(0L);
                dataset.setNodeType(number == 100 ? "dataset" : "folder");
                dataset.setInfo("dataset-body"); em.persist(dataset);
                // The business move reads structural columns only, even when credentials are unavailable.
                em.createNativeQuery("insert into core_datasource(id,name,pid,type,configuration,create_time,update_time) "
                        + "values (:id,:name,0,:type,'synthetic',1,1)")
                        .setParameter("id", number).setParameter("name", "src-" + number)
                        .setParameter("type", number == 100 ? "mysql" : "folder").executeUpdate();
                visualization(em, number, 0L, "screen-" + number, number == 101);
                em.find(DataVisualizationInfo.class, number).setType("dataV");
            }
            em.flush(); em.clear();
            for (var type : List.of(BusiResourceEnum.SCREEN, BusiResourceEnum.DATASET, BusiResourceEnum.DATASOURCE)) {
                int before = recentCount.get();
                store.move(type, 100L, 101L, opts);
                require(recentCount.get() == before + 1);
                writes.set(0);
                store.move(type, 100L, 101L, opts);
                require(writes.get() == 0 && recentCount.get() == before + 1);
            }
            em.getTransaction().commit(); em.clear();
            require(em.find(CoreDatasetGroup.class, 100L).getPid() == 101);
            require(em.find(CoreDatasetGroup.class, 100L).getInfo().equals("dataset-body"));
            require(em.find(CoreDatasetGroup.class, 100L).getLastUpdateTime() != null);
            require(em.find(CoreDatasetGroup.class, 101L).getLastUpdateTime() == null);
            require(em.createQuery("select d.updateBy from CoreDatasource d where d.id=100", Long.class).getSingleResult() == 77L);
            require(em.createQuery("select d.updateTime from CoreDatasource d where d.id=100", Long.class).getSingleResult() > 1L);
            require(em.createQuery("select d.updateTime from CoreDatasource d where d.id=101", Long.class).getSingleResult() == 1L);
            require(em.createQuery("select d.pid from CoreDatasource d where d.id=100", Long.class).getSingleResult() == 101);
            require(em.createQuery("select d.type from CoreDatasource d where d.id=100", String.class).getSingleResult().equals("mysql"));
            require(em.find(DataVisualizationInfo.class, 100L).getPid() == 101);
            require(em.find(SnapshotDataVisualizationInfo.class, 100L) == null);
            em.getTransaction().begin();
            CoreDatasetGroup wide = new CoreDatasetGroup();
            wide.setId(5000L); wide.setPid(0L); wide.setName("wide"); wide.setNodeType("folder");
            em.persist(wide); em.flush();
            for (long i = 1; i <= 1200; i++) {
                CoreDatasetGroup leaf = new CoreDatasetGroup();
                leaf.setId(5000 + i); leaf.setPid(5000L); leaf.setNodeType("dataset"); leaf.setName("item-" + i);
                em.persist(leaf);
                if (i % 200 == 0) { em.flush(); em.clear(); }
            }
            factory.getStatistics().clear();
            long started = System.nanoTime();
            store.move(BusiResourceEnum.DATASET, 5000L, 101L, opts);
            long elapsed = (System.nanoTime() - started) / 1000000L;
            var statements = factory.getStatistics().getPrepareStatementCount();
            require(statements < 30);
            em.getTransaction().commit(); em.clear();
            require(em.find(CoreDatasetGroup.class, 5000L).getPid() == 101);
            require(em.find(CoreDatasetGroup.class, 6200L).getPid() == 5000);
            System.out.println("PASS community wide folder (1200 leaves), SQL=" + statements + ", local H2 milliseconds=" + elapsed);
            System.out.println("PASS enterprise source/descendants/target and draft consistency; null ownership accepted, mismatch zero DML");
            System.out.println("PASS root-only audit metadata, shared canvas/draft timestamp and no-op zero DML/recent");
            System.out.println("PASS all four core types, same-parent no-op, dataset contents and datasource type");
            System.out.println("PASS business subtree validation, targeted draft update, virtual root, rollback and cross-org metadata");
        }
    }
}

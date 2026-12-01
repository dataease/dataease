# GaussDB 多租库统计

> 查看已启用多租库的资源计划和用量指标时读。

需核对实例功能和当前用户权限。

例如 `SELECT * FROM gs_resplan_cgroup_info()` 读取已启用多租功能时可见的资源信息。

### get_instr_db_rt_percentile

- `get_instr_db_rt_percentile()` → record。

### get_instr_sql_count_info

- `get_instr_sql_count_info()` → record。

### gs_get_pdb_tablespace_location

- `gs_get_pdb_tablespace_location(pdb_id oid in, tablespace_oid oid in)` → text。

### gs_resplan_cgroup_info

- `gs_resplan_cgroup_info()` → setof record。

### gs_resplan_shared_memory_info

- `gs_resplan_shared_memory_info()` → setof record。

### gs_resplan_stat_info

- `gs_resplan_stat_info(view_type integer)` → setof record。

[华为云 GaussDB 集中式 V2.0-8.x · 多租数据库函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1683.html)

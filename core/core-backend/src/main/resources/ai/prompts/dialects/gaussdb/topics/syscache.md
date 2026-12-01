# GaussDB 全局缓存统计

> 读取实例全局缓存中的对象或数据库统计时读。

需核对实例功能和当前用户权限。

例如 `SELECT * FROM gs_gsc_dbstat_info()` 读取缓存统计，先核对 SYSADMIN 权限及租户可见范围。

### gs_gsc_catalog_detail

- `gs_gsc_catalog_detail(database_id default NULL, rel_id default NULL)` → Tuple。需 SYSADMIN 权限。

### gs_gsc_dbstat_info

- `gs_gsc_dbstat_info(database_id default NULL)` → Tuple。需 SYSADMIN 权限。

### gs_gsc_table_detail

- `gs_gsc_table_detail(database_id default NULL, rel_id default NULL)` → Tuple。需 SYSADMIN 权限。

[华为云 GaussDB 集中式 V2.0-8.x · Global SysCache特性函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0409.html)

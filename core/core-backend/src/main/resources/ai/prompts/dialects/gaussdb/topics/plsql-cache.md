# GaussDB 过程缓存统计

> 读取过程缓存的内存数据时读。

需核对实例功能和当前用户权限。

例如可从 `gs_plsql_memory_object_detail` 对应的返回行中取需要的列，再按本库权限读取。

- `gs_plsql_memory_object_detail(db_oid, obj_oid, obj_type)` → Tuple。需 SYSADMIN 权限。

[华为云 GaussDB 集中式 V2.0-8.x · Global Plsql Cache特性函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0413.html)

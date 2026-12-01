# GaussDB 全局临时表信息

> 查询临时表的统计、关联会话或冻结事务信息时读。

需核对实例功能和当前用户权限。

例如 `SELECT * FROM pg_get_gtt_relstats(temp_oid)`，其中 temp_oid 指向本库的全局临时表。

### pg_get_gtt_relstats

- `pg_get_gtt_relstats(relOid)` → record。

### pg_get_gtt_statistics

- `pg_get_gtt_statistics(relOid, attnum, ''::text)` → record。

### pg_gtt_attached_pid

- `pg_gtt_attached_pid(relOid)` → record。

### pg_list_gtt_relfrozenxids

- `pg_list_gtt_relfrozenxids()` → record。

[华为云 GaussDB 集中式 V2.0-8.x · 全局临时表函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0402.html)

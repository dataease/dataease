# GaussDB 容灾状态

> 查看容灾节点的复制状态与恢复目标时读。

需核对实例功能和当前用户权限。

例如 `SELECT gs_hadr_in_recovery()` 供启用了跨区域容灾且具有相应权限的实例检查恢复状态。

### gs_get_dorado_state

- `gs_get_dorado_state()` → record。

### gs_get_local_barrier_status

- `gs_get_local_barrier_status()` → text。

### gs_hadr_in_recovery

- `gs_hadr_in_recovery()` → Boolean。

### gs_hadr_local_rto_and_rpo_stat

- `gs_hadr_local_rto_and_rpo_stat()`

### gs_hadr_remote_rto_and_rpo_stat

- `gs_hadr_remote_rto_and_rpo_stat()`

### gs_is_wal_truncate_complete

- `gs_is_wal_truncate_complete()` → Boolean。

[华为云 GaussDB 集中式 V2.0-8.x · 双数据库实例容灾查询函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0387.html)

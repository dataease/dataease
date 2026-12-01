# GaussDB 复制状态

> 读取复制槽和复制原点的状态时读。

需核对实例功能和当前用户权限。

例如 `SELECT COUNT(*) FROM pg_get_replication_slots()` 统计当前身份可见的复制槽数量。

### gs_get_logical_decode_parameter

- `gs_get_logical_decode_parameter()`

### gs_get_parallel_decode_status

- `gs_get_parallel_decode_status()`

### gs_get_slot_decoded_wal_time

- `gs_get_slot_decoded_wal_time(slot_name)`

### pg_get_replication_slots

- `pg_get_replication_slots()` → text、text、text、oid、boolean、xid、xid、text、boolean、text、xid、xid、text。

### pg_replication_origin_oid

- `pg_replication_origin_oid (node_name)` → oid。需 SYSADMIN 权限。

### pg_replication_origin_session_is_setup

- `pg_replication_origin_session_is_setup ()` → boolean。需 SYSADMIN 权限。

### pg_show_replication_origin_status

- `pg_show_replication_origin_status()` 需 SYSADMIN 权限。

[华为云 GaussDB 集中式 V2.0-8.x · 逻辑复制函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0391.html)

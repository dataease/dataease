# GaussDB 事务与快照信息

> 读取已有的事务快照信息时读。

需核对实例功能和当前用户权限。

例如 `SELECT txid_snapshot_xmax(txid_current_snapshot())` 读取当前快照的事务边界。

### gs_get_current_version

- `gs_get_current_version()` → char。

### gs_get_kernel_info

- `gs_get_kernel_info()`

### pg_control_checkpoint

- `pg_control_checkpoint()` → SETOF record。

### pg_control_system

- `pg_control_system()` → SETOF record。

### txid_current_snapshot

- `txid_current_snapshot()` → txid_snapshot。

### txid_snapshot_xip

- `txid_snapshot_xip(txid_snapshot)` → setof bigint。

### txid_snapshot_xmax

- `txid_snapshot_xmax(txid_snapshot)` → bigint。

### txid_snapshot_xmin

- `txid_snapshot_xmin(txid_snapshot)` → bigint。

### txid_visible_in_snapshot

- `txid_visible_in_snapshot(bigint, txid_snapshot)` → Boolean。

[华为云 GaussDB 集中式 V2.0-8.x · 事务ID和快照](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2056.html)

# GaussDB 恢复状态

> 查看恢复状态和最近已应用的事务时间时读。

需核对实例功能和当前用户权限。

例如 `pg_is_in_recovery()` 判断当前连接的节点是否处于恢复中。

### gs_get_active_archiving_standby

- `gs_get_active_archiving_standby()` → text，，int。

### pg_is_in_recovery

- `pg_is_in_recovery()` → Boolean。

### pg_is_xlog_replay_paused

- `pg_is_xlog_replay_paused()` → Boolean。

### pg_last_xact_replay_timestamp

- `pg_last_xact_replay_timestamp()` → timestamp with time zone。

### pg_last_xlog_receive_location

- `pg_last_xlog_receive_location()` → text。

### pg_last_xlog_replay_location

- `pg_last_xlog_replay_location()` → text。

[华为云 GaussDB 集中式 V2.0-8.x · 恢复控制函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2058.html)

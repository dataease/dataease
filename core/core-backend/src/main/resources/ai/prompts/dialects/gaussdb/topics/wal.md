# GaussDB 日志位置

> 读取 WAL 位置或计算日志位置差值时读。

需核对实例功能和当前用户权限。

例如 `pg_current_xlog_location()` 读取适用节点上的当前日志位置。读取发生在不同时间可以得到不同值。

### gs_current_xlog_insert_end_location

- `gs_current_xlog_insert_end_location()` → text。

### gs_get_barrier_lsn

- `gs_get_barrier_lsn(barrier_name text)` → text。需 SYSADMIN 权限。

### gs_is_dw_io_blocked

- `gs_is_dw_io_blocked()` → Boolean。需 SYSADMIN 权限。

### pg_current_xlog_insert_location

- `pg_current_xlog_insert_location()` → text。

### pg_current_xlog_location

- `pg_current_xlog_location()` → text。

### pg_xlog_location_diff

- `pg_xlog_location_diff(location text, location text)` → numeric。

### pg_xlogfile_name

- `pg_xlogfile_name(location text)` → text。

### pg_xlogfile_name_offset

- `pg_xlogfile_name_offset(location text)` → text,integer。

[华为云 GaussDB 集中式 V2.0-8.x · 备份控制函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2057.html)

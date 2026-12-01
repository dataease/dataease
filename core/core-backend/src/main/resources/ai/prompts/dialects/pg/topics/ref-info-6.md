# 角色、可见性与系统目录 · pg_index_has_property 至 pg_snapshot_xmax

> 查询数据库对象、权限、会话或服务器状态时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## pg_index_has_property

检查对应索引访问方法、索引或索引列是否具备指定属性，不适用的属性可返回 NULL。

- `pg_index_has_property(index regclass, property text) → boolean`

目录重载（参数 → 返回）

- `pg_index_has_property(regclass, text) → boolean`

例如 `SELECT pg_index_has_property('pg_class_oid_index'::regclass,'clusterable')`。

## pg_indexam_has_property

检查对应索引访问方法、索引或索引列是否具备指定属性，不适用的属性可返回 NULL。

- `pg_indexam_has_property(am oid, property text) → boolean`

目录重载（参数 → 返回）

- `pg_indexam_has_property(oid, text) → boolean`

例如 `SELECT pg_indexam_has_property(oid,'can_unique') FROM pg_am WHERE amname='btree'`。

## pg_input_error_info

检查文本是否可作为某类型的输入，或返回转换错误细节。取决于该类型输入函数能否提供软错误。

- `pg_input_error_info(value text, type_name text)(message text, detail text, hint text, sql_error_code text) → record`

目录重载（参数 → 返回）

- `pg_input_error_info(value text, type_name text, OUT message text, OUT detail text, OUT hint text, OUT sql_error_code text) → record`

例如 `pg_input_error_info('Q2','integer')`。

## pg_input_is_valid

检查文本是否可作为某类型的输入，或返回转换错误细节。取决于该类型输入函数能否提供软错误。

- `pg_input_is_valid(string text, type text) → boolean`

目录重载（参数 → 返回）

- `pg_input_is_valid(text, text) → boolean`

例如 `pg_input_is_valid('Q2','integer')`。

## pg_is_other_temp_schema

取本会话临时模式的 OID，或判断某模式是否属于另一个会话。

- `pg_is_other_temp_schema(oid) → boolean`

目录重载（参数 → 返回）

- `pg_is_other_temp_schema(oid) → boolean`

例如 `SELECT pg_is_other_temp_schema('pg_catalog'::regnamespace)`。公共目录不是其他会话的临时模式，得 false。

## pg_jit_available

检查服务器是否可用 JIT 实现。

- `pg_jit_available() → boolean`

目录重载（参数 → 返回）

- `pg_jit_available() → boolean`

例如 `pg_jit_available()`。

## pg_last_committed_xact

查询提交时间或来源。服务器需启用 track_commit_timestamp 并仍保有相应记录。

- `pg_last_committed_xact()(xid xid, timestamp timestamp with time zone, roident oid) → record`

目录重载（参数 → 返回）

- `pg_last_committed_xact(OUT xid xid, OUT "timestamp" timestamptz, OUT roident oid) → record`

例如 `SELECT pg_last_committed_xact()`。

## pg_listening_channels

查询已监听频道或异步通知队列使用比例。

- `pg_listening_channels() → setof text`

目录重载（参数 → 返回）

- `pg_listening_channels() → SETOF text`

例如 `pg_listening_channels()`。

## pg_my_temp_schema

取本会话临时模式的 OID，或判断某模式是否属于另一个会话。

- `pg_my_temp_schema() → oid`

目录重载（参数 → 返回）

- `pg_my_temp_schema() → oid`

例如 `SELECT pg_my_temp_schema()`。

## pg_notification_queue_usage

查询已监听频道或异步通知队列使用比例。

- `pg_notification_queue_usage() → double precision`

目录重载（参数 → 返回）

- `pg_notification_queue_usage() → float8`

例如 `pg_notification_queue_usage()`。

## pg_opclass_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_opclass_is_visible(opclass oid) → boolean`

目录重载（参数 → 返回）

- `pg_opclass_is_visible(oid) → boolean`

例如 `SELECT pg_opclass_is_visible(oid) FROM pg_opclass ORDER BY oid LIMIT 1`。

## pg_operator_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_operator_is_visible(operator oid) → boolean`

目录重载（参数 → 返回）

- `pg_operator_is_visible(oid) → boolean`

例如 `SELECT pg_operator_is_visible(oid) FROM pg_operator ORDER BY oid LIMIT 1`。

## pg_opfamily_is_visible

判断此类目录对象是否在当前 search_path 中可用未限定名称解析。

- `pg_opfamily_is_visible(opclass oid) → boolean`

目录重载（参数 → 返回）

- `pg_opfamily_is_visible(oid) → boolean`

例如 `SELECT pg_opfamily_is_visible(oid) FROM pg_opfamily ORDER BY oid LIMIT 1`。

## pg_options_to_table

把配置项 text[] 拆成名称和值两列。

- `pg_options_to_table(options_array text[])(option_name text, option_value text) → setof record`

目录重载（参数 → 返回）

- `pg_options_to_table(options_array text[], OUT option_name text, OUT option_value text) → SETOF record`

例如 `pg_options_to_table(ARRAY['fillfactor=80'])`。

## pg_postmaster_start_time

pg_conf_load_time / pg_postmaster_start_time，分别返回配置最近加载时间、数据库主进程启动时间。

- `pg_postmaster_start_time() → timestamp with time zone`

目录重载（参数 → 返回）

- `pg_postmaster_start_time() → timestamptz`

例如 `pg_postmaster_start_time()`。

## pg_safe_snapshot_blocking_pids

列出阻塞目标后端取得锁或安全快照的进程 ID。

- `pg_safe_snapshot_blocking_pids(integer) → integer[]`

目录重载（参数 → 返回）

- `pg_safe_snapshot_blocking_pids(integer) → integer[]`

例如 `pg_safe_snapshot_blocking_pids(pg_backend_pid())`。

## pg_settings_get_flags

返回指定配置项支持的属性标志。

- `pg_settings_get_flags(guc text) → text[]`

目录重载（参数 → 返回）

- `pg_settings_get_flags(text) → text[]`

例如 `SELECT pg_settings_get_flags('work_mem')`。输出适用于该设置的标志数组。

## pg_snapshot_xip

pg_snapshot_xip / txid_snapshot_xip / pg_snapshot_xmin / txid_snapshot_xmin / pg_snapshot_xmax / txid_snapshot_xmax，分别取快照中的进行中事务集合、下界或上界。旧 txid 接口接受 txid_snapshot。

- `pg_snapshot_xip(pg_snapshot) → setof xid8`

目录重载（参数 → 返回）

- `pg_snapshot_xip(pg_snapshot) → SETOF xid8`

例如 `SELECT * FROM pg_snapshot_xip('10:20:12,15'::pg_snapshot)`。样本快照列出进行中事务 12、15。

## pg_snapshot_xmax

pg_snapshot_xip / txid_snapshot_xip / pg_snapshot_xmin / txid_snapshot_xmin / pg_snapshot_xmax / txid_snapshot_xmax，分别取快照中的进行中事务集合、下界或上界。旧 txid 接口接受 txid_snapshot。

- `pg_snapshot_xmax(pg_snapshot) → xid8`

目录重载（参数 → 返回）

- `pg_snapshot_xmax(pg_snapshot) → xid8`

例如 `SELECT pg_snapshot_xmax(pg_current_snapshot())`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-info.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

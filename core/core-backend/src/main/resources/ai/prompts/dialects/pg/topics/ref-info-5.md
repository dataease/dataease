# 角色、可见性与系统目录 · pg_get_indexdef 至 pg_index_column_has_property

> 查询数据库对象、权限、会话或服务器状态时读。

按当前连接角色解释可见性。对象参数优先显式转 regclass/regtype 等。获取源定义、统计或监控数据可能需要额外角色，记录也可能已被清除。

## pg_get_indexdef

根据对象 OID 反编译目录定义，返回可读的 SQL indexdef。

- `pg_get_indexdef(index oid [, column integer, pretty boolean ]) → text`

目录重载（参数 → 返回）

- `pg_get_indexdef(oid) → text`
- `pg_get_indexdef(oid, integer, boolean) → text`

例如 `SELECT pg_get_indexdef('pg_class_oid_index'::regclass)`。

## pg_get_keywords

列出服务器词法关键字及其类别。

- `pg_get_keywords()(word text, catcode "char", barelabel boolean, catdesc text, baredesc text) → setof record`

目录重载（参数 → 返回）

- `pg_get_keywords(OUT word text, OUT catcode "char", OUT barelabel boolean, OUT catdesc text, OUT baredesc text) → SETOF record`

例如 `SELECT word FROM pg_get_keywords() WHERE word='select'`。

## pg_get_multixact_members

列出一个 MultiXact 的事务成员与锁模式。

- `pg_get_multixact_members(multixid xid)(xid xid, mode text) → setof record`

目录重载（参数 → 返回）

- `pg_get_multixact_members(multixid xid, OUT xid xid, OUT mode text) → SETOF record`

例如 `SELECT * FROM pg_get_multixact_members($1::xid)`。参数传仍有效的 MultiXact ID，返回成员事务 ID 和锁模式。

## pg_get_object_address

在人读名称、结构化标识与目录对象地址（类 OID、对象 OID、子 ID）间转换。

- `pg_get_object_address(type text, object_names text[], object_args text[])(classid oid, objid oid, objsubid integer) → record`

目录重载（参数 → 返回）

- `pg_get_object_address(type text, object_names text[], object_args text[], OUT classid oid, OUT objid oid, OUT objsubid integer) → record`

例如 `SELECT pg_get_object_address('table',ARRAY['pg_catalog','pg_class'],ARRAY[]::text[])`。

## pg_get_partition_constraintdef

根据对象 OID 反编译目录定义，返回可读的 SQL partition constraintdef。

- `pg_get_partition_constraintdef(table oid) → text`

目录重载（参数 → 返回）

- `pg_get_partition_constraintdef(oid) → text`

例如 `SELECT pg_get_partition_constraintdef('orders_2025'::regclass)`。返回子分区边界对应的条件。

## pg_get_partkeydef

根据对象 OID 反编译目录定义，返回可读的 SQL partkeydef。

- `pg_get_partkeydef(table oid) → text`

目录重载（参数 → 返回）

- `pg_get_partkeydef(oid) → text`

例如 `SELECT pg_get_partkeydef('orders'::regclass)`。分区父表返回分区策略与键。

## pg_get_ruledef

根据对象 OID 反编译目录定义，返回可读的 SQL ruledef。

- `pg_get_ruledef(rule oid [, pretty boolean ]) → text`

目录重载（参数 → 返回）

- `pg_get_ruledef(oid) → text`
- `pg_get_ruledef(oid, boolean) → text`

例如 `SELECT pg_get_ruledef(oid) FROM pg_rewrite LIMIT 1`。返回该对象定义的 SQL 文本。

## pg_get_serial_sequence

查找 serial 或 identity 列关联的序列名。

- `pg_get_serial_sequence(table text, column text) → text`

目录重载（参数 → 返回）

- `pg_get_serial_sequence(text, text) → text`

例如 `SELECT pg_get_serial_sequence('public.orders','id')`。id 为 identity 或 serial 时返回归属序列名，否则为 NULL。

## pg_get_statisticsobjdef

根据对象 OID 反编译目录定义，返回可读的 SQL statisticsobjdef。

- `pg_get_statisticsobjdef(statobj oid) → text`

目录重载（参数 → 返回）

- `pg_get_statisticsobjdef(oid) → text`

例如 `SELECT pg_get_statisticsobjdef(oid) FROM pg_statistic_ext LIMIT 1`。返回该对象定义的 SQL 文本。

## pg_get_triggerdef

根据对象 OID 反编译目录定义，返回可读的 SQL triggerdef。

- `pg_get_triggerdef(trigger oid [, pretty boolean ]) → text`

目录重载（参数 → 返回）

- `pg_get_triggerdef(oid) → text`
- `pg_get_triggerdef(oid, boolean) → text`

例如 `SELECT pg_get_triggerdef(oid) FROM pg_trigger LIMIT 1`。返回该对象定义的 SQL 文本。

## pg_get_userbyid

按角色 OID 取名称。

- `pg_get_userbyid(role oid) → name`

目录重载（参数 → 返回）

- `pg_get_userbyid(oid) → name`

例如 `pg_get_userbyid(current_user::regrole)`。

## pg_get_viewdef

根据对象 OID 反编译目录定义，返回可读的 SQL viewdef。

- `pg_get_viewdef(view oid [, pretty boolean ]) → text`
- `pg_get_viewdef(view oid, wrap_column integer) → text`
- `pg_get_viewdef(view text [, pretty boolean ]) → text`

目录重载（参数 → 返回）

- `pg_get_viewdef(oid) → text`
- `pg_get_viewdef(oid, boolean) → text`
- `pg_get_viewdef(oid, integer) → text`
- `pg_get_viewdef(text) → text`
- `pg_get_viewdef(text, boolean) → text`

例如 `SELECT pg_get_viewdef('pg_catalog.pg_tables'::regclass,true)`。返回视图的 SELECT 定义。

## pg_get_wal_summarizer_state

读取 WAL 汇总的区间、区块内容或汇总器进度。要求支持的服务配置及权限。

- `pg_get_wal_summarizer_state()(summarized_tli bigint, summarized_lsn pg_lsn, pending_lsn pg_lsn, summarizer_pid int) → record`

目录重载（参数 → 返回）

- `pg_get_wal_summarizer_state(OUT summarized_tli bigint, OUT summarized_lsn pg_lsn, OUT pending_lsn pg_lsn, OUT summarizer_pid integer) → record`

例如 `SELECT pg_get_wal_summarizer_state()`。

## pg_has_role

检查当前或指定角色的成员/使用权，或当前上下文是否对某表启用行级安全。

- `pg_has_role([ user name or oid, ] role text or oid, privilege text) → boolean`

目录重载（参数 → 返回）

- `pg_has_role(name, name, text) → boolean`
- `pg_has_role(name, oid, text) → boolean`
- `pg_has_role(name, text) → boolean`
- `pg_has_role(oid, name, text) → boolean`
- `pg_has_role(oid, oid, text) → boolean`
- `pg_has_role(oid, text) → boolean`

例如 `SELECT pg_has_role(current_user,'MEMBER')`。

## pg_identify_object

在人读名称、结构化标识与目录对象地址（类 OID、对象 OID、子 ID）间转换。

- `pg_identify_object(classid oid, objid oid, objsubid integer)(type text, schema text, name text, identity text) → record`

目录重载（参数 → 返回）

- `pg_identify_object(classid oid, objid oid, objsubid integer, OUT type text, OUT schema text, OUT name text, OUT identity text) → record`

例如 `SELECT * FROM pg_identify_object('pg_class'::regclass,'pg_class'::regclass,0)`。最后一个 0 指整张表，非列。

## pg_identify_object_as_address

在人读名称、结构化标识与目录对象地址（类 OID、对象 OID、子 ID）间转换。

- `pg_identify_object_as_address(classid oid, objid oid, objsubid integer)(type text, object_names text[], object_args text[]) → record`

目录重载（参数 → 返回）

- `pg_identify_object_as_address(classid oid, objid oid, objsubid integer, OUT type text, OUT object_names text[], OUT object_args text[]) → record`

例如 `SELECT * FROM pg_identify_object_as_address('pg_class'::regclass,'pg_class'::regclass,0)`。最后一个 0 指整张表，非列。

## pg_index_column_has_property

检查对应索引访问方法、索引或索引列是否具备指定属性，不适用的属性可返回 NULL。

- `pg_index_column_has_property(index regclass, column integer, property text) → boolean`

目录重载（参数 → 返回）

- `pg_index_column_has_property(regclass, integer, text) → boolean`

例如 `SELECT pg_index_column_has_property('pg_class_oid_index'::regclass,1,'orderable')`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-info.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

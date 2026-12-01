# 兼容入口与专门函数 · cash_words 至 pg_sequence_parameters

> 查找核心兼容名称或专门查询入口时读。

按当前输入类型选择重载。表达式由实际 SQL 执行，字段公式还受编辑器支持的函数和字段绑定限制。

## cash_words

将 money 值写成英文金额文字。

目录重载（参数 → 返回）

- `cash_words(money) → text`

例如 `SELECT cash_words(8::money)`。

## getdatabaseencoding

返回当前数据库编码。

目录重载（参数 → 返回）

- `getdatabaseencoding() → name`

例如 `SELECT getdatabaseencoding()`。

## getpgusername

返回当前角色名。

目录重载（参数 → 返回）

- `getpgusername() → name`

例如 `SELECT getpgusername()`。

## is_normalized

判断文本是否符合指定 Unicode 规范化形式。

目录重载（参数 → 返回）

- `is_normalized(text, text DEFAULT 'NFC'::text) → boolean`

例如 `SELECT is_normalized('ABC','NFC')`。UTF8 库中结果为 true。

## ishorizontal

判定几何对象水平。

目录重载（参数 → 返回）

- `ishorizontal(line) → boolean`
- `ishorizontal(lseg) → boolean`
- `ishorizontal(point, point) → boolean`

例如 `SELECT ishorizontal(line(point(0,0),point(4,3)))`。

## isparallel

判断几何对象是否平行。

目录重载（参数 → 返回）

- `isparallel(line, line) → boolean`
- `isparallel(lseg, lseg) → boolean`

例如 `SELECT isparallel(line(point(0,0),point(4,3)),line(point(0,0),point(4,3)))`。

## isperp

判断几何对象是否垂直。

目录重载（参数 → 返回）

- `isperp(line, line) → boolean`
- `isperp(lseg, lseg) → boolean`

例如 `SELECT isperp(line(point(0,0),point(4,3)),line(point(0,0),point(4,3)))`。

## isvertical

判定几何对象竖直。

目录重载（参数 → 返回）

- `isvertical(line) → boolean`
- `isvertical(lseg) → boolean`
- `isvertical(point, point) → boolean`

例如 `SELECT isvertical(line(point(0,0),point(4,3)))`。

## lo_get

读取有权限的大对象的全部或指定字节范围。

目录重载（参数 → 返回）

- `lo_get(oid) → bytea`
- `lo_get(oid, bigint, integer) → bytea`

例如 `SELECT lo_get(oid,0,4) FROM pg_largeobject_metadata LIMIT 1`。选取当前用户获准读取的大对象时返回前四个字节。

## oidvectortypes

把类型 OID 向量还原为逗号分隔的类型名。

目录重载（参数 → 返回）

- `oidvectortypes(oidvector) → text`

例如 `SELECT oidvectortypes('23 25'::oidvector)`。

## overlaps

检查两个时间区间是否重叠。

目录重载（参数 → 返回）

- `overlaps(timetz, timetz, timetz, timetz) → boolean`
- `overlaps(time, interval, time, interval) → boolean`
- `overlaps(time, interval, time, time) → boolean`
- `overlaps(time, time, time, interval) → boolean`
- `overlaps(time, time, time, time) → boolean`
- `overlaps(timestamptz, interval, timestamptz, interval) → boolean`
- `overlaps(timestamptz, interval, timestamptz, timestamptz) → boolean`
- `overlaps(timestamptz, timestamptz, timestamptz, interval) → boolean`
- `overlaps(timestamptz, timestamptz, timestamptz, timestamptz) → boolean`
- `overlaps(timestamp, interval, timestamp, interval) → boolean`
- `overlaps(timestamp, interval, timestamp, timestamp) → boolean`
- `overlaps(timestamp, timestamp, timestamp, interval) → boolean`
- `overlaps(timestamp, timestamp, timestamp, timestamp) → boolean`

例如 `SELECT overlaps(time '12:00',interval '2 days',time '12:00',interval '2 days')`。

## pg_collation_for

读出表达式的排序规则，对应 COLLATION FOR。

目录重载（参数 → 返回）

- `pg_collation_for("any") → text`

例如 `SELECT pg_collation_for('a'::text COLLATE "C")`。

## pg_column_is_updatable

判断关系中的列是否可更新。

目录重载（参数 → 返回）

- `pg_column_is_updatable(regclass, smallint, boolean) → boolean`

例如 `SELECT pg_column_is_updatable('pg_catalog.pg_class'::regclass,2::smallint,true)`。

## pg_encoding_max_length

按编码编号取得一个字符可能占用的最大字节数。

目录重载（参数 → 返回）

- `pg_encoding_max_length(integer) → integer`

例如 `SELECT pg_encoding_max_length(2)`。

## pg_get_function_arg_default

取得指定位置参数的默认定义。

目录重载（参数 → 返回）

- `pg_get_function_arg_default(oid, integer) → text`

例如 `SELECT pg_get_function_arg_default('lower(text)'::regprocedure,1)`。

## pg_get_function_sqlbody

还原函数的 SQL 标准格式正文。

目录重载（参数 → 返回）

- `pg_get_function_sqlbody(oid) → text`

例如 `SELECT pg_get_function_sqlbody('lower(text)'::regprocedure)`。

## pg_get_replica_identity_index

取关系用于复制标识的索引。

目录重载（参数 → 返回）

- `pg_get_replica_identity_index(regclass) → regclass`

例如 `SELECT pg_get_replica_identity_index('pg_catalog.pg_class'::regclass)`。

## pg_get_statisticsobjdef_columns

取扩展统计对象的列定义。

目录重载（参数 → 返回）

- `pg_get_statisticsobjdef_columns(oid) → text`

例如 `SELECT pg_get_statisticsobjdef_columns('pg_catalog.pg_class'::regclass::oid)`。

## pg_get_statisticsobjdef_expressions

取扩展统计对象的表达式。

目录重载（参数 → 返回）

- `pg_get_statisticsobjdef_expressions(oid) → text[]`

例如 `SELECT pg_get_statisticsobjdef_expressions(oid) FROM pg_statistic_ext LIMIT 1`。已有表达式扩展统计对象时返回其表达式数组。

## pg_relation_is_publishable

判断关系是否可加入逻辑复制发布。

目录重载（参数 → 返回）

- `pg_relation_is_publishable(regclass) → boolean`

例如 `SELECT pg_relation_is_publishable('pg_catalog.pg_class'::regclass)`。

## pg_relation_is_updatable

求关系支持的更新操作位掩码。

目录重载（参数 → 返回）

- `pg_relation_is_updatable(regclass, boolean) → integer`

例如 `SELECT pg_relation_is_updatable('pg_catalog.pg_class'::regclass,true)`。

## pg_sequence_last_value

取序列最近写盘的值，需要相应权限。缓存可能领先于业务使用。

目录重载（参数 → 返回）

- `pg_sequence_last_value(regclass) → bigint`

例如 `SELECT pg_sequence_last_value('order_id_seq'::regclass)`。

## pg_sequence_parameters

读取序列步长、上下界、循环、缓存和数据类型。

目录重载（参数 → 返回）

- `pg_sequence_parameters(sequence_oid oid, OUT start_value bigint, OUT minimum_value bigint, OUT maximum_value bigint, OUT increment bigint, OUT cycle_option boolean, OUT cache_size bigint, OUT data_type oid) → record`

例如 `SELECT pg_sequence_parameters('order_id_seq'::regclass)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

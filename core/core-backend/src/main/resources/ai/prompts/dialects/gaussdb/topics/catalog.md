# GaussDB 表达式结果类型与字符序

> 核对计算结果的数据类型或文本比较的字符序时读。

`SELECT pg_typeof(7::bigint)` 预期得到 bigint；`SELECT COLLATION FOR ('east'::text)` 返回该表达式的字符序。

### collation

- `collation for (any)` → text。

### pg_typeof

- `pg_typeof(any)` → regtype。读取解析后的表达式类型。 例如 `pg_typeof(42::bigint)`。

[华为云 GaussDB 集中式 V2.0-8.x · 系统表信息函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2054.html)

# 类型转换与范围构造 · bit 至 macaddr8

> 给未知字面量选定 SQL 类型及区间边界时读。

优先使用 CAST(expr AS type) 或 expr::type 说明转换意图。多参的类型实现也供 PostgreSQL 执行精度/长度约束。范围构造接受可选边界符，多范围可接受同族范围。

## bit

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `bit(bigint, integer) → bit`
- `bit(bit, integer, boolean) → bit`
- `bit(integer, integer) → bit`

例如 `SELECT pg_catalog.bit(2::bigint,2)`。

## bool

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `bool(integer) → boolean`
- `bool(jsonb) → boolean`

例如 `SELECT 'true'::boolean`。

## bpchar

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `bpchar("char") → character`
- `bpchar(character, integer, boolean) → character`
- `bpchar(name) → character`

例如 `SELECT pg_catalog.bpchar('pg_catalog'::name)`。

## char

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `char(integer) → "char"`
- `char(text) → "char"`

例如 `SELECT pg_catalog.char('Q2'::text)`。

## cidr

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `cidr(inet) → cidr`

例如 `SELECT pg_catalog.cidr(inet '192.0.2.4/24')`。

## date

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `date(timestamptz) → date`
- `date(timestamp) → date`

例如 `SELECT pg_catalog.date(timestamptz '2025-03-17 12:00+00')`。

## datemultirange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `datemultirange() → datemultirange`
- `datemultirange(VARIADIC daterange[]) → datemultirange`
- `datemultirange(daterange) → datemultirange`

例如 `SELECT pg_catalog.datemultirange()`。

## daterange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `daterange(date, date) → daterange`
- `daterange(date, date, text) → daterange`

例如 `SELECT pg_catalog.daterange(date '2025-03-17',date '2025-03-17')`。

## float4

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `float4(bigint) → real`
- `float4(float8) → real`
- `float4(integer) → real`
- `float4(jsonb) → real`
- `float4(numeric) → real`
- `float4(smallint) → real`

例如 `SELECT 8::real`。

## float8

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `float8(bigint) → float8`
- `float8(integer) → float8`
- `float8(jsonb) → float8`
- `float8(numeric) → float8`
- `float8(real) → float8`
- `float8(smallint) → float8`

例如 `SELECT pg_catalog.float8(2.5::real)`。

## int2

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `int2(bigint) → smallint`
- `int2(float8) → smallint`
- `int2(integer) → smallint`
- `int2(jsonb) → smallint`
- `int2(numeric) → smallint`
- `int2(real) → smallint`

例如 `SELECT pg_catalog.int2(2.5::real)`。

## int4

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `int4("char") → integer`
- `int4(bigint) → integer`
- `int4(bit) → integer`
- `int4(boolean) → integer`
- `int4(float8) → integer`
- `int4(jsonb) → integer`
- `int4(numeric) → integer`
- `int4(real) → integer`
- `int4(smallint) → integer`

例如 `SELECT pg_catalog.int4(B'1010')`。

## int4multirange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `int4multirange() → int4multirange`
- `int4multirange(VARIADIC int4range[]) → int4multirange`
- `int4multirange(int4range) → int4multirange`

例如 `SELECT pg_catalog.int4multirange()`。

## int4range

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `int4range(integer, integer) → int4range`
- `int4range(integer, integer, text) → int4range`

例如 `SELECT pg_catalog.int4range(2,2)`。

## int8

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `int8(bit) → bigint`
- `int8(float8) → bigint`
- `int8(integer) → bigint`
- `int8(jsonb) → bigint`
- `int8(numeric) → bigint`
- `int8(oid) → bigint`
- `int8(real) → bigint`
- `int8(smallint) → bigint`

例如 `SELECT pg_catalog.int8(B'1010')`。

## int8multirange

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `int8multirange() → int8multirange`
- `int8multirange(VARIADIC int8range[]) → int8multirange`
- `int8multirange(int8range) → int8multirange`

例如 `SELECT pg_catalog.int8multirange()`。

## int8range

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `int8range(bigint, bigint) → int8range`
- `int8range(bigint, bigint, text) → int8range`

例如 `SELECT pg_catalog.int8range(2::bigint,2::bigint)`。

## interval

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `interval(interval, integer) → interval`
- `interval(time) → interval`

例如 `SELECT interval '2 days'`。

## macaddr

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `macaddr(macaddr8) → macaddr`

例如 `SELECT pg_catalog.macaddr(macaddr8 '08:00:2b:ff:fe:11:22:33')`。

## macaddr8

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `macaddr8(macaddr) → macaddr8`

例如 `SELECT pg_catalog.macaddr8(macaddr '08:00:2b:11:22:33')`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/datatype.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

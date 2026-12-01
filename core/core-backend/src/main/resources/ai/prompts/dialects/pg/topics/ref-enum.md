# 枚举顺序

> 查询枚举边界及合法取值时读。

以本库已有枚举类型替换 order_state。例如 `enum_range(NULL::order_state)` 按声明顺序列出全部值。enum_first、enum_last 同样只需类型化参数。

## enum_first

依据枚举声明顺序取首、尾、全部或两个边界间的枚举值。类型化 NULL 可指定枚举类型。双参范围可开放一端。

- `enum_first(anyenum) → anyenum`

目录重载（参数 → 返回）

- `enum_first(anyenum) → anyenum`

例如 `SELECT enum_first(NULL::order_state)`。

## enum_last

依据枚举声明顺序取首、尾、全部或两个边界间的枚举值。类型化 NULL 可指定枚举类型。双参范围可开放一端。

- `enum_last(anyenum) → anyenum`

目录重载（参数 → 返回）

- `enum_last(anyenum) → anyenum`

例如 `SELECT enum_last(NULL::order_state)`。

## enum_range

依据枚举声明顺序取首、尾、全部或两个边界间的枚举值。类型化 NULL 可指定枚举类型。双参范围可开放一端。

- `enum_range(anyenum) → anyarray`
- `enum_range(anyenum, anyenum) → anyarray`

目录重载（参数 → 返回）

- `enum_range(anyenum) → anyarray`
- `enum_range(anyenum, anyenum) → anyarray`

例如 `SELECT enum_range(NULL::order_state)`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-enum.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

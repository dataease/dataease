# 字节串处理与摘要的运算符重载

> 按符号和左右操作数类型选择字节串处理与摘要操作符时读。

bytea 表示字节，用 encode/decode 在展示文本与字节间转换。例如 `encode(substring(decode('001122','hex') from 2 for 1),'hex')` 为 11。

## !~~

- `bytea !~~ bytea → boolean`　不匹配 LIKE 模式。

例如 `SELECT decode('21a1','hex') !~~ decode('21a1','hex')` 得到 `f`。

## <

- `bytea < bytea → boolean`　小于。

例如 `SELECT decode('21a1','hex') < decode('21a1','hex')` 得到 `f`。

## <=

- `bytea <= bytea → boolean`　小于等于。

例如 `SELECT decode('21a1','hex') <= decode('21a1','hex')` 得到 `t`。

## <>

- `bytea <> bytea → boolean`　不相等。

例如 `SELECT decode('21a1','hex') <> decode('21a1','hex')` 得到 `f`。

## =

- `bytea = bytea → boolean`　相等。

例如 `SELECT decode('21a1','hex') = decode('21a1','hex')` 得到 `t`。

## >

- `bytea > bytea → boolean`　大于。

例如 `SELECT decode('21a1','hex') > decode('21a1','hex')` 得到 `f`。

## >=

- `bytea >= bytea → boolean`　大于等于。

例如 `SELECT decode('21a1','hex') >= decode('21a1','hex')` 得到 `t`。

## ||

- `bytea || bytea → bytea`　顺序拼接。

例如 `SELECT decode('21a1','hex') || decode('21a1','hex')` 得到 `\x21a121a1`。

## ~~

- `bytea ~~ bytea → boolean`　按 LIKE 模式匹配。

例如 `SELECT decode('21a1','hex') ~~ decode('21a1','hex')` 得到 `t`。

PostgreSQL 17.12，2026-12-01 核对。[运算符目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_operator.dat) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html)

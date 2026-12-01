# 字节串处理与摘要 · sha384 至 运算符与谓词

> 统计、截取、编码或摘要原始字节时读。

bytea 表示字节，用 encode/decode 在展示文本与字节间转换。例如 `encode(substring(decode('001122','hex') from 2 for 1),'hex')` 为 11。

## sha384

对输入字节计算相应 SHA-2 摘要，返回 bytea。用 encode(...,'hex') 展示。

- `sha384(bytea) → bytea`

目录重载（参数 → 返回）

- `sha384(bytea) → bytea`

例如 `sha384(convert_to('Q2','UTF8'))`。

## sha512

对输入字节计算相应 SHA-2 摘要，返回 bytea。用 encode(...,'hex') 展示。

- `sha512(bytea) → bytea`

目录重载（参数 → 返回）

- `sha512(bytea) → bytea`

例如 `sha512(convert_to('Q2','UTF8'))`。

## substr

对原始字节执行替换、定位、端点修剪或切片。位置按字节从 1 计。

- `substr(bytes bytea, start integer [, count integer ]) → bytea`

目录重载（参数 → 返回）

- `substr(bytea, integer) → bytea`
- `substr(bytea, integer, integer) → bytea`

例如 `substring(decode('001122','hex') from 2 for 1)`。

## substring

对原始字节执行替换、定位、端点修剪或切片。位置按字节从 1 计。

- `substring(bytes bytea [ FROM start integer ] [ FOR count integer ]) → bytea`

目录重载（参数 → 返回）

- `substring(bytea, integer) → bytea`
- `substring(bytea, integer, integer) → bytea`

例如 `substring(decode('001122','hex') from 2 for 1)`。

## trim

对原始字节执行替换、定位、端点修剪或切片。位置按字节从 1 计。

- `trim([ LEADING | TRAILING | BOTH ] bytesremoved bytea FROM bytes bytea) → bytea`
- `trim([ LEADING | TRAILING | BOTH ] [ FROM ] bytes bytea, bytesremoved bytea) → bytea`

例如 `substring(decode('001122','hex') from 2 for 1)`。

## 运算符与谓词

- `bytea || bytea → bytea`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-binarystring.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

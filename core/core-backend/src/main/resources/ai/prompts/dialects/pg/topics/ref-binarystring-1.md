# 字节串处理与摘要 · bit_count 至 sha256

> 统计、截取、编码或摘要原始字节时读。

bytea 表示字节，用 encode/decode 在展示文本与字节间转换。例如 `encode(substring(decode('001122','hex') from 2 for 1),'hex')` 为 11。

## bit_count

统计设为 1 的位数。

- `bit_count(bytes bytea) → bigint`

目录重载（参数 → 返回）

- `bit_count(bytea) → bigint`

例如 `bit_count(decode('a1','hex'))`。该样例得到 `3`。

## bit_length

bit_length 统计位数。octet_length 与单参 length 统计字节数。指定字符集的 length 返回编码字符数。

- `bit_length(bytea) → integer`

目录重载（参数 → 返回）

- `bit_length(bytea) → integer`

例如 `bit_length(decode('e69c88','hex'))`。该样例得到 `24`。

## btrim

从两端、左端或右端删除给定字节集合。

- `btrim(bytes bytea, bytesremoved bytea) → bytea`

目录重载（参数 → 返回）

- `btrim(bytea, bytea) → bytea`

例如 `btrim(decode('001e00','hex'),decode('00','hex'))`。

## convert

在指定编码之间转换二进制文本。

- `convert(bytes bytea, src_encoding name, dest_encoding name) → bytea`

目录重载（参数 → 返回）

- `convert(bytea, name, name) → bytea`

例如 `convert(decode('41','hex'),'UTF8','LATIN1')`。

## convert_from

将指定源编码字节解成数据库文本。

- `convert_from(bytes bytea, src_encoding name) → text`

目录重载（参数 → 返回）

- `convert_from(bytea, name) → text`

例如 `convert_from(decode('e69c88','hex'),'UTF8')`。该样例得到 `月`。

## convert_to

将数据库文本编码为 bytea。

- `convert_to(string text, dest_encoding name) → bytea`

目录重载（参数 → 返回）

- `convert_to(text, name) → bytea`

例如 `convert_to('月','UTF8')`。

## decode

decode 按 hex、base64 或 escape 格式还原字节。encode 输出相应文本。

- `decode(string text, format text) → bytea`

目录重载（参数 → 返回）

- `decode(text, text) → bytea`

例如 `encode(decode('ff10','hex'),'base64')`。该样例得到 `/xA=`。

## encode

decode 按 hex、base64 或 escape 格式还原字节。encode 输出相应文本。

- `encode(bytes bytea, format text) → text`

目录重载（参数 → 返回）

- `encode(bytea, text) → text`

例如 `encode(decode('ff10','hex'),'base64')`。该样例得到 `/xA=`。

## get_bit

从 0 开始读取指定位或字节。bytea 位偏移在各字节内先计最低位。

- `get_bit(bytes bytea, n bigint) → integer`

目录重载（参数 → 返回）

- `get_bit(bytea, bigint) → integer`

例如 `get_bit(decode('a1','hex'),0)`。该样例得到 `1`。

## get_byte

从 0 开始读取指定位或字节。bytea 位偏移在各字节内先计最低位。

- `get_byte(bytes bytea, n integer) → integer`

目录重载（参数 → 返回）

- `get_byte(bytea, integer) → integer`

例如 `get_byte(decode('a1','hex'),0)`。该样例得到 `161`。

## length

bit_length 统计位数。octet_length 与单参 length 统计字节数。指定字符集的 length 返回编码字符数。

- `length(bytea) → integer`
- `length(bytes bytea, encoding name) → integer`

目录重载（参数 → 返回）

- `length(bytea) → integer`
- `length(bytea, name) → integer`

例如 `length(decode('e69c88','hex'))`。该样例得到 `3`。

## ltrim

从两端、左端或右端删除给定字节集合。

- `ltrim(bytes bytea, bytesremoved bytea) → bytea`

目录重载（参数 → 返回）

- `ltrim(bytea, bytea) → bytea`

例如 `ltrim(decode('001e00','hex'),decode('00','hex'))`。

## md5

计算字节串的 MD5，返回十六进制 text。

- `md5(bytea) → text`

目录重载（参数 → 返回）

- `md5(bytea) → text`

例如 `md5(decode('0003','hex'))`。该样例得到 `d5bf2872904c33358d642efe33e06b35`。

## octet_length

bit_length 统计位数。octet_length 与单参 length 统计字节数。指定字符集的 length 返回编码字符数。

- `octet_length(bytea) → integer`

目录重载（参数 → 返回）

- `octet_length(bytea) → integer`

例如 `octet_length(decode('e69c88','hex'))`。该样例得到 `3`。

## overlay

对原始字节执行替换、定位、端点修剪或切片。位置按字节从 1 计。

- `overlay(bytes bytea PLACING newsubstring bytea FROM start integer [ FOR count integer ]) → bytea`

目录重载（参数 → 返回）

- `overlay(bytea, bytea, integer) → bytea`
- `overlay(bytea, bytea, integer, integer) → bytea`

例如 `substring(decode('001122','hex') from 2 for 1)`。

## position

对原始字节执行替换、定位、端点修剪或切片。位置按字节从 1 计。

- `position(substring bytea IN bytes bytea) → integer`

目录重载（参数 → 返回）

- `position(bytea, bytea) → integer`

例如 `substring(decode('001122','hex') from 2 for 1)`。

## rtrim

从两端、左端或右端删除给定字节集合。

- `rtrim(bytes bytea, bytesremoved bytea) → bytea`

目录重载（参数 → 返回）

- `rtrim(bytea, bytea) → bytea`

例如 `rtrim(decode('001e00','hex'),decode('00','hex'))`。

## set_bit

在副本中设置给定位或字节，返回新的 bytea。

- `set_bit(bytes bytea, n bigint, newvalue integer) → bytea`

目录重载（参数 → 返回）

- `set_bit(bytea, bigint, integer) → bytea`

例如 `set_bit(decode('a1','hex'),0,1)`。

## set_byte

在副本中设置给定位或字节，返回新的 bytea。

- `set_byte(bytes bytea, n integer, newvalue integer) → bytea`

目录重载（参数 → 返回）

- `set_byte(bytea, integer, integer) → bytea`

例如 `set_byte(decode('a1','hex'),0,1)`。

## sha224

对输入字节计算相应 SHA-2 摘要，返回 bytea。用 encode(...,'hex') 展示。

- `sha224(bytea) → bytea`

目录重载（参数 → 返回）

- `sha224(bytea) → bytea`

例如 `sha224(convert_to('Q2','UTF8'))`。

## sha256

对输入字节计算相应 SHA-2 摘要，返回 bytea。用 encode(...,'hex') 展示。

- `sha256(bytea) → bytea`

目录重载（参数 → 返回）

- `sha256(bytea) → bytea`

例如 `sha256(convert_to('Q2','UTF8'))`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-binarystring.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

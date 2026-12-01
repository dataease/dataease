# GaussDB 二进制串操作符

> 拼接、定位或覆盖字节串时读。

例如 `octet_length(decode('03ac','hex'))` 的结果是 2 个字节。

### octet_length

- `octet_length(string)` → int。字节数取决于编码及输入类型。UTF-8 下 `octet_length('云'::text)` 为 3。

### overlay

- `overlay(string placing string from int [for int])` → bytea。

### position

- `position(substring in string)` → int。

### substr

- `substr(string, from int [, for int])` → bytea。

### substring

- `substring(string [from int] [for int])` → bytea。

### trim

- `trim([both] bytes from string)` → bytea。

[华为云 GaussDB 集中式 V2.0-8.x · 字符串操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2010.html)

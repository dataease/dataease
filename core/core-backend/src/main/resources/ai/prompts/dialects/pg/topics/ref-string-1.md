# 文本与正则函数 · ascii 至 pg_client_encoding

> 查找、拼接、规范化、替换或拆分文本时读。

字符位置从 1 起计。长度、编码字节与显示宽度各自不同。默认排序规则 en_US.utf8，实际库的编码、排序规则决定大小写与比较。

## ascii

返回首字符的编码值，非 ASCII 字符受数据库编码影响。

- `ascii(text) → integer`

目录重载（参数 → 返回）

- `ascii(text) → integer`

例如 `ascii('G')`。

## bit_length

bit_length / octet_length，分别统计位数和字节数，多字节字符占多个字节。

- `bit_length(text) → integer`

目录重载（参数 → 返回）

- `bit_length(text) → integer`

例如 `bit_length('月'::text)`。该样例得到 `24`。

## btrim

从两端剔除字符集合中的字符，默认空格。trim 还支持 LEADING、TRAILING、BOTH。

- `btrim(string text [, characters text ]) → text`

目录重载（参数 → 返回）

- `btrim(text) → text`
- `btrim(text, text) → text`

例如 `btrim('  A  ')`。该样例得到 `A`。

## char_length

计算文本字符数。char_length 和 character_length 同义。

- `char_length(text) → integer`

目录重载（参数 → 返回）

- `char_length(character) → integer`
- `char_length(text) → integer`

例如 `char_length('月A'::text)`。该样例得到 `2`。

## character_length

计算文本字符数。char_length 和 character_length 同义。

- `character_length(text) → integer`

目录重载（参数 → 返回）

- `character_length(character) → integer`
- `character_length(text) → integer`

例如 `character_length('月A'::text)`。该样例得到 `2`。

## chr

按编码值构造字符。零字符不能放入 text。

- `chr(integer) → text`

目录重载（参数 → 返回）

- `chr(integer) → text`

例如 `chr(71)`。该样例得到 `G`。

## concat

拼接非空实参的文本形式。

- `concat(val1 "any" [, val2 "any" [, ...] ]) → text`

目录重载（参数 → 返回）

- `concat(VARIADIC "any") → text`

例如 `concat('Q',2,NULL)`。该样例得到 `Q2`。

## concat_ws

以第一个参数为分隔符拼接其余非空值。

- `concat_ws(sep text, val1 "any" [, val2 "any" [, ...] ]) → text`

目录重载（参数 → 返回）

- `concat_ws(text, VARIADIC "any") → text`

例如 `concat_ws('-',2025,3,NULL)`。该样例得到 `2025-3`。

## format

按模板输出。%s 是普通文本，%I 引用标识符，%L 引用字面量，%% 表示百分号。

- `format(formatstr text [, formatarg "any" [, ...] ]) → text`
- `format(formatstr text [, formatarg "any" [, ...] ])`
- `%[position][flags][width]type`

目录重载（参数 → 返回）

- `format(text) → text`
- `format(text, VARIADIC "any") → text`

例如 `format('%s-%s','FY',25)`。该样例得到 `FY-25`。

## initcap

initcap / lower / upper，分别将单词首字母大写、转小写或转大写。大小写转换受排序规则影响。

- `initcap(text) → text`

目录重载（参数 → 返回）

- `initcap(text) → text`

例如 `initcap('north ZONE')`。该样例得到 `North Zone`。

## left

按字符数取前缀或后缀。负数从相反侧扣除指定字符数。

- `left(string text, n integer) → text`

目录重载（参数 → 返回）

- `left(text, integer) → text`

例如 `left('2025Q2',2)`。该样例得到 `20`。

## length

计算文本字符数。char_length 和 character_length 同义。

- `length(text) → integer`

目录重载（参数 → 返回）

- `length(character) → integer`
- `length(text) → integer`

例如 `length('月A'::text)`。该样例得到 `2`。

## lower

initcap / lower / upper，分别将单词首字母大写、转小写或转大写。大小写转换受排序规则影响。

- `lower(text) → text`

目录重载（参数 → 返回）

- `lower(text) → text`

例如 `lower('north ZONE')`。该样例得到 `north zone`。

## lpad

从左侧或右侧填充至目标字符数。过长时截断。

- `lpad(string text, length integer [, fill text ]) → text`

目录重载（参数 → 返回）

- `lpad(text, integer) → text`
- `lpad(text, integer, text) → text`

例如 `lpad('Q',3,'0')`。该样例得到 `00Q`。

## ltrim

从相应一侧去掉指定集合中的字符。

- `ltrim(string text [, characters text ]) → text`

目录重载（参数 → 返回）

- `ltrim(text) → text`
- `ltrim(text, text) → text`

例如 `ltrim('..east..','.')`。该样例得到 `east..`。

## md5

计算摘要并返回十六进制文本。

- `md5(text) → text`

目录重载（参数 → 返回）

- `md5(text) → text`

例如 `md5('region:N')`。该样例得到 `fdc90be05dec1daccef60fb882d2e716`。

## normalize

按指定 Unicode 规范化形式转换，要求 UTF8 数据库。默认 NFC。

- `text IS [NOT] [form] NORMALIZED → boolean`
- `normalize(text [, form ]) → text`

目录重载（参数 → 返回）

- `normalize(text, text DEFAULT 'NFC'::text) → text`

例如 `normalize('月', NFC)`。该样例得到 `月`。

## octet_length

bit_length / octet_length，分别统计位数和字节数，多字节字符占多个字节。

- `octet_length(text) → integer`
- `octet_length(character) → integer`

目录重载（参数 → 返回）

- `octet_length(character) → integer`
- `octet_length(text) → integer`

例如 `octet_length('月'::text)`。该样例得到 `3`。

## overlay

从给定字符位置覆盖字符串片段，位置从 1 计。

- `overlay(string text PLACING newsubstring text FROM start integer [ FOR count integer ]) → text`

目录重载（参数 → 返回）

- `overlay(text, text, integer) → text`
- `overlay(text, text, integer, integer) → text`

例如 `overlay('A-42' placing 'B' from 1 for 1)`。该样例得到 `B-42`。

## parse_ident

按 SQL 标识符的点号、引号和大小写规则拆分为 text[]。

- `parse_ident(str text [, strict boolean DEFAULT true ]) → text[]`

目录重载（参数 → 返回）

- `parse_ident(str text, strict boolean DEFAULT true) → text[]`

例如 `parse_ident('sales."Q2"')`。该样例得到 `{sales,Q2}`。

## pg_client_encoding

获取当前客户端所用编码。

- `pg_client_encoding() → name`

目录重载（参数 → 返回）

- `pg_client_encoding() → name`

例如 `pg_client_encoding()`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-string.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

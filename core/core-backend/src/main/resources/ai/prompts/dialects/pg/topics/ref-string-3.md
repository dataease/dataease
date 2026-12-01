# 文本与正则函数 · replace 至 trim

> 查找、拼接、规范化、替换或拆分文本时读。

字符位置从 1 起计。长度、编码字节与显示宽度各自不同。默认排序规则 en_US.utf8，实际库的编码、排序规则决定大小写与比较。

## replace

repeat / replace / reverse，分别重复文本、替换所有字面子串、倒转字符顺序。

- `replace(string text, from text, to text) → text`

目录重载（参数 → 返回）

- `replace(text, text, text) → text`

例如 `replace('FY24','24','25')`。该样例得到 `FY25`。

## reverse

repeat / replace / reverse，分别重复文本、替换所有字面子串、倒转字符顺序。

- `reverse(text) → text`

目录重载（参数 → 返回）

- `reverse(text) → text`

例如 `reverse('Q25')`。该样例得到 `52Q`。

## right

按字符数取前缀或后缀。负数从相反侧扣除指定字符数。

- `right(string text, n integer) → text`

目录重载（参数 → 返回）

- `right(text, integer) → text`

例如 `right('2025Q2',2)`。该样例得到 `Q2`。

## rpad

从左侧或右侧填充至目标字符数。过长时截断。

- `rpad(string text, length integer [, fill text ]) → text`

目录重载（参数 → 返回）

- `rpad(text, integer) → text`
- `rpad(text, integer, text) → text`

例如 `rpad('Q',3,'0')`。该样例得到 `Q00`。

## rtrim

从相应一侧去掉指定集合中的字符。

- `rtrim(string text [, characters text ]) → text`

目录重载（参数 → 返回）

- `rtrim(text) → text`
- `rtrim(text, text) → text`

例如 `rtrim('..east..','.')`。该样例得到 `..east`。

## split_part

按固定分隔符取第 n 段，负序号从右计。

- `split_part(string text, delimiter text, n integer) → text`

目录重载（参数 → 返回）

- `split_part(text, text, integer) → text`

例如 `split_part('EU/NL','/',-1)`。该样例得到 `NL`。

## starts_with

判断是否以指定前缀开头。

- `starts_with(string text, prefix text) → boolean`

目录重载（参数 → 返回）

- `starts_with(text, text) → boolean`

例如 `starts_with('FY25','FY')`。该样例得到 `t`。

## string_to_array

string_to_array / string_to_table，按固定分隔符拆分，分别返回数组或行，可把指定标志值变为 NULL。

- `string_to_array(string text, delimiter text [, null_string text ]) → text[]`

目录重载（参数 → 返回）

- `string_to_array(text, text) → text[]`
- `string_to_array(text, text, text) → text[]`

例如 `string_to_array('A;NA;C',';','NA')`。该样例得到 `{A,NULL,C}`。

## string_to_table

string_to_array / string_to_table，按固定分隔符拆分，分别返回数组或行，可把指定标志值变为 NULL。

- `string_to_table(string text, delimiter text [, null_string text ]) → setof text`

目录重载（参数 → 返回）

- `string_to_table(text, text) → SETOF text`
- `string_to_table(text, text, text) → SETOF text`

例如 `string_to_table('A;NA;C',';','NA')`。该样例得到 `A、NULL、C`。

## strpos

返回子串首次出现的字符位置。未找到返回 0。两种调用的参数顺序不同。

- `strpos(string text, substring text) → integer`

目录重载（参数 → 返回）

- `strpos(text, text) → integer`

例如 `strpos('FY25Q2','Q')`。该样例得到 `5`。

## substr

按 1 基位置及可选长度截取字符。substring 还支持 SQL 模式匹配。

- `substr(string text, start integer [, count integer ]) → text`

目录重载（参数 → 返回）

- `substr(text, integer) → text`
- `substr(text, integer, integer) → text`

例如 `substr('north',2,3)`。该样例得到 `ort`。

## substring

按 1 基位置及可选长度截取字符。substring 还支持 SQL 模式匹配。

- `substring(string text [ FROM start integer ] [ FOR count integer ]) → text`
- `substring(string text FROM pattern text) → text`
- `substring(string text SIMILAR pattern text ESCAPE escape text) → text`
- `substring(string text FROM pattern text FOR escape text) → text`

目录重载（参数 → 返回）

- `substring(text, integer) → text`
- `substring(text, integer, integer) → text`
- `substring(text, text) → text`
- `substring(text, text, text) → text`

例如 `substring('north',2,3)`。该样例得到 `ort`。

## to_ascii

将文档支持的 LATIN1/2/9 或 WIN1250 字符折叠为 ASCII。

- `to_ascii(string text) → text`
- `to_ascii(string text, encoding name) → text`
- `to_ascii(string text, encoding integer) → text`

目录重载（参数 → 返回）

- `to_ascii(text) → text`
- `to_ascii(text, integer) → text`
- `to_ascii(text, name) → text`

例如 `to_ascii('A','LATIN1')`。

## to_bin

将整数表示为二、十六或八进制文本。

- `to_bin(integer) → text`
- `to_bin(bigint) → text`

目录重载（参数 → 返回）

- `to_bin(bigint) → text`
- `to_bin(integer) → text`

例如 `to_bin(30)`。该样例得到 `11110`。

## to_hex

将整数表示为二、十六或八进制文本。

- `to_hex(integer) → text`
- `to_hex(bigint) → text`

目录重载（参数 → 返回）

- `to_hex(bigint) → text`
- `to_hex(integer) → text`

例如 `to_hex(30)`。该样例得到 `1e`。

## to_oct

将整数表示为二、十六或八进制文本。

- `to_oct(integer) → text`
- `to_oct(bigint) → text`

目录重载（参数 → 返回）

- `to_oct(bigint) → text`
- `to_oct(integer) → text`

例如 `to_oct(30)`。该样例得到 `36`。

## translate

按字符表逐字替换。源字符无相应目标字符时删除。

- `translate(string text, from text, to text) → text`

目录重载（参数 → 返回）

- `translate(text, text, text) → text`

例如 `translate('Q-24','Q-','q')`。该样例得到 `q24`。

## trim

从两端剔除字符集合中的字符，默认空格。trim 还支持 LEADING、TRAILING、BOTH。

- `trim([ LEADING | TRAILING | BOTH ] [ characters text ] FROM string text) → text`
- `trim([ LEADING | TRAILING | BOTH ] [ FROM ] string text [, characters text ]) → text`

例如 `trim('  A  ')`。该样例得到 `A`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-string.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

# GaussDB 字符处理（ltrim 至 reverse）

> 查找和截取文本、分隔符拆列、按字符或字节计长、正则匹配时读。

### ltrim

- `ltrim(string [, characters])` → text。从指定一端或两端删除指定字符。

### make_set

- `make_set(bits,str1,str2...)` → text。含 B 兼容限定条件。

### md5

- `md5(string)` → text。对值取摘要，用于内容比对。示例 `md5('Blue')`。

### nchr

- `nchr(cvalue int|bigint)` → NVARCHAR2。关联设置 a_format_dev_version, a_format_version。由字符代码生成字符。

### nls_lower

- `nls_lower(string [, nlsparam])` → text。关联设置 a_format_dev_version, a_format_version。转换为小写，按需要核对语言和排序规则。

### nls_upper

- `nls_upper(string [, nlsparam])` → text。关联设置 a_format_dev_version, a_format_version。转换为大写，按需要核对语言和排序规则。

### nlssort

- `nlssort(string text, sort_method text)` → text。

### notlike

- `notlike(x bytea name text, y bytea text)` → Boolean。

### octet_length

- `octet_length(string)` → int。字节数取决于编码及输入类型。UTF-8 下 `octet_length('云'::text)` 为 3。

### overlay

- `overlay(string placing string FROM int [for int])` → text。

### pg_client_encoding

- `pg_client_encoding()` → name。

### position

- `position(substring in string)` 在文本中定位匹配串，核对起始位置、出现次数以及返回 0 的未命中情况。

### quote

- `quote(str)` → text。含 B 兼容限定条件。

### quote_ident

- `quote_ident(string text)` → text。构造适合表示标识符的文本。

### quote_literal

- `quote_literal(string text)` → text。按 SQL 字面量规则处理文本；先确认希望保留 SQL NULL 还是输出 NULL 标记。
- `quote_literal(value anyelement)` → text。按 SQL 字面量规则处理文本；先确认希望保留 SQL NULL 还是输出 NULL 标记。

### quote_nullable

- `quote_nullable(string text)` → text。按 SQL 字面量规则处理文本；先确认希望保留 SQL NULL 还是输出 NULL 标记。
- `quote_nullable(value anyelement)` → text。按 SQL 字面量规则处理文本；先确认希望保留 SQL NULL 还是输出 NULL 标记。

### rawcat

- `rawcat(raw,raw)` → raw。

### regexp_count

- `regexp_count(string text, pattern text [, position int [, flags text]])` → int。关联设置 a_format_dev_version, a_format_version。统计正则匹配的次数。

### regexp_instr

- `regexp_instr(string text, pattern text [, position int [, occurrence int [, return_opt int [, flags text]]]])` → int。返回指定匹配在原串中的位置。

### REGEXP_LIKE

- `REGEXP_LIKE(source_string, pattern [, match_parameter])` → Boolean。

### regexp_match

- `regexp_match(string text, pattern text [, flags text])` → setof text[]。提取正则命中项，按选用的函数区分单个结果与结果集。

### regexp_matches

- `regexp_matches(string text, pattern text [, flags text])` → setof text[]。提取正则命中项，按选用的函数区分单个结果与结果集。

### regexp_replace

- `regexp_replace(string, pattern, replacement [,flags ])` → text。对匹配正则的部分做替换，检查替换次数和匹配标志。
- `regexp_replace(string text, pattern text [, replacement text [, position int [, occurrence int [, flags text]]]])` → text。关联设置 a_format_dev_version, a_format_version。对匹配正则的部分做替换，检查替换次数和匹配标志。

### regexp_split_to_array

- `regexp_split_to_array(string text, pattern text [, flags text ])` → text[]。按正则切分，结果保留在一个数组内。

### regexp_split_to_table

- `regexp_split_to_table(string text, pattern text [, flags text])` → setof text。每段输出一行，原始记录可能展开为多行。

### regexp_substr

- `regexp_substr(string text, pattern text [, position int [, occurrence int [, flags text]]])` → text。关联设置 behavior_compat_options。提取正则命中项，按选用的函数区分单个结果与结果集。
- `regexp_substr(source_char, pattern)` → text。关联设置 behavior_compat_options。提取正则命中项，按选用的函数区分单个结果与结果集。

### repeat

- `repeat(string text, number int )` → text。按次数重复整个字符串。示例 `repeat('Blue', 2)`。

### replace

- `replace(string text, from text, to text)` → text。查找子串并替换，按重载区分替换和删除。
- `replace(string, substring)` → text。查找子串并替换，按重载区分替换和删除。
- `replace(string varchar, search_string varchar, replacement_string varchar)` → text。查找子串并替换，按重载区分替换和删除。

### reverse

- `reverse(str)` → text。反转字符的排列顺序。示例 `reverse('Blue')`。

[华为云 GaussDB 集中式 V2.0-8.x · 字符处理函数和操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1838.html)

# string functions · append_trailing_char_if_absent 至 starts_with

> 在 StarRocks 3.5 比较 UTF-8 文本的字符长度与字节数，或查字符串拼接、拆分及前缀时读。

### append_trailing_char_if_absent

`VARCHAR append_trailing_char_if_absent(VARCHAR str, VARCHAR trailing_char)`

如果 str 字符串非空并且末尾不包含 trailing_char 字符，则将 trailing_char 字符附加到末尾。

### ascii

`INT ascii(VARCHAR str)`

返回字符串第一个字符对应的 ASCII 码。

### char

`char(n)`

根据输入的 ASCII 值返回对应的字符。

### char_length

`INT char_length(VARCHAR str)`

返回字符串的长度。 对于多字节字符，返回 字符 数，目前仅支持 UTF-8 编码，该函数还有一个别名 `character_length`。

### character_length

`CHARACTER_LENGTH(str)`

CHAR_LENGTH 的别名，返回字符个数。字节数使用 LENGTH。

示例 `SELECT CHARACTER_LENGTH('你好')`

### concat

`VARCHAR concat(VARCHAR,...)`

将多个字符串连接起来。如果参数中任意一个值是 NULL，那么返回的结果为 NULL。

### concat_ws

`VARCHAR concat_ws(VARCHAR sep, VARCHAR str,...)`

使用分隔符将两个或以上的字符串拼接成一个新的字符串。新字符串使用分隔符进行连接。

### crc32

`BIGINT crc32(VARCHAR str)`

返回字符串的 32 位循环冗余校验值（Cyclic Redundancy Check）。如果输入参数为 NULL，则返回 NULL。

### ends_with

`BOOLEAN ENDS_WITH (VARCHAR str, VARCHAR suffix)`

如果字符串以指定后缀结尾，返回 true，否则返回 false。任意参数为 NULL 则返回 NULL。

### field

`INT field(VARCHAR val, VARCHAR val1, val2, ...)`

返回某个值在一组值中的索引（位置）。

### find_in_set

`INT find_in_set(VARCHAR str, VARCHAR strlist)`

返回 strlist 中第一次出现 str 的位置 (从 1 开始计数)。如果没有找到返回 0，任意参数为 NULL 就返回 NULL。

### format_bytes

`VARCHAR format_bytes(BIGINT bytes)`

将字节数转换为带有适当单位（B、KB、MB、GB、TB、PB、EB）的易读字符串。

### group_concat

`VARCHAR GROUP_CONCAT([DISTINCT] expr [,expr ...] [ORDER BY {unsigned_integer | col_name | expr} [ASC | DESC] [,col_name ...]] [SEPARATOR sep])`

将分组中的多个非 NULL 值连接成一个字符串，参数 `sep` 为字符串之间的连接符，该参数可选，默认为 `,`。该函数在连接时会忽略 NULL 值。

### hex

`HEX(x)`

若参数 `x` 是数字，则返回十六进制值的字符串表示形式；若参数 `x` 是字符串，则将每个字符转化为两个十六进制的字符，将转化后的所有字符拼接为字符串输出。

示例 `select hex(3)`

### hex_decode_binary

`hex_decode_binary(str)`

将一个十六进制编码的字符串解码为 VARBINARY 类型的值。

示例 `select hex(hex_decode_binary(hex("Hello StarRocks")))`

### hex_decode_string

`hex_decode_string(str)`

将输入字符串中每一对十六进制数字解析为一个数字，并将解析得到的数字转换为表示该数字的字节，然后返回一个二进制字符串。该函数是 hex() 函数的反向函数。

示例 `select hex_decode_string(hex("Hello StarRocks"))`

### inet_aton

`BIGINT inet_aton(VARCHAR ipv4)`

获取包含 IPv4 地址的字符串，格式为 A.B.C.D。返回一个 BIGINT 数字，表示相应的大端 IPv4 地址。

示例 `select inet_aton('192.168.1.1')`

### instr

`INT instr(VARCHAR str, VARCHAR substr)`

返回 substr 在 str 中第一次出现的位置（从 1 开始计数，按「字符」计算）。如果 substr 不在 str 中出现，则返回 0。

### lcase

`VARCHAR lcase(VARCHAR str)`

该函数与 `lower` 一致，将字符串转换为小写形式。

示例 `SELECT lcase("AbC123")`

### left

`VARCHAR left(VARCHAR str,INT len)`

从字符串左边部分返回指定长度的字符，长度的单位为「utf8 字符」。函数别名为 strleft.

### length

`INT length(VARCHAR str)`

返回字符串的 字节 长度。

### locate

`INT locate(VARCHAR substr, VARCHAR str[, INT pos])`

返回 `substr` 在 `str` 中出现的位置（从 1 开始计数，按「字符」计算）。如果指定了第 3 个参数 `pos`，则从 `pos` 下标开始的字符串处开始查找 `substr` 第一次出现的位置，如果没有找到则返回 0。

### lower

`INT lower(VARCHAR str)`

将参数中所有的字符串转换成小写。

### lpad

`VARCHAR lpad(VARCHAR str, INT len[, VARCHAR pad])`

根据指定的长度在字符串前面（左侧）追加字符。

### ltrim

`VARCHAR ltrim(VARCHAR str[, VARCHAR characters])`

从字符串的左侧（开始部分）移除连续出现的空格或指定字符。从 2.5.0 版本开始，支持从字符串中移除指定的字符。

### money_format

`VARCHAR money_format(Number)`

将数字按照货币格式输出，整数部分每隔 3 位用逗号分隔，小数部分保留 2 位。

### ngram_search

`DOUBLE ngram_search(VARCHAR haystack, VARCHAR needle, INT gram_num)`

计算两个字符串的 ngram 相似度。

示例 `select ngram_search('English', 'England',4)`

### null_or_empty

`BOOLEAN NULL_OR_EMPTY (VARCHAR str)`

`BOOLEAN NULL_OR_EMPTY (any_array)`

如果字符串为空字符串或者 NULL 则返回 true，否则返回 false。

### parse_url

`parse_url(expr1,expr2)`

从目标 URL 中提取一部分信息。

### regexp_split

`regexp_split(str, pattern[, max_split])`

根据正则表达式 `pattern` 对 `str` 字符串进行拆分，保留最多 `max_split` 个元素，拆分后的所有字符串将以 `ARRAY<VARCHAR>` 的格式返回。

示例 `select regexp_split('StarRocks', '')`

### repeat

`VARCHAR repeat(VARCHAR str, INT count)`

将字符串 重复 count 次输出，count 小于 1 时返回空字符串。str 或 count 为 NULL 时，返回 NULL。

### replace

`VARCHAR replace(VARCHAR str, VARCHAR pattern, VARCHAR repl)`

将一个字符串 (`str`) 中符合指定模式的字符 (`pattern`) 全部替换成其他字符 (`repl`)。注意替换时会区分大小写。

### reverse

`reverse(param)`

将字符串或数组反转，返回的字符串或数组的顺序和源字符串或数组的顺序相反。

示例 `SELECT REVERSE([4,1,5,8])`

### right

`VARCHAR right(VARCHAR str,INT len)`

从字符串右边部分返回指定长度的字符，长度的单位为「utf8 字符」。函数别名为 strright。

### rpad

`VARCHAR rpad(VARCHAR str, INT len[, VARCHAR pad])`

根据指定的长度在字符串后面（右侧）追加字符。

### rtrim

`VARCHAR rtrim(VARCHAR str[, VARCHAR characters])`

从字符串的右侧（结尾部分）移除连续出现的空格或指定字符。从 2.5.0 版本开始，支持从字符串中移除指定的字符。

### space

`space(x)`

返回由指定数量的空格组成的字符串。

示例 `select space(6)`

### split

`ARRAY<VARCHAR> split(VARCHAR content, VARCHAR delimiter)`

根据分隔符拆分字符串，将拆分后的所有字符串以 ARRAY 的格式返回。

示例 `select split("a,b,c",",")`

### split_part

`VARCHAR split_part(VARCHAR content, VARCHAR delimiter, INT field)`

根据分割符拆分字符串，返回指定的分割部分（从 1 开始计数）。

示例 `select split_part("abca", "a", -1)`

### starts_with

`BOOLEAN starts_with(VARCHAR str, VARCHAR prefix)`

如果字符串以指定前缀开头返回 1，否则返回 0，任意参数为 NULL 则返回 NULL。

示例 `select starts_with("hello world","hello")`

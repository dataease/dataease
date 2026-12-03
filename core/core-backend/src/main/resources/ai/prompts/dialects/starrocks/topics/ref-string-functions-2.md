# string functions · str_to_map 至 url_extract_parameter

> 在 StarRocks 3.5 查询 string functions 的参数、写法或返回值时读。

### str_to_map

`MAP<VARCHAR, VARCHAR> str_to_map(VARCHAR content[, VARCHAR delimiter[, VARCHAR map_delimiter]])`

将给定的字符串分割成键值对 (Key-Value pair)，返回包含这些键值对的 Map。

示例 `SELECT str_to_map('a:1|b:2|c:3', '|', ':') as map`

### strcmp

`INT strcmp(VARCHAR lhs, VARCHAR rhs)`

示例 `select strcmp("test1", "test1")`

### strleft

`VARCHAR strleft(VARCHAR str,INT len)`

从字符串左边部分返回指定长度的字符，长度的单位为「utf8 字符」。函数别名为 left.

### strright

`VARCHAR strright(VARCHAR str,INT len)`

从字符串右边部分返回指定长度的字符，长度的单位为「utf8 字符」。函数别名为 right。

### substring, substr

`VARCHAR substr(VARCHAR str, pos[, len])`

从指定位置开始提取字符，并返回指定长度的子字符串。

### substring_index

`VARCHAR substring_index(VARCHAR str, VARCHAR delimiter, INT count)`

从给定字符串中截取第 `count` 个分隔符之前或之后的字符串。

示例 `select substring_index("hello world", " ", 1)`

### translate

`TRANSLATE(source, from_string, to_string)`

用于替换给定字符串中的字符。该函数会将给定字符串 `source` 中出现在 `from_string` 中的字符替换为对应位置的 `to_string` 中的字符。

### trim

`VARCHAR trim(VARCHAR str[, VARCHAR characters])`

从字符串的左侧和右侧移除连续出现的空格或指定的字符。从 2.5.0 版本开始，支持从字符串中移除指定字符。

### ucase

`VARCHAR ucase(VARCHAR str)`

该函数与 `upper` 一致，将字符串转换为大写形式。

示例 `SELECT ucase("AbC123")`

### unhex

`UNHEX(str)`

将输入的参数 `str` 中的两个字符为一组转化为16进制后的字符，然后拼接成字符串输出。

示例 `select unhex('33')`

### upper

`upper(str)`

将字符串转换为大写形式。

### url_decode

`VARCHAR url_decode(VARCHAR str)`

将字符串从 application/x-www-form-urlencoded 格式转换回来。相反函数是 url_encode。

示例 `select url_decode('https%3A%2F%2Fdocs.starrocks.io%2Fdocs%2Fintroduction%2FStarRocks_intro%2F')`

### url_encode

`VARCHAR url_encode(VARCHAR str)`

将字符串根据 application/x-www-form-urlencoded 格式进行编码。

### url_extract_host

`VARCHAR url_extract_host(VARCHAR str)`

从一个 URL 中截取 host 部分。

### url_extract_parameter

`VARCHAR url_extract_parameter(VARCHAR str, VARCHAR name)`

从一个 URL 的 query 部分，获取指定参数（`name`）的取值。参数截取按照 RFC 1866#section-8.2.1 指定的方式。如果指定的参数不存在，返回 NULL。

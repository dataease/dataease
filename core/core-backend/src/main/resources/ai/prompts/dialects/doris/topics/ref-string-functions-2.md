# string functions · LTRIM 至 SPACE

> 在 Apache Doris 3.x 查询 string functions 的参数、写法或返回值时读。

### LTRIM

`LTRIM( <str> [, <trim_chars> ] )`

LTRIM 函数用于去除字符串左侧（开头部分）连续出现空格或指定字符。

### LTRIM_IN

`LTRIM_IN(<str> [, <rhs>])`

LTRIM_IN 函数用于移除字符串左侧的指定字符。当不指定移除字符集合时，默认移除左侧的空格；当指定字符集合时，将移除左侧出现的所有指定字符（不考虑字符集合顺序）。 LTRIM_IN 的特点是会移除指定字符集合中的任意字符组合，而 LTRIM 函数则是按照完整的字符串匹配进行移除。

### MASK

`MASK(<str> [, <upper> [, <lower> [, <number> ]]])`

MASK 函数主要作用是对数据进行屏蔽，以保护敏感信息，常用于数据脱敏场景。其行为默认是将输入的字符串中的大写字母转换为`X`，小写字母转换为`x`，数字转换为`n`。

示例 `select mask('abc123EFG')`

### MASK_FIRST_N

`MASK_FIRST_N( <str> [, <n> ])`

MASK_FIRST_N 函数主要作用是对数据的前 N 个字节进行屏蔽，以保护敏感信息，常用于数据脱敏场景。其行为是将前 N 个字节中的大写字母替换为`X`，小写字母替换为`x`，数字替换为`n`。

示例 `select mask_first_n("1234-5678-8765-4321", 4)`

### MASK_LAST_N

`MASK_LAST_N( <str> [, <n> ])`

MASK_LAST_N 函数主要作用是对数据的后 N 个字节进行屏蔽，以保护敏感信息，常用于数据脱敏场景。其行为是将后 N 个字节中的大写字母替换为`X`，小写字母替换为`x`，数字替换为`n`。

示例 `select mask_last_n("1234-5678-8765-4321", 4)`

### MULTI_MATCH_ANY

`TINYINT multi_match_any(VARCHAR haystack, ARRAY<VARCHAR> patterns)`

示例 `select multi_match_any('Hello, World!', ['hello', '!', 'world'])`

### MULTI_SEARCH_ALL_POSITIONS

`ARRAY<INT> multi_search_all_positions(VARCHAR haystack, ARRAY<VARCHAR> needles)`

示例 `select multi_search_all_positions('Hello, World!', ['hello', '!', 'world'])`

### NGRAM_SEARCH

`DOUBLE ngram_search(VARCHAR text,VARCHAR pattern,INT gram_num)`

示例 `select ngram_search('123456789' , '12345' , 3)`

### OVERLAY

`OVERLAY(<str>, <pos>, <len>, <newstr>)`

OVERLAY 函数用于将一个字符串替换另一个字符串中的一部分。

示例 `select overlay('Quadratic', 3, 4, 'What')`

### PARSE_URL

`PARSE_URL( <url>, <name> )`

PARSE_URL 函数主要用于解析 URL 字符串，并从中提取各种组成部分，如协议、主机、路径、查询参数等。

### PROTOCOL

`PROTOCOL( <url> )`

PROTOCOL 函数主要用于提取 URL 字符串中的协议部分。

示例 `SELECT protocol(null)`

### QUOTE

`VARCHAR quote(VARCHAR str)`

示例 `select quote('hello world!\\t')`

### RANDOM_BYTES

`RANDOM_BYTES( <len> )`

RANDOM_BYTES 函数用于生成指定长度的随机字节序列。

### REGEXP

`REGEXP(<str>, <pattern>)`

对字符串 str 执行正则表达式匹配，匹配成功时返回 true，否则返回 false。pattern 为正则表达式模式。 需要注意的是，在处理字符集匹配时，应使用 Utf-8 标准字符类。这确保函数能够正确识别和处理来自不同语言的各种字符。

### REGEXP_EXTRACT

`REGEXP_EXTRACT(<str>, <pattern>, <pos>)`

此函数用于对给定字符串 STR 执行正则匹配，并提取符合指定模式的第 POS 个匹配部分。若函数要返回匹配结果，该模式必须与 STR 的某些部分完全匹配。

示例 `SELECT regexp_extract('AbCdE', '([[:lower:]]+)C([[:lower:]]+)', 1)`

### REGEXP_EXTRACT_ALL

`REGEXP_EXTRACT_ALL(<str>, <pattern>)`

REGEXP_EXTRACT_ALL 函数用于对给定字符串str执行正则表达式匹配，所有与指定 pattern 匹配的文本串当中的与第一个子模式匹配的部分。为了使函数返回表示模式匹配部分的字符串数组，该模式必须与输入字符串 str 的一部分完全匹配。如果没有匹配项，或模式不包含任何子模式，则返回空字符串。

示例 `SELECT regexp_extract_all('AbCdE', '([[:lower:]]+)C([[:lower:]]+)')`

### REGEXP_EXTRACT_OR_NULL

`REGEXP_EXTRACT_OR_NULL(<str>, <pattern>, <pos>)`

从文本字符串中提取与目标正则表达式模式匹配的第一个子字符串，并根据表达式组索引从中提取特定组。

示例 `SELECT REGEXP_EXTRACT_OR_NULL('123AbCdExCx', '([[:lower:]]+)C([[:lower:]]+)', 1)`

### REGEXP_REPLACE

`REGEXP_REPLACE(<str>, <pattern>, <repl>)`

对 STR 字符串进行正则匹配，将匹配 pattern 的部分替换为新字符串。

示例 `SELECT regexp_replace('a b c', ' ', '-')`

### REGEXP_REPLACE_ONE

`REGEXP_REPLACE_ONE(<str>, <pattern>, <repl>)`

REGEXP_REPLACE_ONE 函数是一个强大的工具，用于对给定字符串执行正则表达式匹配。它允许您查找并替换字符串中首次出现的特定模式。

示例 `SELECT regexp_replace_one('a b c', ' ', '-')`

### REPEAT

`REPEAT( <str>, <count> )`

REPEAT 函数用于将一个字符串重复指定的次数。

示例 `SELECT repeat("a", 3)`

### REPLACE

`REPLACE ( <str>, <old>, <new> )`

REPLACE 函数用于将字符串中的一部分字符替换为其他字符。

示例 `SELECT replace('hello world', 'world', 'universe')`

### REPLACE_EMPTY

`REPLACE_EMPTY ( <str>, <old>, <new> )`

REPLACE_EMPTY 函数用于将字符串中的一部分字符替换为其他字符。和 REPLACE 函数不同的是，当 `old` 为空字符串时，会将 `new` 字符串插入到 `str` 字符串的每个字符前，以及 `str` 字符串的最后。

示例 `SELECT replace_empty("abc", '', 'xyz')`

### REVERSE

`REVERSE( <seq> )`

REVERSE 函数用于将字符串中的字符顺序颠倒或将数组中的元素顺序颠倒。

示例 `SELECT reverse('hello')`

### RPAD

`RPAD ( <str> , <len> , <pad>)`

用于在原始字符串的右侧填充指定的字符，直到达到指定的长度。

示例 `SELECT rpad('hello', 1, '')`

### RTRIM

`RTRIM( <str> [, <trim_chars> ] )`

RTRIM 函数用于去除字符串右侧（结尾部分）连续出现空格或指定字符。

### RTRIM_IN

`RTRIM_IN(<str>[, <rhs>])`

RTRIM_IN 函数用于移除字符串右侧的指定字符。当不指定移除字符集合时，默认移除右侧的空格；当指定字符集合时，将移除右侧出现的所有指定字符（不考虑字符集合顺序）。 RTRIM_IN 的特点是会移除指定字符集合中的任意字符组合，而 RTRIM 函数则是按照完整的字符串匹配进行移除。

### SPACE

`SPACE ( <len> )`

生成由指定数量的空格组成的字符串。

示例 `SELECT space(10)`

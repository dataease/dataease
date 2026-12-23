# string functions · SPLIT_BY_STRING 至 XPATH_STRING

> 在 Apache Doris 3.x 查询 string functions 的参数、写法或返回值时读。

### SPLIT_BY_STRING

`SPLIT_BY_STRING ( <str>, <separator> )`

将输入字符串按照指定的字符串拆分成字符串数组。

示例 `SELECT split_by_string('', ',') AS result`

### SPLIT_PART

`SPLIT_PART ( <str>, <separator>, <part_index> )`

用于将一个字符串按照指定的分隔符拆分成多个部分，并返回其中的一个部分。

示例 `select split_part("hello world", " ", 1)`

### STARTS_WITH

`STARTS_WITH(<str>, <prefix>)`

STARTS_WITH 函数检查字符串是否以指定的前缀开头。如果字符串以指定的前缀开头，则返回 true；否则返回 false。

示例 `SELECT starts_with('hello world', 'hello')`

### STRCMP

`STRCMP(<str0>, <str1>)`

STRCMP 函数用于按照字典顺序比较两个字符串。该函数将返回一个整数值来表示两个字符串的比较结果。

示例 `SELECT strcmp('test', 'test')`

### STRLEFT

`STRLEFT(<str>, <len>)`

STRLEFT 函数用于返回字符串左边指定长度的部分。长度的单位为 UTF8 字符。

示例 `SELECT strleft('Hello doris', 5)`

### STRRIGHT

`STRRIGHT(<str>, <len>)`

STRRIGHT 函数用于返回字符串右边指定长度的部分。长度的单位为 UTF8 字符。

示例 `SELECT strright('Hello doris', 5)`

### SUB_REPLACE

`sub_replace(<str>, <new_str>, [ ,<start> [ , <len> ] ])`

`sub_replace` 函数用于替换字符串中的子字符串。可以指定要替换的子字符串和替换的目标字符串，返回用`new_str` 字符串替换 `str` 中从 `start` 开始长度为 len 的新字符串。其中 `start`, `len` 为负整数，返回 NULL, 且 `len` 的默认值为 `new_str` 的长度。

示例 `select sub_replace("this is origin str","NEW-STR",1)`

### SUBSTRING

`SUBSTRING(<str>, <pos> [, <len>])`

SUBSTRING 函数用于从字符串中提取子字符串。可以指定起始位置和长度，支持正向和反向提取。字符串中第一个字符的位置为 1。

示例 `SELECT substring('abc1', 2)`

### SUBSTRING_INDEX

`SUBSTRING_INDEX(<content>, <delimiter>, <field>)`

SUBSTRING_INDEX 函数用于截取字符串，根据指定的分隔符和出现次数来确定截取位置。该函数支持从左边或右边开始计数。

示例 `SELECT substring_index('hello world', ' ', 1)`

### TO_BASE64

`TO_BASE64(<str>)`

TO_BASE64 函数用于将输入的字符串转换为 Base64 编码格式。Base64 编码可以将任意二进制数据转换成由 64 个字符组成的字符串。

示例 `SELECT to_base64('1')`

### TOKENIZE

`VARCHAR TOKENIZE(VARCHAR str, VARCHAR properties)`

`TOKENIZE` 函数使用指定的分词器对字符串进行分词,并返回分词结果。该函数特别适用于测试和理解在使用倒排索引进行全文搜索时,文本将如何被分析处理。

示例 `SELECT TOKENIZE("Hello World", '"built_in_analyzer"="standard"')`

### TOP_LEVEL_DOMAIN

`TOP_LEVEL_DOMAIN(<url>)`

TOP_LEVEL_DOMAIN 函数用于从 URL 中提取顶级域名。如果输入的 URL 不合法，则返回空字符串。

示例 `SELECT top_level_domain('www.baidu.com')`

### TRANSLATE

`TRANSLATE(<source>, <from>, <to>)`

TRANSLATE 函数用于字符串替换，将源字符串中的字符按照映射规则进行转换。它会将源字符串中出现在 from 字符串中的字符替换为 to 字符串中对应位置的字符。

示例 `SELECT translate('abcd', 'a', 'z')`

### TRIM

`TRIM( <str> [ , <rhs>])`

用于删除字符串两端的空格或指定字符，当没有 rhs 参数时，将参数 str 中右侧和左侧开始部分连续出现的空格去掉，否则去掉 rhs

### TRIM_IN

`TRIM_IN( <str> [ , <rhs>])`

当没有 `rhs` 参数时，将参数 `str` 中右侧和左侧开始部分连续出现的空格去掉；当有 `rhs` 参数时，在字符串的两端查找并移除 `rhs` 字符集合中的任何字符（不考虑顺序）

### UNHEX

`UNHEX(<str>)`

`unhex` 函数用于将十六进制字符串转换为原始字符串。将每两个十六进制字符转换为一个字节。当传入的参数为 NULL 时，将返回 `NULL`；其他无效值返回空字符串。 `unhex_null` 函数与`unhex`函数作用一致。但是当传入的参数为 NULL 时，也将返回`NULL`。

示例 `select unhex('@')`

### URL_DECODE

`URL_DECODE( <str> )`

将 URL 转换为解码字符串。

示例 `select url_decode('https%3A%2F%2Fdoris.apache.org%2Fzh-CN%2Fdocs%2Fsql-manual%2Fsql-functions%2Fstring-functions')`

### URL_ENCODE

`URL_ENCODE( <str> )`

使用 UTF-8 编码完成所提供文本的 URL 编码。通常用于对作为 URL 的一部分传递的参数信息进行编码

### UUID

`UUID()`

用于返回一个随机的 uuid 字符串

示例 `select UUID()`

### XPATH_STRING

`XPATH_STRING(<xml_string>, <xpath_expression>)`

XPATH_STRING 函数用于解析 XML 字符串并返回第一个匹配 XPath 表达式的 XML 节点。

示例 `SELECT xpath_string('<a>123</a>', '/a')`

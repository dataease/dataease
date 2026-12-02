# string functions · APPEND_TRAILING_CHAR_IF_ABSENT 至 UCASE / UPPER

> 在 Apache Doris 3.x 查询 string functions 的参数、写法或返回值时读。

### APPEND_TRAILING_CHAR_IF_ABSENT

`APPEND_TRAILING_CHAR_IF_ABSENT(<str>, <trailing_char>)`

用于在字符串末尾添加特定字符（如空格、特定符号等），如果该字符不存在于字符串的结尾时进行添加。函数的作用是确保字符串以特定字符结尾。

示例 `SELECT APPEND_TRAILING_CHAR_IF_ABSENT('a', 'c')`

### ASCII

`ASCII ( <str> )`

返回字符串第一个字符对应的 ascii 码

示例 `SELECT ASCII('1'),ASCII('234')`

### AUTO_PARTITION_NAME

`AUTO_PARTITION_NAME('RANGE', unit, datetime)`

按自动 RANGE 分区规则生成分区名，以 VARCHAR 返回。LIST 分区使用 AUTO_PARTITION_NAME('LIST', str [, str ...])。

示例 `SELECT AUTO_PARTITION_NAME('range', 'month', '2022-12-12 19:20:30')`

### CHAR | String Functions

`CHAR ( <expr> [ , <expr> ... ] [ USING <charset_name> ] )`

按给定整数的字节值构造字符串，USING 指定结果字符集。

### CHAR_LENGTH

`CHAR_LENGTH ( <str> )`

计算字符串的长度，对于多字节字符，返回字符数。

示例 `select CHAR_LENGTH("abc"),CHAR_LENGTH("中国")`

### CONCAT

`CONCAT ( <expr> [ , <expr> ... ] )`

按参数顺序拼接字符串，任一参数为 NULL 时返回 NULL。

### CONCAT_WS

`CONCAT_WS ( <sep> , <str> [ , <str> ] )`

`CONCAT_WS ( <sep> , <array> [ , <array> ])`

示例 `SELECT CONCAT_WS("or", "d", "is"),CONCAT_WS(NULL, "d", "is"),CONCAT_WS('or', 'd', NULL, 'is')`

### COUNT_SUBSTRINGS

`COUNT_SUBSTRINGS(<str>, <pattern>)`

COUNT_SUBSTRINGS 函数用于计算一个字符串中指定子串出现的次数。注意：当前实现在每次匹配到子串时，会偏移一个子串长度继续查找。例如，当 str='ccc' 且 pattern='cc' 时，返回结果为 1。

示例 `SELECT count_substrings('a1b1c1d', '1')`

### CUT_TO_FIRST_SIGNIFICANT_SUBDOMAIN

`CUT_TO_FIRST_SIGNIFICANT_SUBDOMAIN(<url>)`

CUT_TO_FIRST_SIGNIFICANT_SUBDOMAIN 函数用于从 URL 中提取域名的有效部分，包含顶级域名直至"第一个有效子域"。如果输入的 URL 不合法，则返回空字符串。

示例 `SELECT cut_to_first_significant_subdomain('www.baidu.com')`

### DIGITAL_MASKING

`DIGITAL_MASKING( <digital_number> )`

`digital_masking` 函数用于对数字进行脱敏处理。根据指定的脱敏规则，将数字的部分字符替换为 * 。别名函数，原始函数为 `concat(left(id,3),'',right(id,4))`。

示例 `select digital_masking(13812345678)`

### DOMAIN

`DOMAIN ( <url> )`

提取字符串 URL 中的域名

### DOMAIN_WITHOUT_WWW

`DOMAIN_WITHOUT_WWW ( <url> )`

提取字符串 URL 中不带前缀 www 的域名

### ELT

`ELT ( <pos> , <str> [ , <str> ] )`

示例 `SELECT ELT(1, 'aaa', 'bbb'),ELT(2, 'aaa', 'bbb'), ELT(0, 'aaa', 'bbb'),ELT(2, 'aaa', 'bbb')`

### ENDS_WITH

`ENDS_WITH ( <str> , <suffix> )`

示例 `SELECT ENDS_WITH("Hello doris", "doris"),ENDS_WITH("Hello doris", "Hello")`

### EXTRACT_URL_PARAMETER

`EXTRACT_URL_PARAMETER ( <url> , <name> )`

返回 URL 中 `name` 参数的值（如果存在）, 否则为空字符串。

### FIND_IN_SET

`FIND_IN_SET ( <str> , <strlist> )`

返回 strlist 中第一次出现 str 的位置（从 1 开始计数）。

示例 `SELECT FIND_IN_SET("b", "a,b,c")`

### FIRST_SIGNIFICANT_SUBDOMAIN

`FIRST_SIGNIFICANT_SUBDOMAIN ( <url> )`

在 URL 中提取出“第一个有效子域”返回，若不合法则会返回空字符串。

示例 `SELECT FIRST_SIGNIFICANT_SUBDOMAIN("www.baidu.com"),FIRST_SIGNIFICANT_SUBDOMAIN("www.google.com.cn"),FIRST_SIGNIFICANT_SUBDOMAIN("wwwwwwww")`

### FROM_BASE64

`FROM_BASE64 ( <str> )`

示例 `SELECT FROM_BASE64('MQ=='),FROM_BASE64('MjM0'),FROM_BASE64(NULL)`

### HEX

`HEX ( <str> )`

如果输入参数是数字，返回十六进制值的字符串表示形式。

示例 `SELECT HEX(12),HEX(-1)`

### INITCAP

`INITCAP ( <str> )`

将参数中包含的单词首字母大写，其余字母转为小写。单词是由非字母数字字符分隔的字母数字字符序列。

示例 `SELECT INITCAP('hello hello.,HELLO123HELlo')`

### INSTR

`INSTR ( <str> , <substr> )`

示例 `SELECT INSTR("abc", "b"),INSTR("abc", "d")`

### INT_TO_UUID

`INT_TO_UUID ( <int128> )`

对于输入的已编码 LARGEINT，转译为原始的 uuid 字符串。

示例 `SELECT INT_TO_UUID(95721955514869408091759290071393952876)`

### LCASE / LOWER

`LCASE(str)`

`LOWER(str)`

返回转换为小写的字符串。

示例 `SELECT LOWER('AbC')`

### LENGTH

`LENGTH ( <str> )`

返回字符串的字节数。

示例 `SELECT LENGTH("abc"),length("中国")`

### LOCATE

`LOCATE ( <substr> , <str> [, <pos> ] )`

返回 substr 在 str 中出现的位置（从 1 开始计数）。如果指定第 3 个参数 pos，则从 str 以 pos 下标开始的字符串处开始查找 substr 出现的位置。如果没有找到，返回 0

示例 `SELECT LOCATE('bar', 'foobarbar'),LOCATE('xbar', 'foobar'),LOCATE('bar', 'foobarbar', 5)`

### LPAD

`LPAD ( <str> , <len> , <pad>)`

返回 str 中长度为 len（从首字母开始算起）的字符串。

示例 `SELECT LPAD("hi", 5, "xy"),LPAD("hi", 1, "xy"),LPAD("", 0, "")`

### UCASE / UPPER

`UCASE(str)`

`UPPER(str)`

返回转换为大写的字符串。

示例 `SELECT UPPER('AbC')`

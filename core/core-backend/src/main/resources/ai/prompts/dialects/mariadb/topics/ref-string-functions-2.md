# String Functions · STRCMP 至 WEIGHT_STRING

> 在 MariaDB 13.0.2 截取子串、比较字符串、解码十六进制、处理填充或排序权重时读。

### STRCMP

`STRCMP(expr1,expr2)`

该示例返回 `-1`。

示例 `SELECT STRCMP('text', 'text2')`

### SUBSTR

与下节的 `SUBSTRING` 同义，接受相同的参数形式。例如 `SUBSTR('Knowledgebase',5)` 返回 'ledgebase'。

### SUBSTRING

`SUBSTRING(str,pos), SUBSTRING(str FROM pos), SUBSTRING(str,pos,len), SUBSTRING(str FROM pos FOR len)`

该示例返回 `ledgebase`。

示例 `SELECT SUBSTRING('Knowledgebase',5)`

### SUBSTRING_INDEX

`SUBSTRING_INDEX(str,delim,count)`

该示例返回 `www.mariadb`。

示例 `SELECT SUBSTRING_INDEX('www.mariadb.org', '.', 2)`

### TO_BASE64

`TO_BASE64(str)`

该示例返回 `TWFyaWE=`。

示例 `SELECT TO_BASE64('Maria')`

### TO_CHAR

`TO_CHAR(expr[, fmt])`

该示例返回 `1980-01-11`。

示例 `SELECT TO_CHAR('1980-01-11 04:50:39', 'YYYY-MM-DD')`

### TRIM

`TRIM([{BOTH | LEADING | TRAILING} [remstr] FROM] str), TRIM([remstr FROM] str)`

示例 `SELECT TRIM(''),TRIM_ORACLE('')`

### Type Conversion

`Type Conversion`

该示例返回 `30`。

示例 `SELECT 15+'15'`

### UCASE

`UCASE(str)`

### UNCOMPRESSED_LENGTH

`UNCOMPRESSED_LENGTH(compressed_string)`

该示例返回 `30`。

示例 `SELECT UNCOMPRESSED_LENGTH(COMPRESS(REPEAT('a',30)))`

### UNHEX

`UNHEX(str)`

该示例返回 `4D617269614442`。

示例 `SELECT HEX('MariaDB')`

### UPDATEXML

`UpdateXML(xml_target, xpath_expr, new_xml)`

### UPPER

`UPPER(str) UCASE(str)`

示例 `SELECT UPPER(surname), givenname FROM users ORDER BY surname`

### WEIGHT_STRING

`WEIGHT_STRING(str [AS {CHAR|BINARY}(N)] [LEVEL levels] [flags]) levels: N [ASC|DESC|REVERSE] [, N [ASC|DESC|REVERSE]] ...`

该示例返回 `0058`。

示例 `SELECT HEX(WEIGHT_STRING('x'))`

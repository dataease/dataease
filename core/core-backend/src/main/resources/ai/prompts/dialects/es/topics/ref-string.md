# string · ASCII 至 UCASE

> 在 Elasticsearch SQL 8.17 查 string 的参数、写法或返回结果时读。

### ASCII

`ASCII(string_exp)`

返回 integer。

示例 `SELECT ASCII('Elastic')`

### BIT_LENGTH

`BIT_LENGTH(string_exp)`

返回 integer。

示例 `SELECT BIT_LENGTH('Elastic')`

### CHAR

`CHAR(code)`

返回 string。

示例 `SELECT CHAR(69)`

### CHAR_LENGTH

同一函数的登记名称为 `CHAR_LENGTH`、`CHARACTER_LENGTH`。

`CHAR_LENGTH(string_exp)`

返回 integer。

示例 `SELECT CHAR_LENGTH('Elastic')`

### CONCAT

`CONCAT( string_exp1, string_exp2)`

返回 string。

示例 `SELECT CONCAT('Elasticsearch', ' SQL')`

### INSERT

`INSERT( source, start, length, replacement)`

返回 string。

示例 `SELECT INSERT('Elastic ', 8, 1, 'search')`

### LCASE

`LCASE(string_exp)`

返回 string。

示例 `SELECT LCASE('Elastic')`

### LEFT

`LEFT( string_exp, count)`

返回 string。

示例 `SELECT LEFT('Elastic',3)`

### LENGTH

`LENGTH(string_exp)`

返回 integer。

示例 `SELECT LENGTH('Elastic ')`

### LOCATE

`LOCATE( pattern, source [, start] )`

返回 integer。

示例 `SELECT LOCATE('a', 'Elasticsearch')`

### LTRIM

`LTRIM(string_exp)`

返回 string。

示例 `SELECT LTRIM(' Elastic')`

### OCTET_LENGTH

`OCTET_LENGTH(string_exp)`

返回 integer。

示例 `SELECT OCTET_LENGTH('Elastic')`

### POSITION

`POSITION( string_exp1, string_exp2)`

返回 integer。

示例 `SELECT POSITION('Elastic', 'Elasticsearch')`

### REPEAT

`REPEAT( string_exp, count)`

返回 string。

示例 `SELECT REPEAT('La', 3)`

### REPLACE

`REPLACE( source, pattern, replacement)`

返回 string。

示例 `SELECT REPLACE('Elastic','El','Fant')`

### RIGHT

`RIGHT( string_exp, count)`

返回 string。

示例 `SELECT RIGHT('Elastic',3)`

### RTRIM

`RTRIM(string_exp)`

返回 string。

示例 `SELECT RTRIM('Elastic ')`

### SPACE

`SPACE(count)`

返回 string。

示例 `SELECT SPACE(3)`

### STARTS_WITH

`STARTS_WITH( source, pattern)`

返回 boolean value。

示例 `SELECT STARTS_WITH('Elasticsearch', 'Elastic')`

### SUBSTRING

`SUBSTRING( source, start, length)`

返回 string。

示例 `SELECT SUBSTRING('Elasticsearch', 0, 7)`

### TRIM

`TRIM(string_exp)`

返回 string。

示例 `SELECT TRIM(' Elastic ') AS trimmed`

### UCASE

`UCASE(string_exp)`

返回 string。

示例 `SELECT UCASE('Elastic')`

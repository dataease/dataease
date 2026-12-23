# Data type formatting · CAST 至 TRY_CAST

> 在 Amazon Redshift 查 Data type formatting 的参数、写法或返回结果时读。

### CAST

`CAST ( expression AS type ) expression :: type`

示例 `SELECT cast(pricepaid as integer) from sales where salesid=100`

### CONVERT

`CONVERT ( type , expression )`

### TEXT_TO_INT_ALT

`TEXT_TO_INT_ALT ( expression [ , ' format '])`

返回 INTEGER。

示例 `SELECT text_to_int_alt('123-')`

### TEXT_TO_NUMERIC_ALT

`TEXT_TO_NUMERIC_ALT ( expression [, ' format '] [, precision , scale ])`

返回 DECIMAL。

示例 `SELECT text_to_numeric_alt('1.5')`

### TO_CHAR

`TO_CHAR ( timestamp_expression | numeric_expression , ' format ')`

返回 VARCHAR。

示例 `SELECT to_char(timestamp '2009-12-31 23:15:59', 'MONTH-DY-DD-YYYY HH12:MIPM')`

### TO_DATE

`TO_DATE( string , format )`

返回 DATE。

示例 `SELECT to_date('02 Oct 2001', 'DD Mon YYYY')`

### TO_NUMBER

`to_number( string , format )`

返回 DECIMAL。

示例 `SELECT to_number('12,454.8-', 'FM99G999D9S')`

### TRY_CAST

`TRY_CAST(expression AS type)`

示例 `SELECT TRY_CAST('123' AS INT)`

# 内置函数 · TO_DATETIME 至 WM_CONCAT

> 在 KingbaseES V8 查 内置函数 的参数、写法或返回结果时读。

### TO_DATETIME

`to_datetime(datetimetxt, fmt) to_datetime(datetimetxt)`

示例 `SELECT to_datetime('1991-07-09 10:08:55', 'YYYY-MM-DD HH24:MI:SS')`

### TO_DSINTERVAL

`TO_DSINTERVAL ( ' { sql_format | ds_iso_format } ' [ DEFAULT return_value ON CONVERSION ERROR ] )`

`[+ | -] days hours : minutes : seconds [. frac_secs ]`

`[-] P [days D] [T [hours H] [minutes M] [seconds [. frac_secs] S ] ]`

示例 `SELECT to_dsinterval('5 23:58:59.23574') FROM dual`

### TO_HEX

`to_hex(number)`

示例 `SELECT to_hex(14)`

### TO_MULTI_BYTE

`to_multi_byte(str)`

示例 `SELECT to_multi_byte('１２３＼＼\\￥￥＄$456') FROM dual`

### TO_NUMBER

`TO_NUMBER(text,fmt)`

示例 `SELECT to_number('12,454.8-', '99G999D9S')`

### TO_SINGLE_BYTE

`to_single_byte(str)`

示例 `SELECT to_single_byte('１２３＼＼\\￥￥＄$456') FROM dual`

### TO_TIMESTAMP

`to_timestamp(precision double)`

示例 `SELECT to_timestamp (1284352323)`

### TO_TIMESTAMP_TZ

`to_timestamp_tz(precision double)`

示例 `SELECT to_timestamp_tz(1284352323)`

### TO_YMINTERVAL

`( ' { [+|-] years - months | ym_iso_format } ' [ DEFAULT return_value ON CONVERSION ERROR ] )`

`[-] P [ years Y ] [months M] [days D] [T [hours H] [minutes M] [seconds [. frac_secs] S ] ]`

示例 `SELECT to_yminterval('5-8') FROM dual`

### TRANSACTION_TIMESTAMP

`TRANSACTION_TIMESTAMP()`

示例 `SELECT TRANSACTION_TIMESTAMP()`

### TRANSLATE

`TRANSLATE(expr, from_string, to_string)`

示例 `SELECT TRANSLATE('SQL*Plus User''s Guide', ' */''', '___') FROM DUAL`

### TRIM

`TRIM([ { { LEADING | TRAILING | BOTH } [ trim_character ] | trim_character } FROM ] trim_source )`

返回字符串。

### TRUNC

`TRUNC(date [, fmt ])`

`TRUNC(n1 [, n2 ])`

`trunc(text [, int])`

日期重载按格式截断并返回 date。数值重载向零截断到指定小数位，V8 手册区分无位数参数时的输入数值类型与带位数时的 NUMBER。
文本重载先解析标准数字，返回 numeric，非法数字文本报错。
V9 PG 模式下 TRUNC(CAST(-12.39 AS numeric),1) 得 numeric 的 -12.3。

下列 UNNEST 涉及数组展开，VAR_POP、VAR_SAMP、WM_CONCAT 涉及聚合。计算字段需另查编辑器支持的函数和聚合粒度。

示例 `SELECT TRUNC(TO_DATE('27-OCT-92','DD-MON-YY'), 'YEAR') "New Year" FROM DUAL`

### UCASE

`ucase(string)`

示例 `SELECT ucase('abcdefG5')`

### UNICODE

`UNICODE(character_expression)`

返回整数。

示例 `SELECT UNICODE('KingbaseES')`

### UNNEST

`UNNEST( array_expression [, ... ] ) [WITH ORDINALITY] [[AS] table_alias [(column_alias [, ... ])]]`

示例 `SELECT id,unnest(string_to_array(element,'')) AS elem`

### UPPER

`upper(char)`

返回text。

示例 `SELECT UPPER(last_name) "Uppercase" FROM employees`

### USER

`USER`

返回VARCHAR。

示例 `SELECT USER FROM DUAL`

### USERENV

`USERENV('parameter')`

返回NUMBER。

示例 `SELECT USERENV('LANGUAGE') "Language" FROM DUAL`

### VALUE

`value(x record)`

示例 `SELECT value(t) FROM persons t`

### VAR_POP

`var_pop(expression)`

示例 `SELECT var_pop(c1) FROM (VALUES(1),(2),(3),(4),(5)) AS t(c1)`

### VAR_SAMP

`var_samp(expression)`

示例 `SELECT var_samp(c1) FROM (VALUES(1),(2),(3),(4),(5)) AS t(c1)`

### VERSION

`VERSION`

返回TEXT。

示例 `SELECT VERSION FROM DUAL`

### WM_CONCAT

`wm_concat(column)`

示例 `SELECT wm_concat(name) FROM wm_concat_test`

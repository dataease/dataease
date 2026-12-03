# String Functions · ASCII 至 SPACE

> 在 MariaDB 13.0.2 比较字符长度、字节数和位数，或按模式匹配、替换与拼接文本时读。

### ASCII

`ASCII(str)`

该示例返回 `57`。

示例 `SELECT ASCII(9)`

### BIN

`BIN(N)`

该示例返回 `1100`。

示例 `SELECT BIN(12)`

### BINARY Operator

`BINARY`

该示例返回 `1`。

示例 `SELECT 'a' = 'A'`

### BIT_LENGTH

`BIT_LENGTH(str)`

该示例返回 `32`。

示例 `SELECT BIT_LENGTH('text')`

### CAST

`CAST(expr AS type)`

示例 `SELECT CAST("abc" AS BINARY)`

### CHAR Function

`CHAR(N,... [USING charset_name])`

示例 `SELECT CHARSET(CHAR(0x65)), CHARSET(CHAR(0x65 USING utf8))`

### CHAR_LENGTH

`CHAR_LENGTH(str)` 与 `CHARACTER_LENGTH(str)` 都按字符计数，输入 NULL 时返回 NULL。

该示例返回 `7`。

示例 `SELECT CHAR_LENGTH('MariaDB')`

### CHR

`CHR(N)`

该示例返回 `C`。

示例 `SELECT CHR(67)`

### CONCAT

`CONCAT(str1,str2,...)`

示例 `SELECT CONCAT(CAST(int_col AS CHAR), char_col)`

### CONCAT_WS

`CONCAT_WS(separator,str1,str2,...)`

该示例返回 `First name,Second name,Last Name`。

示例 `SELECT CONCAT_WS(',','First name','Second name','Last Name')`

### CONVERT

`CONVERT(expr,type), CONVERT(expr USING transcoding_name)`

示例 `SELECT CONVERT('abc' USING utf8)`

### ELT

`ELT(N, str1[, str2, str3,...])`

该示例返回 `ej`。

示例 `SELECT ELT(1, 'ej', 'Heja', 'hej', 'foo')`

### EXPORT_SET

`EXPORT_SET(bits, on, off[, separator[, number_of_bits]])`

该示例返回 `Y,N,Y,N`。

示例 `SELECT EXPORT_SET(5,'Y','N',',',4)`

### EXTRACTVALUE

`EXTRACTVALUE(xml_frag, xpath_expr)`

### FIELD

`FIELD(pattern, str1[,str2,...])`

示例 `SELECT FIELD('ej', 'Hej', 'ej', 'Heja', 'hej', 'foo') AS 'Field Results'`

### FIND_IN_SET

`FIND_IN_SET(pattern, strlist)`

该示例返回 `2`。

示例 `SELECT FIND_IN_SET('b','a,b,c,d') AS "Found Results"`

### FORMAT

`FORMAT(num, decimal_position[, locale])`

该示例返回 `1,234,567,890.0988`。

示例 `SELECT FORMAT(1234567890.09876543210, 4) AS 'Format'`

### FROM_BASE64

`FROM_BASE64(str)`

该示例返回 `TWFyaWE=`。

示例 `SELECT TO_BASE64('Maria') AS 'Input'`

### HEX

`HEX(N_or_S)`

该示例返回 `FF`。

示例 `SELECT HEX(255)`

### INSERT Function

`INSERT Function`

该示例返回 `QuWhattic`。

示例 `SELECT INSERT('Quadratic', 3, 4, 'What')`

### INSTR

`INSTR(str,substr)`

该示例返回 `4`。

示例 `SELECT INSTR('foobarbar', 'bar')`

### LCASE

`LCASE(str)`

### LEFT

`LEFT(str,len)`

该示例返回 `Maria`。

示例 `SELECT LEFT('MariaDB', 5)`

### LENGTH

`LENGTH(str)`

默认模式按字节计数，Oracle 模式按字符计数。两种模式都可用 `OCTET_LENGTH(str)` 明确取字节数。

### LENGTHB

`LENGTHB(str)`

`LENGTHB` 和 `OCTET_LENGTH` 始终返回字节数，输入 NULL 时都返回 NULL。

### LIKE

`expr LIKE pat [ESCAPE 'escape_char'] expr NOT LIKE pat [ESCAPE 'escape_char']`

示例 `SELECT * FROM t1 WHERE d LIKE "T%"`

### LOCATE

`LOCATE(substr,str), LOCATE(substr,str,pos)`

该示例返回 `4`。

示例 `SELECT LOCATE('bar', 'foobarbar')`

### LOWER

`LOWER(str) LCASE(str)`

该示例返回 `quadratically`。

示例 `SELECT LOWER('QUADRATICALLY')`

### LPAD

`LPAD(str, len [,padstr])`

该示例返回 `.....hello`。

示例 `SELECT LPAD('hello',10,'.')`

### LTRIM

`LTRIM(str)`

示例 `SELECT QUOTE(LTRIM(' MariaDB '))`

### MAKE_SET

`MAKE_SET(bits,str1,str2,...)`

该示例返回 `a`。

示例 `SELECT MAKE_SET(1,'a','b','c')`

### MATCH AGAINST

`MATCH (col1,col2,...) AGAINST (expr [search_modifier])`

该示例返回 `There was a wicked witch`。

示例 `SELECT * FROM ft_myisam WHERE MATCH(copy) AGAINST('wicked')`

### MID

`MID(str,pos,len)`

该示例返回 `d`。

示例 `SELECT MID('abcd',4,1)`

### NATURAL_SORT_KEY

`NATURAL_SORT_KEY(str)`

该示例返回 `b1`。

示例 `SELECT c FROM t1`

### NOT LIKE

`expr NOT LIKE pat [ESCAPE 'escape_char']`

### NOT REGEXP

`expr NOT REGEXP pat, expr NOT RLIKE pat`

### OCTET_LENGTH

`OCTET_LENGTH(str)`

utf8mb4 下，`SELECT CHAR_LENGTH('订单'), LENGTH('订单'), OCTET_LENGTH('订单'), BIT_LENGTH('月')`
在默认模式返回 2、6、6、24，Oracle 模式返回 2、2、6、24。

### ORD

`ORD(str)`

该示例返回 `50`。

示例 `SELECT ORD('2')`

### POSITION

`POSITION(substr IN str)`

### QUOTE

`QUOTE(str)`

该示例返回 `'Don\'t!'`。

示例 `SELECT QUOTE("Don't!")`

### REGEXP

`expr REGEXP pat, expr RLIKE pat`

该示例返回 `0`。

示例 `SELECT 'Monty!' REGEXP 'm%y%%'`

### REGEXP_INSTR

`REGEXP_INSTR(subject, pattern)`

示例 `SELECT REGEXP_INSTR('abc','b')`

### REGEXP_REPLACE

`REGEXP_REPLACE(subject, pattern, replace)`

示例 `SELECT REGEXP_REPLACE('ab12cd','[0-9]','') AS remove_digits`

### REGEXP_SUBSTR

`REGEXP_SUBSTR(subject,pattern)`

示例 `SELECT REGEXP_SUBSTR('ab12cd','[0-9]+')`

### REPEAT Function

`REPEAT(str,count)`

该示例返回 `'MariaDB MariaDB MariaDB MariaDB '`。

示例 `SELECT QUOTE(REPEAT('MariaDB ',4))`

### REPLACE Function

`REPLACE(str,from_str,to_str)`

该示例返回 `WwWwWw.mariadb.org`。

示例 `SELECT REPLACE('www.mariadb.org', 'w', 'Ww')`

### REVERSE

`REVERSE(str)`

该示例返回 `stressed`。

示例 `SELECT REVERSE('desserts')`

### RIGHT

`RIGHT(str,len)`

该示例返回 `DB`。

示例 `SELECT RIGHT('MariaDB', 2)`

### RPAD

`RPAD(str, len [, padstr])`

该示例返回 `hello.....`。

示例 `SELECT RPAD('hello',10,'.')`

### RTRIM

`RTRIM(str)`

示例 `SELECT QUOTE(RTRIM('MariaDB '))`

### SFORMAT

`SFORMAT`

该示例返回 `The answer is 42.`。

示例 `SELECT SFORMAT("The answer is {}.", 42)`

### SOUNDEX

`SOUNDEX(str)`

该示例返回 `M631`。

示例 `SELECT SOUNDEX('MariaDB')`

### SOUNDS LIKE

`expr1 SOUNDS LIKE expr2`

示例 `SELECT givenname, surname FROM users WHERE givenname SOUNDS LIKE "robert"`

### SPACE

`SPACE(N)`

该示例返回 `' '`。

示例 `SELECT QUOTE(SPACE(6))`

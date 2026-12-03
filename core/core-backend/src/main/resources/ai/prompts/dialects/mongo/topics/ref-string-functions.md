# String Functions · ASCII() 至 UPPER()

> 通过 MongoDB Connector for BI 2.x 的 mongosqld 查询字符长度、字节数、子串、拼接或匹配文本时读。

本篇采用 Connector for BI 2.2 的 SQL 支持清单。BSON 字符串使用 UTF-8，按字符计数用 CHAR_LENGTH 或
CHARACTER_LENGTH，按字节计数用 LENGTH。版本未知时先确认 mongosqld 的版本及字段到 SQL 文本类型的映射。

### ASCII()

`ASCII(str)`

返回首字符的首个字节值。

示例 `ASCII('Ab')`

### CHARACTER_LENGTH()

`CHARACTER_LENGTH(str)`

按字符计数，包含多字节字符时可能小于 LENGTH。

示例 `CHARACTER_LENGTH('Ab')`

### CHAR_LENGTH()

`CHAR_LENGTH(str)`

按字符计数，包含多字节字符时可能小于 LENGTH。

示例 `CHAR_LENGTH('Ab')`

### CONCAT()

`CONCAT(str1,str2,...)`

返回文本。

示例 `CONCAT('a','b')`

### CONCAT_WS()

`CONCAT_WS(separator,str1,str2,...)`

返回文本。

示例 `CONCAT_WS('/', 'a','b')`

### ELT()

`ELT(N,str1,str2,str3,...)`

返回文本。

示例 `ELT(2,'a','b')`

### INSERT()

`INSERT(str,pos,len,newstr)`

返回文本。

示例 `INSERT('abc',2,1,'X')`

### INSTR()

`INSTR(str,substr)`

返回位置序号。

示例 `INSTR('abc','b')`

### LCASE()

`LCASE(str)`

转为小写文本。

示例 `LCASE('Ab')`

### LEFT()

`LEFT(str,len)`

返回文本。

示例 `LEFT('abc',2)`

### LENGTH()

`LENGTH(str)`

返回字节数。

示例 `LENGTH('Ab')`

### LOCATE()

`LOCATE(substr,str)`

`LOCATE(substr,str,pos)`

返回位置序号。

示例 `LOCATE('b','abc')`

### LOWER()

`LOWER(str)`

转为小写文本。

示例 `LOWER('Ab')`

### LTRIM()

`LTRIM(str)`

去掉左端的空格，返回文本。

示例 `LTRIM('Ab')`

### MID()

`MID(str,pos)`

`MID(str FROM pos)`

`MID(str,pos,len)`

`MID(str FROM pos FOR len)`

返回文本。

示例 `MID('abc',2,1)`

### NOT LIKE

`expr NOT LIKE pat [ESCAPE 'escape_char']`

示例 `city NOT LIKE '杭%'`

### NOT REGEXP

`expr NOT REGEXP pat`

`expr NOT RLIKE pat`

示例 `city NOT REGEXP '^杭'`

### REGEXP

`expr REGEXP pat`

`expr RLIKE pat`

示例 `city REGEXP '^杭'`

### REPLACE()

`REPLACE(str,from_str,to_str)`

返回文本。

示例 `REPLACE('abc','b','X')`

### RIGHT()

`RIGHT(str,len)`

返回文本。

示例 `RIGHT('abc',2)`

### RTRIM()

`RTRIM(str)`

去掉右端的空格，返回文本。

示例 `RTRIM('Ab')`

### SPACE()

`SPACE(N)`

返回文本。

示例 `SPACE(3)`

### SUBSTR()

`SUBSTR(str,pos)`

`SUBSTR(str FROM pos)`

`SUBSTR(str,pos,len)`

`SUBSTR(str FROM pos FOR len)`

返回文本。

示例 `SUBSTR('abc',2,1)`

### SUBSTRING()

`SUBSTRING(str,pos)`

`SUBSTRING(str FROM pos)`

`SUBSTRING(str,pos,len)`

`SUBSTRING(str FROM pos FOR len)`

返回文本。

示例 `SUBSTRING('abc',2,1)`

### SUBSTRING_INDEX()

`SUBSTRING_INDEX(str,delim,count)`

返回文本。

示例 `SUBSTRING_INDEX('a.b.c','.',2)`

### TRIM()

`TRIM('Ab')`

去掉两端的空格，返回文本。

### UCASE()

`UCASE(str)`

转为大写文本。

示例 `UCASE('Ab')`

### UPPER()

`UPPER(str)`

转为大写文本。

示例 `UPPER('Ab')`

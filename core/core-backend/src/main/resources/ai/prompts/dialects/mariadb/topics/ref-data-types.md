# Data Types · AUTO_INCREMENT 至 YEAR Data Type

> 选择字段类型，核对整数范围、小数精度、日期时间或二进制列的含义时读。

### AUTO_INCREMENT

`AUTO_INCREMENT`

示例 `SELECT * FROM animals`

### BIGINT

`BIGINT[(M)] [SIGNED | UNSIGNED | ZEROFILL]`

示例 `SELECT * FROM bigints`

### BINARY

`BINARY(M)`

该示例返回 `1234567890`。

示例 `SELECT * FROM bins`

### BIT

`BIT[(M)]`

示例 `SELECT b1+0, HEX(b1), OCT(b1), BIN(b1) FROM b`

### BLOB

`BLOB[(M)]`

### BLOB and TEXT Data Types

BLOB 保存字节串，TEXT 保存按字符集解释的文本。字符长度用 CHAR_LENGTH，存储字节长度用 OCTET_LENGTH。

### BOOLEAN

`BOOL, BOOLEAN`

该示例返回 `false`。

示例 `SELECT IF(0, 'true', 'false')`

### CHAR

`[NATIONAL] CHAR[(M)] [CHARACTER SET charset_name] [COLLATE collation_name]`

示例 `SELECT c='Maria',c='Maria ' FROM strtest`

### CHAR BYTE

BINARY 的别名。定长二进制串按字节比较。

### DATE

`DATE`

该示例返回 `2010-01-12`。

示例 `SELECT * FROM t1`

### DATETIME

`DATETIME [(microsecond precision)]`

该示例返回 `2011-03-11 00:00:00`。

示例 `SELECT * FROM t1`

### DECIMAL

`DECIMAL[(M[,D])] [SIGNED | UNSIGNED | ZEROFILL]`

M 为总位数，D 为小数位。转换金额时指定目标精度，例如 `CAST('12.345' AS DECIMAL(6,2))` 得 12.35；
相同转换遇 SQL NULL 仍返回 NULL。

### DOUBLE

`DOUBLE[(M,D)] [SIGNED | UNSIGNED | ZEROFILL] DOUBLE PRECISION[(M,D)] [SIGNED | UNSIGNED | ZEROFILL] REAL[(M,D)] [SIGNED | UNSIGNED | ZEROFILL]`

DOUBLE 保存近似值。例如 `ROUND(25E-1)` 的输入和结果为浮点类型；货币半值的舍入应采用 DECIMAL。

### ENUM

`ENUM('value1','value2',...) [CHARACTER SET charset_name] [COLLATE collation_name]`

示例 `SELECT * FROM fruits`

### FLOAT

`FLOAT[(M,D)] [SIGNED | UNSIGNED | ZEROFILL]`

### Floating-point Accuracy

`Floating-point Accuracy`

示例 `SELECT * FROM fpn WHERE f1*f1 = f2*f2`

### INET4

`INET4`

示例 `SELECT HEX(a), a FROM t1 ORDER BY a`

### INET6

`INET6`

该示例返回 `2001:db8::ff00:42:8329`。

示例 `SELECT * FROM t1`

### INT

`INT[(M)] [SIGNED | UNSIGNED | ZEROFILL] INTEGER[(M)] [SIGNED | UNSIGNED | ZEROFILL]`

示例 `SELECT * FROM ints`

### JSON Data Type

JSON 是具有 JSON 有效性约束的文本类型。用 JSON_EXTRACT 取 JSON 值，JSON_VALUE 取标量。

### LONGBLOB

长二进制串，上限为 2^32−1 字节，实际传输还受包大小限制。

### LONGTEXT

`LONGTEXT [CHARACTER SET charset_name] [COLLATE collation_name]`

### MEDIUMBLOB

中型二进制串，最多 2^24−1 字节。

### MEDIUMINT

`MEDIUMINT[(M)] [SIGNED | UNSIGNED | ZEROFILL]`

示例 `SELECT * FROM mediumints`

### MEDIUMTEXT

`MEDIUMTEXT [CHARACTER SET charset_name] [COLLATE collation_name]`

### Numeric Data Type Overview

`Numeric Data Type Overview`

示例 `SELECT * FROM zf`

### ROW

`ROW (<field name> <data type> [{, <field name> <data type>}... ])`

示例 `SELECT f1(rec.a), rec.a<10`

### SET Data Type

`SET('value1','value2',...) [CHARACTER SET charset_name] [COLLATE collation_name]`

### SMALLINT

`SMALLINT[(M)] [SIGNED | UNSIGNED | ZEROFILL]`

示例 `SELECT * FROM smallints`

### TEXT

`TEXT[(M)] [CHARACTER SET charset_name] [COLLATE collation_name]`

示例 `SELECT d='Maria',d='Maria ' FROM strtest`

### TIME

`TIME [(<microsecond precision>)]`

该示例返回 `90:00:00`。

示例 `SELECT * FROM time`

### TIMESTAMP

`TIMESTAMP [(<microsecond precision)]`

示例 `SELECT * FROM t`

### TINYBLOB

短二进制串，最多 255 字节。

### TINYINT

`TINYINT[(M)] [SIGNED | UNSIGNED | ZEROFILL]`

示例 `SELECT * FROM tinyints`

### TINYTEXT

`TINYTEXT [CHARACTER SET charset_name] [COLLATE collation_name]`

### UUID Data Type

`UUID`

该示例返回 `123e4567-e89b-12d3-a456-426655440000`。

示例 `SELECT * FROM t1`

### VARBINARY

`VARBINARY(M)`

该示例返回 `1234567890`。

示例 `SELECT * FROM varbins`

### VARCHAR

`[NATIONAL] VARCHAR(M) [CHARACTER SET charset_name] [COLLATE collation_name]`

示例 `SELECT v='Maria',v='Maria ' FROM strtest`

### YEAR Data Type

`YEAR[(4)]`

该示例返回 `1990`。

示例 `SELECT * FROM y`

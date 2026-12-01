# Data Types · AUTO_INCREMENT 至 YEAR Data Type

> 在 MariaDB 13.0.2 查 Data Types 的参数、写法或返回结果时读。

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

`BLOB and TEXT Data Types`

### BOOLEAN

`BOOL, BOOLEAN`

该示例返回 `false`。

示例 `SELECT IF(0, 'true', 'false')`

### CHAR

`[NATIONAL] CHAR[(M)] [CHARACTER SET charset_name] [COLLATE collation_name]`

示例 `SELECT c='Maria',c='Maria ' FROM strtest`

### CHAR BYTE

`CHAR BYTE`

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

该示例返回 `0000000001`。

示例 `SELECT * FROM t1`

### DOUBLE

`DOUBLE[(M,D)] [SIGNED | UNSIGNED | ZEROFILL] DOUBLE PRECISION[(M,D)] [SIGNED | UNSIGNED | ZEROFILL] REAL[(M,D)] [SIGNED | UNSIGNED | ZEROFILL]`

该示例返回 `00001`。

示例 `SELECT * FROM t1`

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

`JSON Data Type`

### LONGBLOB

`LONGBLOB`

### LONGTEXT

`LONGTEXT [CHARACTER SET charset_name] [COLLATE collation_name]`

### MEDIUMBLOB

`MEDIUMBLOB`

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

`TINYBLOB`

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

# Language Structure · Binary Literals 至 Table Value Constructors

> 在 MariaDB 13.0.2 查 Language Structure 的参数、写法或返回结果时读。

### Binary Literals

`Binary Literals`

该示例返回 `A`。

示例 `SELECT 0b1000001`

### Boolean Literals

`Boolean Literals`

### Date and Time Literals

`Date and Time Literals`

### Hexadecimal Literals

`Hexadecimal Literals`

示例 `SELECT x'61', X'61', 0x61`

### Identifier Case-sensitivity

`Identifier Case-sensitivity`

示例 `SELECT * FROM a_table WHERE A_table.id>10`

### Identifier Qualifiers

`Identifier Qualifiers`

### Numeric Literals

`Numeric Literals`

### Reserved Words

`Reserved Words`

### SQL_MODE=ORACLE

`SQL_MODE=ORACLE`

示例 `SELECT '' IS NULL`

### String Literals

`String Literals`

### Table Value Constructors

`VALUES ( row_value[, row_value...]), (...)...`

示例 `SELECT * FROM test.t1 UNION VALUES (70, 90), (100, 110)`

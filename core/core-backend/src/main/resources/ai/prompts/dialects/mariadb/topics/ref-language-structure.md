# Language Structure · Binary Literals 至 Table Value Constructors

> 辨别数字、日期、字符串或十六进制字面量，或核对 Oracle 模式对空串的解释时读。

### Binary Literals

`Binary Literals`

该示例返回 `A`。

示例 `SELECT 0b1000001`

### Boolean Literals

TRUE 为 1，FALSE 为 0。布尔测试 IS TRUE 和与数值 1 比较的含义不同。

### Date and Time Literals

DATE '2025-01-04' 表示一个日历日期；TIMESTAMP '2025-01-04 12:10:00' 表示日期时间。

### Hexadecimal Literals

`Hexadecimal Literals`

示例 `SELECT x'61', X'61', 0x61`

### Identifier Case-sensitivity

`Identifier Case-sensitivity`

示例 `SELECT * FROM a_table WHERE A_table.id>10`

### Identifier Qualifiers

按 database.table.column 解析限定名；含空格等特殊字符时逐段引用。

### Numeric Literals

12 是整数常量，12.30 是定点常量，1.23E1 是浮点常量。涉及金额时显式 CAST 为所需 DECIMAL 精度。

### Reserved Words

列名与 SELECT 等保留字冲突时使用反引号，点号分别区分数据库、表和列。

### SQL_MODE=ORACLE

13.0.2 中，默认模式或只指定 ORACLE 时，`'' IS NULL` 得 0。显式开启 EMPTY_STRING_IS_NULL 后，同一表达式得 1。

### String Literals

以两个单引号表示字符串中的单引号，如 'O''Brien'；反斜线的解释依 NO_BACKSLASH_ESCAPES。

### Table Value Constructors

`VALUES ( row_value[, row_value...]), (...)...`

示例 `SELECT * FROM test.t1 UNION VALUES (70, 90), (100, 110)`

# SUPER type information · DECIMAL_PRECISION 至 SIZE

> 在 Amazon Redshift 查 SUPER type information 的参数、写法或返回结果时读。

### DECIMAL_PRECISION

`DECIMAL_PRECISION( super_expression )`

返回 INTEGER。

示例 `SELECT DECIMAL_PRECISION(s) FROM t`

### DECIMAL_SCALE

`DECIMAL_SCALE( super_expression )`

返回 INTEGER。

示例 `SELECT DECIMAL_SCALE(s) FROM t`

### IS_ARRAY

`IS_ARRAY( super_expression )`

返回 BOOLEAN。

示例 `SELECT IS_ARRAY(JSON_PARSE('[1,2]'))`

### IS_BIGINT

`IS_BIGINT( super_expression )`

返回 BOOLEAN。

示例 `SELECT s, IS_BIGINT(s) FROM t`

### IS_BOOLEAN

`IS_BOOLEAN( super_expression )`

返回 BOOLEAN。

示例 `SELECT s, IS_BOOLEAN(s) FROM t`

### IS_CHAR

`IS_CHAR( super_expression )`

返回 BOOLEAN。

示例 `SELECT s, IS_CHAR(s) FROM t`

### IS_DECIMAL

`IS_DECIMAL( super_expression )`

返回 BOOLEAN。

示例 `SELECT s, IS_DECIMAL(s) FROM t`

### IS_FLOAT

`IS_FLOAT( super_expression )`

返回 BOOLEAN。

示例 `SELECT s, IS_FLOAT(s) FROM t`

### IS_INTEGER

`IS_INTEGER( super_expression )`

返回 BOOLEAN。

示例 `SELECT s, IS_INTEGER(s) FROM t`

### IS_OBJECT

`IS_OBJECT( super_expression )`

返回 BOOLEAN。

示例 `SELECT s, IS_OBJECT(s) FROM t`

### IS_SCALAR

`IS_SCALAR( super_expression )`

返回 BOOLEAN。

示例 `SELECT s, IS_SCALAR(s.name) FROM t`

### IS_SMALLINT

`IS_SMALLINT( super_expression )`

示例 `SELECT s, IS_SMALLINT(s) FROM t`

### IS_VARCHAR

`IS_VARCHAR( super_expression )`

返回 BOOLEAN。

示例 `SELECT s, IS_VARCHAR(s) FROM t`

### JSON_SIZE

`JSON_SIZE( super_expression )`

返回 INTEGER。

示例 `SELECT JSON_SIZE(JSON_PARSE('[10001,10002,"⬤"]'))`

### JSON_TYPEOF

`JSON_TYPEOF( super_expression )`

返回 VARCHAR。

示例 `SELECT JSON_TYPEOF(ARRAY(1,2))`

### SIZE

`SIZE( super_expression )`

返回 INTEGER。

示例 `SELECT a, SIZE(a) FROM test_super_size ORDER BY 2, 1`

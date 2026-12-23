# basic element · Bitwise Operators 至 Variables

> 在 Apache Doris 3.x 查询 basic element 的参数、写法或返回值时读。

### Bitwise Operators

`x & y`

`x | y`

`x ^ y`

`~x`

分别计算整数的按位与、或、异或和取反。

示例 `SELECT 6 & 3`

### Boolean Testing Operators

`expr IS TRUE`

`expr IS FALSE`

测试布尔值，在 WHERE 中也可直接使用布尔谓词。

示例 `SELECT (1 = 1) IS TRUE`

### Comments

`-- comment`

行注释延伸到行尾，块注释写作 /* comment */。

### Logic Operators

`predicate AND predicate`

`predicate OR predicate`

`NOT predicate`

逻辑连接按三值逻辑处理 NULL。

示例 `SELECT TRUE AND FALSE`

### NULL

`expr IS NULL`

NULL 表示未知或缺失，使用 IS NULL 或 IS NOT NULL 判断。

示例 `SELECT NULL IS NULL`

### Object Identifier

`` `catalog`.`database`.`table` ``

反引号隔开名称的每一级。需要引用保留字或特殊字符时也应分别包住每一级。

### Operator Precedence

`(expr)`

乘除先于加减，AND 先于 OR，混合条件可用括号明确结合顺序。

示例 `SELECT (2 + 3) * 4`

### Reserved Keywords

`` `order` ``

字段名与保留字冲突时用反引号引用。

### Variables

`@@variable_name`

读取会话可见的系统变量，可用于解释当前 SQL 行为。

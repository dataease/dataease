# Amazon Redshift 日期和数值格式、二进制运算与节点限制

> 选择格式掩码、日期部件或诊断 leader node 限制时读。

### 日期时间格式

`TO_CHAR(ts, 'YYYY-MM-DD')`

TO_CHAR 返回文本。分组和排序时优先保留原时间类型。

### 数值格式

`TO_CHAR(amount, '999990.00')`

0 要求显示该位置，9 表示可选数位。结果是展示字符串。

### Teradata 数值格式

`TEXT_TO_NUMERIC_ALT(text [, format] [, precision] [, scale])`

按相应格式读取文本并返回数值，用于兼容 Teradata 输入。

### 日期部件

`DATE_PART(month, ts)`

`EXTRACT(month FROM ts)`

月份 1 到 12 不能单独作为跨年分组键。日期部件缩写的含义与具体函数相关。

### 数值运算符

`a + b`

`a - b`

`a * b`

`a / b`

`a % b`

整数除法、溢出和精度由操作数类型决定，财务计算显式指定 DECIMAL。

### VARBYTE 运算符

`FROM_HEX('ab') || FROM_HEX('cd')`

VARBYTE 可以比较、拼接并进行支持的位运算。参与运算的字节表示应使用相同编码。

### leader node 执行范围

`SELECT CURRENT_SCHEMA`

部分系统查询只能在 leader node 执行。引用用户表会分派到计算节点，须核对具体函数的部署限制。

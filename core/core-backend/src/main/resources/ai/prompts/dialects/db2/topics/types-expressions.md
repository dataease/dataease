# 类型、字面量、CASE 和运算表达式

> 需要选择日期、字符串和数值字面量、处理未定型 NULL、比较行、使用结构类型或显式转换时读。

### 常量、运算符与 SQL 类型

字符常量用单引号，嵌入单引号写两次。X'FF' 表示十六进制字节串。INTEGER、BIGINT、DECIMAL(p,s)、DECFLOAT(16/34) 适用于不同精度；REAL 和 DOUBLE 为近似数。CHAR/VARCHAR 为字符，GRAPHIC/VARGRAPHIC 为图形字符串，BINARY/VARBINARY 为二进制，CLOB、DBCLOB、BLOB 为大对象。DATE、TIME、TIMESTAMP(p) 分别表示日期、时间和带可选小数秒精度的时间戳。TRUE、FALSE、NULL 在布尔表达式中有不同含义。数值四则用 +、-、*、/，|| 拼接字符串，显式 CAST 可避免金额整数除法截断。

### CASE、CAST、XMLCAST 与行值

`CASE WHEN amount IS NULL THEN 0 ELSE amount END` 为搜索 CASE；`CASE status WHEN 'A' THEN 1 ELSE 0 END` 为简单 CASE。各分支需可推导共同类型。UNION 或 VALUES 中无法推导 NULL 的类型时先写 `CAST(NULL AS DECIMAL(12,2))`。XMLCAST 用于允许的 XML 与 SQL 类型间转换，例如 `XMLCAST(XMLQUERY('7') AS INTEGER)`。多列集合比较可写 `(a,b) IN (SELECT x,y FROM t)`，注意可空列的三值逻辑。

### 数组、结构值、引用与期间

ARRAY 构造器用于有数组类型可推断的上下文，如 `CAST(ARRAY[1,2] AS int_array)`（int_array 为已有数组类型）。a[i] 取一项；关联数组的索引类型由类型声明决定。行或结构字段用其字段引用形式；有作用域的 REF 可经 `r->field` 读取目标字段，`TREAT(value AS subtype)` 按类型层次指定子类型，`obj..method()` 需要已有且明确只读的方法。日期与持续时间可写 `order_date + 7 DAYS`；Db2 日期相减的结果是编码的日期持续时间。

数组、游标和锚定类型可出现在 SQL PL 的变量或参数声明中。以业务列为输入的计算字段通常处理标量；数组展开应放在支持相应上下文的 FROM。命名的 distinct/structured 类型与内置类型不同，转换由现有定义决定。

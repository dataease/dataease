# 布尔判断、比较、空值和分支

> 比较字段、处理 NULL、选择条件分支，或辨别运算优先级与位运算时读。

`a = b`、`<>` 或 `!=`、`<`、`<=`、`>`、`>=` 返回 1、0 或 NULL。`<=>` 对 NULL 也返回确定的相等结果，
`NULL <=> NULL` 为 1。`IS [NOT] NULL` 与 `ISNULL(x)` 判断缺失。
`IS [NOT] TRUE|FALSE|UNKNOWN` 测布尔真值。例如 `NULL IS NULL` 返回 1，`NULL IS NOT NULL` 返回
0，`0 IS NOT TRUE` 返回 1。WHERE/HAVING 只保留真。`x [NOT] BETWEEN lo AND hi` 两端都包含。
BETWEEN ... AND ... 与 NOT BETWEEN ... AND ... 例如 `3 NOT BETWEEN 1 AND 2` 得 1。
`x [NOT] IN (v,...)` 支持标量和行。没有匹配且列表含 NULL 时可能为 NULL，例如 `2 NOT IN (1,NULL)`。
`EXISTS`、`NOT EXISTS` 只检查有无子查询结果。

`AND`、`OR`、`XOR`、`NOT` 是逻辑运算。`&&`、`||`、`!` 是传统拼写，|| 受 PIPES_AS_CONCAT 影响。NULL
AND 0 为 0，NULL OR 1 为 1，其他含 NULL 的情况按三值逻辑。`+x`、`-x` 是一元符号，`+ - * / DIV % MOD`
为双目算术。`7 / 2` 为带小数的商，`7 DIV 2` 为向零截整的商，`7 % 2`、`7 MOD 2`、`MOD(7,2)` 均为 1。除零见模式专题。

`&` 按位与、`|` 按位或、`^` 按位异或、`~` 取反、`<<` 左移、`>>` 右移、`BIT_COUNT(x)` 计置位数。数值按 64
位无符号整数计算。8.0 的二进制串按条件可逐字节操作，二元串运算要等长。`SELECT 6 & 3, 6 ^ 3, BIT_COUNT(6)` 得 2、5、2。
按位运算符不能代替逻辑运算符。

括号最明确。常用优先级从高到低依次为 INTERVAL、BINARY/COLLATE、!、一元负号/位取反、^、乘除余、加减、位移、&、|、比较（含 IS、
LIKE、REGEXP、IN）、BETWEEN/CASE、NOT、AND、XOR、OR。模式会移动 NOT/|| 的位置。`=` 在比较位置判断相等，在 SET
等赋值位置语义不同。`:=` 会写入变量，分析表达式使用比较或列别名。

- `CASE x WHEN a THEN r ... [ELSE z] END` 按相等匹配。
  `CASE WHEN p THEN r ... [ELSE z] END` 返回首个真分支。缺省 ELSE 为 NULL。
  `CASE WHEN score>=60 THEN 'pass' ELSE 'retry' END` 返回文本等级。
- `IF(p,a,b)` 将 NULL 条件当假。`IFNULL(a,b)` 与 `COALESCE(a,b,...)` 返回第一个非 NULL 的值。
  后者可传多个候选。`NULLIF(a,b)` 相等时返回 NULL，否则给出 a。`amount/NULLIF(quantity,0)` 分母为零时得
  NULL。结果类型由参与分支推导。
- `GREATEST(a,b,...)`、`LEAST(a,b,...)` 取同一行的最大/最小值，任一参数 NULL 即 NULL。
  可比较数或按排序规则比较文本。`INTERVAL(x,k1,k2,...)` 统计 x 已跨过的有序升序边界数，x 为 NULL 得 −1，如
  `INTERVAL(18,10,20,30)` 得 1。它与日期的 INTERVAL 数量单位语法各自独立。

MySQL 8.0.46 · 2026-12-01。
[comparison-operators](https://dev.mysql.com/doc/refman/8.0/en/comparison-operators.html)
[logical-operators](https://dev.mysql.com/doc/refman/8.0/en/logical-operators.html)
[bit-functions](https://dev.mysql.com/doc/refman/8.0/en/bit-functions.html)
[arithmetic-functions](https://dev.mysql.com/doc/refman/8.0/en/arithmetic-functions.html)
[flow-control-functions](https://dev.mysql.com/doc/refman/8.0/en/flow-control-functions.html)
[operator-precedence](https://dev.mysql.com/doc/refman/8.0/en/operator-precedence.html)
[assignment-operators](https://dev.mysql.com/doc/refman/8.0/en/assignment-operators.html)

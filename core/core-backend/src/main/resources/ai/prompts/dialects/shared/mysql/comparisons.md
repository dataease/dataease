`a = b`、`<>` 或 `!=`、`<`、`<=`、`>`、`>=` 返回 1、0 或 NULL。普通比较遇 SQL NULL 通常返回 NULL。空值安全等号 `<=>` 对 NULL 也返回确定结果，
`NULL <=> NULL` 为 1。`IS [NOT] NULL` 与 `ISNULL(x)` 判断缺失。
`IS [NOT] TRUE|FALSE|UNKNOWN` 测布尔真值。例如 `NULL IS NULL` 返回 1，`NULL IS NOT NULL` 返回
0，`0 IS NOT TRUE` 返回 1。WHERE/HAVING 只保留真。`x BETWEEN lo AND hi` 包含两端，`NOT BETWEEN` 取反。例如 `3 NOT BETWEEN 1 AND 2` 得 1。
`x [NOT] IN (v,...)` 支持标量和行。没有匹配且列表含 NULL 时可能为 NULL，例如 `2 NOT IN (1,NULL)`。
IN 也可用子查询。`ROW(a,b)` 或 `(a,b)` 逐项比较，次序比较按字典序。
`EXISTS`、`NOT EXISTS` 只检查有无子查询结果。

`AND`、`OR`、`XOR`、`NOT` 是逻辑运算。`&&`、`||`、`!` 是传统拼写，`||` 默认为 OR，开启 PIPES_AS_CONCAT 时表示拼接。NULL
AND 0 为 0，NULL OR 1 为 1，其他含 NULL 的情况按三值逻辑。`+x`、`-x` 是一元符号，`+ - * / DIV % MOD`
为双目算术。`7 / 2` 为带小数的商，`7 DIV 2` 为向零截整的商，`7 % 2`、`7 MOD 2`、`MOD(7,2)` 均为 1。SELECT 中除零结果为 NULL，sql_mode 可影响警告。

`&` 按位与、`|` 按位或、`^` 按位异或、`~` 取反、`<<` 左移、`>>` 右移、`BIT_COUNT(x)` 计置位数。
`SELECT 6 & 3, 6 ^ 3, BIT_COUNT(6)` 得 2、5、2。按位运算符和逻辑运算符的含义不同。用括号固定混合运算的次序。
比较位置的 `=` 判断相等，用户变量赋值 `:=` 会改变会话状态。分析表达式使用比较或列别名。

`IF(0,1,2)` 将数值 0 当作假，返回 2。`COALESCE(x,...)` 可传多个候选值，返回首个非 NULL 值。
`GREATEST(a,b,...)`、`LEAST(a,b,...)` 取同一行的最大/最小值，任一参数 NULL 即 NULL。
可比较数或按排序规则比较文本。`INTERVAL(x,k1,k2,...)` 统计不大于 x 的阈值数，阈值按升序给出，x 为 NULL 得 −1，如
`INTERVAL(18,10,20,30)` 得 1。它与日期的 INTERVAL 数量单位语法各自独立。

~~~sql
SELECT NULL <=> NULL, 2 NOT IN (1,NULL), IFNULL(9 / NULLIF(0,0),0),
       INTERVAL(10,3,10,20), BIT_COUNT(7), 7 DIV 3
~~~

依次为 1、NULL、0、2、3、2。

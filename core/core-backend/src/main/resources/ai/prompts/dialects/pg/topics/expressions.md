# 表达式、类型转换与函数调用

> 需要把金额文本转成数字、处理空字符串、显式 CAST、具名参数、数组切片、行值或 COLLATE 时读。

{{shared:pg/amount}}

PostgreSQL 对非空的非法数字文本会报转换错误。

{{shared:pg/identifiers}}

无引号标识符折叠为小写。字符串内部单引号写成两个。standard_conforming_strings 为 on 时，普通字符串保留反斜杠；需要反斜杠转义用 E'...'。美元引用 `$q$...$q$` 可避免重复转义。十六进制二进制用 bytea 或 decode，位串用 B'0101'。小数、指数、带进制前缀的整数与类型化日期常量在解析时推导类型。

`CAST(value AS type)` 与 `value::type` 显式指定类型。解析重载时给 NULL、字符串及空数组加类型。函数接收位置参数或 `argname => expr`（也支持 :=），位置参数在前。默认参数可省略。VARIADIC 可展开最后的数组实参。优先级不明时加括号。`OPERATOR(pg_catalog.+)` 可限定操作符。列与表达式可以用 COLLATE 指定可用排序规则，比较与排序受排序规则和 locale 影响。

`ARRAY[2,4,6]` 生成一维整型数组，通常从 1 编号，也支持自定义下界。`(ARRAY[2,4,6])[2:3]` 得到 {4,6}。多维数组需要矩形维度。`ROW(5,'ok')` 创建行值，`(item).field` 读取复合字段。`(item).*` 展开字段。CASE 支持按值或按条件分支。NULLIF 把指定哨兵值变成空值，COALESCE 取首个非空。普通比较和运算可传播 NULL，IS DISTINCT FROM 提供不返回 NULL 的比较。

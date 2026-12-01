# 表达式、类型转换与函数调用

> 需要 ::、CAST、具名参数、数组切片、行值、字符串字面量、NULL 或 COLLATE 时读。

无引号标识符折叠为小写。双引号保留大小写，内嵌双引号写成两个。字符串用单引号，内部单引号写成两个。基线 standard_conforming_strings=on。需要反斜杠转义用 E'...'。美元引用 `$q$...$q$` 可避免重复转义。十六进制二进制用 bytea 或 decode，位串用 B'0101'。小数、指数、带进制前缀的整数与类型化日期常量在解析时推导类型。

`CAST(value AS type)` 与 `value::type` 显式指定类型。解析重载时给 NULL、字符串及空数组加类型。函数接收位置参数或 `argname => expr`（也支持 :=），位置参数在前。默认参数可省略。VARIADIC 可展开最后的数组实参。优先级不明时加括号。`OPERATOR(pg_catalog.+)` 可限定操作符。列与表达式可以用 COLLATE 指定可用排序规则，比较与排序受排序规则和 locale 影响。

`ARRAY[2,4,6]` 生成一维整型数组，通常从 1 编号，也支持自定义下界。`(ARRAY[2,4,6])[2:3]` 得到 {4,6}。多维数组需要矩形维度。`ROW(5,'ok')` 创建行值，`(item).field` 读取复合字段。`(item).*` 展开字段。CASE 支持按值或按条件分支。NULLIF 把指定哨兵值变成空值，COALESCE 取首个非空。普通比较和运算可传播 NULL，IS DISTINCT FROM 提供不返回 NULL 的比较。

PostgreSQL 17.12，2026-12-01 核对。[语法与字面量](https://www.postgresql.org/docs/17/sql-syntax-lexical.html) · [表达式](https://www.postgresql.org/docs/17/sql-expressions.html) · [参数](https://www.postgresql.org/docs/17/sql-syntax-calling-funcs.html) · [排序规则](https://www.postgresql.org/docs/17/collation.html)

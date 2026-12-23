# 条件表达式、运算符与空值

> CASE、NULL 安全比较、算术溢出、位运算、LIKE 模式或集合筛选时读。

CASE 可按值或 WHEN 谓词选出结果，返回分支的最高优先级类型。COALESCE 返回第一个非 NULL，子查询参数可能重复求值。ISNULL 的结果通常沿用第一个参数的类型和长度。NULLIF(a,b) 在相等时产生 NULL。条件用 AND、OR、NOT。NULL 的普通比较会产生 UNKNOWN，WHERE 只接纳 TRUE。
比较运算符包括 =、<>、!=、>、<、>=、<=、!<、!>。2022 的 IS [NOT] DISTINCT FROM 在输入含 NULL 时仍有确定真值。BETWEEN 包含两端。IN、比较 ANY/SOME/ALL 支持子查询。LIKE 的 % 任意串、_ 单字符、[a-c] 范围、[^a] 排除，可用 ESCAPE 引入转义符。比较受排序规则影响。
算术 +、-、*、/、% 中整数除法截断。较高精度金额先转换再除，用 NULLIF 防止分母为零。+ 也可连接文本。位运算用 &、|、^、~。2022 有 <<、>>。一元 +、-、~ 在复杂表达式中用括号标明意图。

    SELECT CAST(7 AS decimal(12,2)) / NULLIF(x.n,0) AS ratio,
           CASE WHEN x.n IS DISTINCT FROM 0 THEN N'不同' ELSE N'相同' END AS flag
    FROM (VALUES (0),(2)) AS x(n)

两行的 ratio 分别为 NULL、3.5。

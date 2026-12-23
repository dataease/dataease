# 查询表达式与运算符 · In Predicate Right Hand Side 至 Data Type or Domain

> 使用 IN、匹配通配符或正则表达式时读。In Predicate Right Hand Side、Like Predicate Right Hand Side、Regexp Predicate Right Hand Side、Nulls Distinct、Csv Options、Data Type or Domain。

## In Predicate Right Hand Side

`[ NOT ] IN ( { query | expression [,...] } )`

与值列表或子查询比较，无匹配但候选含 NULL 时可得 UNKNOWN。

示例 `4 NOT IN (1,NULL)`。本例返回 `BOOLEAN`，`NULL`。

## Like Predicate Right Hand Side

`[ NOT ] { LIKE | { ILIKE } } operand [ ESCAPE string ]`

LIKE 中 % 匹配任意串、下划线匹配单字符，用 ESCAPE 指定转义符。ILIKE 忽略大小写。

示例 `'Abc' ILIKE 'a%'`。本例返回 `BOOLEAN`，`TRUE`。

## Regexp Predicate Right Hand Side

`{ [ NOT ] REGEXP operand }`

检查正则是否匹配文本片段。 运算符 ~ 和 !~ 分别匹配与反向匹配，~*、!~* 忽略大小写。例如，`'AbC' ~* '^ab'` 返回 TRUE。

示例 `'ab42' REGEXP '[0-9]+'`。本例返回 `BOOLEAN`，`TRUE`。

## Nulls Distinct

`NULLS { DISTINCT | NOT DISTINCT | { ALL DISTINCT } }`

在唯一性测试中指定是否把 NULL 当作重复值，也可按多列全部为空的情况处理。

示例 `UNIQUE NULLS NOT DISTINCT (VALUES (1),(NULL),(NULL))`。本例返回 `BOOLEAN`，`FALSE`。

## Csv Options

`charsetString [, fieldSepString [, fieldDelimString [, escString [, nullString]]]] | optionString`

CSV 外部文件读取需要数据库管理员权限与批准的输入文件。 CSVREAD 接受选项串，可设 charset、fieldSeparator、fieldDelimiter、escape、nullString 等。显式列名表示文件没有表头。示例结果为 id、amount 两个文本列。 条件示例 `SELECT * FROM CSVREAD('orders.csv','id,amount','charset=UTF-8 fieldSeparator=,')`。

## Data Type or Domain

`dataType | [schemaName.]domainName`

CAST 目标既可用内置类型，也可为已声明的模式限定域名，域约束仍然生效。

示例 `CAST(12 AS DECIMAL(5,2))`。本例返回 `DECIMAL`，`12.00`。

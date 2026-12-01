# Conditional expressions · CASE conditional expression 至 NVL2

> 在 Amazon Redshift 查 Conditional expressions 的参数、写法或返回结果时读。

### CASE conditional expression

`CASE expression WHEN value THEN result [WHEN...] [ELSE result ] END`

示例 `SELECT venuecity, case venuecity when 'New York City' then 'Big Apple' else 'other' end from venue order by venueid desc`

### DECODE

`DECODE ( expression , search , result [, search , result ]... [ , default ] )`

示例 `SELECT decode(caldate, '2008-06-01', 'June 1st, 2008') from datetable where month='JUN' order by caldate`

### GREATEST and LEAST functions

`GREATEST (value [, ...]) LEAST (value [, ...])`

示例 `SELECT firstname, lastname, greatest(firstname,lastname) from users where userid < 10 order by 3`

### NULLIF

`NULLIF ( expression1 , expression2 )`

示例 `SELECT NULLIF('first', 'second')`

### NVL and COALESCE functions

`NVL( expression , expression , ... )`

示例 `SELECT NVL(NULL, 12, NULL)`

### NVL2

`NVL2 ( expression , not_null_return_value , null_return_value )`

示例 `SELECT nvl2(column1, '2345', 1234)`

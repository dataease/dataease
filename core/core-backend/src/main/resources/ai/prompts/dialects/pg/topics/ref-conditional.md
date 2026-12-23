# 条件表达式

> 按条件分支、空值补零、比较含 NULL 的最大最小值或处理零分母时读。

CASE WHEN 或 CASE expr WHEN 的各结果分支须能归并为同一类型，缺省 ELSE 为 NULL。例如 `CASE WHEN qty IS NULL THEN '未知' WHEN qty=0 THEN '零' ELSE '有货' END`。

{{shared:pg/nulls-ratio}}

## case

- `CASE WHEN condition THEN result
  [WHEN ...]
  [ELSE result]
  END`
- `CASE expression
  WHEN value THEN result
  [WHEN ...]
  [ELSE result]
  END`

例如 `SELECT CASE WHEN 5>3 THEN 'high' ELSE 'low' END`。结果为 high。

## coalesce

所有输入须能归并为同一类型。

- `COALESCE(value [, ...])`

例如 `coalesce(NULL,0,3)`。该样例得到 `0`。

## greatest

取一组可比较值中最大或最小值。忽略 NULL，全部为空时返回 NULL。

- `GREATEST(value [, ...])`

例如 `greatest(3,NULL,7)`。该样例得到 `7`。

## least

取一组可比较值中最大或最小值。忽略 NULL，全部为空时返回 NULL。

- `LEAST(value [, ...])`

例如 `least(3,NULL,7)`。该样例得到 `3`。

## nullif

两值相等时返回 NULL，否则取第一个值在等号比较中解析到的类型。例如 `NULLIF(1,2.2)` 得 numeric 类型的 1。
PostgreSQL 区分空字符串和 SQL NULL；先用 `NULLIF(city,'')` 再用 COALESCE 填入缺省城市，才会同时处理两者。

- `NULLIF(value1, value2)`

例如 `nullif(0,0)`。

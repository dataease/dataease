# 排名、前后行与有序分位

> 名次并列、等人数分桶、排名比例、分位数或前后行比对。

```sql
SELECT id, v, RANK() OVER (ORDER BY v DESC) AS r, DENSE_RANK() OVER (ORDER BY v DESC) AS dr FROM (VALUES (1,9),(2,9),(3,4)) AS s(id,v) ORDER BY id
```

第三行 r 为 3，dr 为 2。ROW_NUMBER 需要唯一的排序键才稳定。

## CUME_DIST

`CUME_DIST( ) OVER ( [ partition_by_clause ] order_by_clause )`

均返回 float(53)。PERCENT_RANK 按 (rank-1)/(行数-1)，单行分区为 0。CUME_DIST 是截至当前并列值的累计行数占比。

## DENSE_RANK

`DENSE_RANK ( ) OVER ( [ <partition_by_clause> ] < order_by_clause > )`

ROW_NUMBER 逐行编号，RANK 并列后跳号，DENSE_RANK 连号，NTILE 按排序行数分桶。这四项返回 bigint。

## FIRST_VALUE

`FIRST_VALUE ( [ scalar_expression ] ) [ IGNORE NULLS | RESPECT NULLS ] OVER ( [ partition_by_clause ] order_by_clause [ rows_range_clause ] )`

结果沿用标量参数类型。LAG/LEAD 可指定行偏移与越界默认值。FIRST_VALUE/LAST_VALUE 在当前窗口框架内取值。

## LAG

`LAG (scalar_expression [ , offset ] [ , default ] ) [ IGNORE NULLS | RESPECT NULLS ] OVER ( [ partition_by_clause ] order_by_clause )`

结果沿用标量参数类型。LAG/LEAD 可指定行偏移与越界默认值。FIRST_VALUE/LAST_VALUE 在当前窗口框架内取值。

## LAST_VALUE

`LAST_VALUE ( [ scalar_expression ] ) [ IGNORE NULLS | RESPECT NULLS ] OVER ( [ partition_by_clause ] order_by_clause [ rows_range_clause ] )`

结果沿用标量参数类型。LAG/LEAD 可指定行偏移与越界默认值。FIRST_VALUE/LAST_VALUE 在当前窗口框架内取值。

## LEAD

`LEAD ( scalar_expression [ , offset ] [ , default ] ) [ IGNORE NULLS | RESPECT NULLS ] OVER ( [ partition_by_clause ] order_by_clause )`

结果沿用标量参数类型。LAG/LEAD 可指定行偏移与越界默认值。FIRST_VALUE/LAST_VALUE 在当前窗口框架内取值。

## NTILE

`NTILE (integer_expression) OVER ( [ <partition_by_clause> ] <order_by_clause> )`

ROW_NUMBER 逐行编号，RANK 并列后跳号，DENSE_RANK 连号，NTILE 按排序行数分桶。这四项返回 bigint。

## PERCENT_RANK

`PERCENT_RANK( ) OVER ( [ partition_by_clause ] order_by_clause )`

均返回 float(53)。PERCENT_RANK 按 (rank-1)/(行数-1)，单行分区为 0。CUME_DIST 是截至当前并列值的累计行数占比。

## PERCENTILE_CONT

`PERCENTILE_CONT(numeric_literal) WITHIN GROUP (ORDER BY expr [ASC | DESC]) OVER ([PARTITION BY expr_list])`

0 至 1 的常量指定分位，WITHIN GROUP 只允许一个排序表达式。OVER 可分区。CONT 插值返回 float(53)，DISC 返回实有排序值。

## PERCENTILE_DISC

`PERCENTILE_DISC ( numeric_literal ) WITHIN GROUP ( ORDER BY order_by_expression [ ASC | DESC ] ) OVER ( [ <partition_by_clause> ] )`

0 至 1 的常量指定分位，WITHIN GROUP 只允许一个排序表达式。OVER 可分区。CONT 插值返回 float(53)，DISC 返回实有排序值。

## RANK

`RANK ( ) OVER ( [ partition_by_clause ] order_by_clause )`

ROW_NUMBER 逐行编号，RANK 并列后跳号，DENSE_RANK 连号，NTILE 按排序行数分桶。这四项返回 bigint。

## ROW_NUMBER

`ROW_NUMBER ( ) OVER ( [ PARTITION BY value_expression , ... [ n ] ] order_by_clause )`

ROW_NUMBER 逐行编号，RANK 并列后跳号，DENSE_RANK 连号，NTILE 按排序行数分桶。这四项返回 bigint。

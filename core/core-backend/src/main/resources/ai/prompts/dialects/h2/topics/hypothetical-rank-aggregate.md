# 假设排名 · RANK aggregate 至 CUME_DIST aggregate

> 需要假设排名的签名、输入条件或返回值时读。RANK aggregate、DENSE_RANK aggregate、PERCENT_RANK aggregate、CUME_DIST aggregate。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## RANK aggregate

`RANK(value [,...]) withinGroupSpecification [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

假设将参数加入排序组时，给出该值的带跳号排名。

示例 `SELECT RANK(2) WITHIN GROUP (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BIGINT`，`2`。

## DENSE_RANK aggregate

`DENSE_RANK(value [,...]) withinGroupSpecification [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

假设将参数加入排序组时，给出该值的无跳号排名。

示例 `SELECT DENSE_RANK(2) WITHIN GROUP (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BIGINT`，`2`。

## PERCENT_RANK aggregate

`PERCENT_RANK(value [,...]) withinGroupSpecification [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

假设将参数加入排序组时，给出该值的相对排名。

示例 `SELECT PERCENT_RANK(2) WITHIN GROUP (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`0.3333333333333333`。

## CUME_DIST aggregate

`CUME_DIST(value [,...]) withinGroupSpecification [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

假设将参数加入排序组时，给出该值的累计分布比例。

示例 `SELECT CUME_DIST(2) WITHIN GROUP (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`0.75`。

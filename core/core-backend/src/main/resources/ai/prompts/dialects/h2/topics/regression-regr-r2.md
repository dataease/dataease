# 成对统计与回归 · REGR_R2 至 REGR_SXY

> 需要成对统计与回归的签名、输入条件或返回值时读。REGR_R2、REGR_AVGX、REGR_AVGY、REGR_SXX、REGR_SYY、REGR_SXY。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## REGR_R2

`REGR_R2(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求决定系数。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT REGR_R2(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`1.0`。

## REGR_AVGX

`REGR_AVGX(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求自变量均值。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT REGR_AVGX(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`2.0`。

## REGR_AVGY

`REGR_AVGY(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求因变量均值。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT REGR_AVGY(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`7.0`。

## REGR_SXX

`REGR_SXX(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求自变量的离均差平方和。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT REGR_SXX(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`2.0`。

## REGR_SYY

`REGR_SYY(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求因变量的离均差平方和。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT REGR_SYY(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`18.0`。

## REGR_SXY

`REGR_SXY(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求两变量的离均差乘积和。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT REGR_SXY(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`6.0`。

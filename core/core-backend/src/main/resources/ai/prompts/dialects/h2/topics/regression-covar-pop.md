# 成对统计与回归 · COVAR_POP 至 REGR_COUNT

> 需要成对统计与回归的签名、输入条件或返回值时读。COVAR_POP、COVAR_SAMP、CORR、REGR_SLOPE、REGR_INTERCEPT、REGR_COUNT。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## COVAR_POP

`COVAR_POP(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求总体协方差。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT COVAR_POP(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`2.0`。

## COVAR_SAMP

`COVAR_SAMP(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求样本协方差。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT COVAR_SAMP(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`3.0`。

## CORR

`CORR(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求皮尔逊相关系数。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT CORR(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`1.0`。

## REGR_SLOPE

`REGR_SLOPE(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求最小二乘回归斜率。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT REGR_SLOPE(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`3.0`。

## REGR_INTERCEPT

`REGR_INTERCEPT(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求回归截距。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT REGR_INTERCEPT(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`1.0`。

## REGR_COUNT

`REGR_COUNT(dependentExpression, independentExpression) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

求有效配对数量。第一个参数为因变量，第二个为自变量，一端为 NULL 的配对排除。

示例 `SELECT REGR_COUNT(y,x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BIGINT`，`3`。

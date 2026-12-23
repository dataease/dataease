# Impala 方差、相关性与回归

> 在 Apache Impala 4.5.0 计算方差、标准差、协方差、线性回归或相关系数时读。

## STDDEV / STDDEV_SAMP

样本标准差，忽略空值。

`(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` → `DOUBLE`

示例 `STDDEV(amount)`

## STDDEV_POP

总体标准差，忽略空值。

`(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` → `DOUBLE`

示例 `STDDEV_POP(amount)`

## VARIANCE / VARIANCE_SAMP / VAR_SAMP

样本方差，忽略空值。

`(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` → `DOUBLE`

示例 `VARIANCE(amount)`

## VARIANCE_POP / VAR_POP

总体方差，忽略空值。

`(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` → `DOUBLE`

示例 `VARIANCE_POP(amount)`

## CORR

求成对非空输入的 Pearson 相关系数。

`(DOUBLE, DOUBLE)` / `(TIMESTAMP, TIMESTAMP)` → `DOUBLE`

示例 `CORR(amount, units)`

## REGR_COUNT

回归中的有效 (y,x) 对数。

`(DOUBLE, DOUBLE)` / `(TIMESTAMP, TIMESTAMP)` → `BIGINT`

示例 `REGR_COUNT(amount, units)`

## REGR_SLOPE

对成对非空的因变量 y 和自变量 x 求线性回归斜率。

`(DOUBLE, DOUBLE)` / `(TIMESTAMP, TIMESTAMP)` → `DOUBLE`

示例 `REGR_SLOPE(amount, units)`

## REGR_R2

返回 y 对 x 回归的决定系数。

`(DOUBLE, DOUBLE)` / `(TIMESTAMP, TIMESTAMP)` → `DOUBLE`

示例 `REGR_R2(amount, units)`

## REGR_INTERCEPT

返回 y 对 x 的回归截距。

`(DOUBLE, DOUBLE)` / `(TIMESTAMP, TIMESTAMP)` → `DOUBLE`

示例 `REGR_INTERCEPT(amount, units)`

## COVAR_SAMP

样本协方差。

`(DOUBLE, DOUBLE)` / `(TIMESTAMP, TIMESTAMP)` → `DOUBLE`

示例 `COVAR_SAMP(amount, units)`

## COVAR_POP

总体协方差。

`(DOUBLE, DOUBLE)` / `(TIMESTAMP, TIMESTAMP)` → `DOUBLE`

示例 `COVAR_POP(amount, units)`

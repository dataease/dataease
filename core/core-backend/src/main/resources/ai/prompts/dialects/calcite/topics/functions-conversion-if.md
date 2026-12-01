# 类型转换、条件与上下文（IF 至 TRY_CAST）

> 转换类型、选择空值替代、比较行内多个值或取当前上下文；IF、IFNULL、LEAST、NULLIF、NVL、SAFE_CAST、SESSION_USER、SYSTEM_USER、TRY_CAST时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## IF

按布尔条件选择相应分支的值。

形式：`IF(condition, value1, value2)`。

实测 `IF(TRUE, 2, 2)` → `2`（INTEGER）。

## IFNULL

从左到右选第一个非空表达式。

形式：`IFNULL(value1, value2)`。

实测 `IFNULL(2, 2)` → `2`（INTEGER）。

## LEAST

比较同一行的候选值，取最小值，返回其公共类型。

形式：`LEAST(expr [, expr]* )`。

实测 `LEAST(2, 2)` → `2`（INTEGER）。

## NULLIF

两参数相等时返回 NULL，否则保留第一个值。

形式：`NULLIF(value, value)`。

实测 `NULLIF(2,2)` → `NULL`（INTEGER）。

## NVL

从左到右选第一个非空表达式。

形式：`NVL(value1, value2)`。

实测 `NVL(2, 2)` → `2`（INTEGER）。

## SAFE_CAST

尝试转换，适用的转换错误返回 NULL。

形式：`SAFE_CAST(value AS type)`。

实测 `SAFE_CAST('x' AS INTEGER)` → `NULL`（INTEGER）。

## SESSION_USER

返回会话身份文本。

形式：`SESSION_USER`。

实测 `SESSION_USER` → `随求值时刻、身份或会话而变`（VARCHAR）。

## SYSTEM_USER

返回宿主识别的系统身份文本，显示依执行环境而变。

形式：`SYSTEM_USER`。

实测 `SYSTEM_USER` → `随求值时刻、身份或会话而变`（VARCHAR）。

## TRY_CAST

尝试转换，适用的转换错误返回 NULL。

形式：`TRY_CAST(value AS type)`。

实测 `TRY_CAST('x' AS INTEGER)` → `NULL`（INTEGER）。

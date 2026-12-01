# 类型转换、条件与上下文（CAST 至 GREATEST）

> 转换类型、选择空值替代、比较行内多个值或取当前上下文；CAST、COALESCE、CURRENT_CATALOG、CURRENT_PATH、CURRENT_ROLE、CURRENT_SCHEMA、CURRENT_USER、DECODE、GREATEST时读。

DataEase Calcite 1.35.40-de，JAVA 词法，fun=all，2026-12-01 核对。
[Apache Calcite 1.35.0 SQL 参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#operators-and-functions)

## CAST

使用 CAST(value AS type)，目标类型决定返回类型；不合法的转换会失败。

形式：`CAST(value AS type)`。

实测 `CAST('2' AS INTEGER)` → `2`（INTEGER）。

实测 `CAST('2' AS BIGINT)` → `2`（BIGINT）。

## COALESCE

从左到右选第一个非空表达式。

形式：`COALESCE(value, value [, value]*)`。

实测 `COALESCE(2, 2)` → `2`（INTEGER）。

## CURRENT_CATALOG

返回当前目录名称；会话未设置目录时可为空字符串。

形式：`CURRENT_CATALOG`。

实测 `CURRENT_CATALOG` → `随求值时刻、身份或会话而变`（VARCHAR）。

## CURRENT_PATH

返回当前例程和类型的查找路径文本。

形式：`CURRENT_PATH`。

实测 `CURRENT_PATH` → `随求值时刻、身份或会话而变`（VARCHAR）。

## CURRENT_ROLE

返回当前会话的活动角色文本。

形式：`CURRENT_ROLE`。

实测 `CURRENT_ROLE` → `随求值时刻、身份或会话而变`（VARCHAR）。

## CURRENT_SCHEMA

读取当前模式名，结果是文本。

形式：`CURRENT_SCHEMA`。

已校验 `CURRENT_SCHEMA` 的类型为 `VARCHAR(2000)`。当前本地常量计划未能执行；用于实际源时需核对适配器能力。

## CURRENT_USER

返回当前 SQL 执行上下文的身份文本。

形式：`CURRENT_USER`。

实测 `CURRENT_USER` → `随求值时刻、身份或会话而变`（VARCHAR）。

## DECODE

比较表达式与候选值，返回首次匹配结果或缺省值。

形式：`DECODE(value, value1, result1 [, valueN, resultN]* [, default])`。

实测 `DECODE(2,1,'no',2,'yes','other')` → `yes`（CHAR）。

## GREATEST

比较同一行的候选值，取最大值，返回其公共类型。

形式：`GREATEST(expr [, expr]*)`。

实测 `GREATEST(2, 2)` → `2`（INTEGER）。

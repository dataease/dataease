# 系统元数据与数列 · Information Schema 至 Range Table

> 需要系统元数据与数列的签名、输入条件或返回值时读。Information Schema、Range Table。

## Information Schema

`INFORMATION_SCHEMA`

按可见对象获取关系元数据。TABLES、COLUMNS、ROUTINES 和 PARAMETERS 的布局以当前 H2 2.x 为准。

示例 `SELECT TABLE_NAME FROM INFORMATION_SCHEMA.TABLES WHERE TABLE_NAME='sample'`。本例返回 `VARCHAR_IGNORECASE`，`sample`。

## Range Table

`SYSTEM_RANGE(start, end [, step])`

按整数步长从起点生成到终点以内的行，默认步长为一。负步长用于倒序，步长不能为零。

示例 `SELECT X FROM SYSTEM_RANGE(2,6,2) ORDER BY X`。本例返回 `BIGINT`，`2 / 4 / 6`。

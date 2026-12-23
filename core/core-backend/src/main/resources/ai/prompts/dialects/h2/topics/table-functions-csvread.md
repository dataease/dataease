# 行集与数组展开 · CSVREAD 至 UNNEST

> 把数组按行展开、生成列或核对外部 CSV 条件时读。CSVREAD、LINK_SCHEMA、TABLE、UNNEST。

## CSVREAD

`CSVREAD(fileNameString [, columnsString [, csvOptions ] ] )`

将外部 CSV 作为表读取，需要额外文件访问权限。使用已获授权并导入的数据表。 返回行集，列名参数为空时取文件第一行。 条件示例 `SELECT * FROM CSVREAD('orders.csv',NULL,'charset=UTF-8')`。

## LINK_SCHEMA

创建指向外部数据库的链接表，涉及凭据及模式变更。 此项仅用于辨认边界，助手查询使用授权的业务列。

## TABLE

`{ TABLE | TABLE_DISTINCT } ( { name dataTypeOrDomain = {array|rowValueExpression} } [,...] )`

把每个具名数组映射为表列，数组中的位置对应输出行。TABLE_DISTINCT 去重。

示例 `SELECT * FROM TABLE(n INT=ARRAY[7,8])`。本例返回 `INTEGER`，`7 / 8`。

## UNNEST

`UNNEST(arrayExpression, [,...]) [WITH ORDINALITY]`

将数组展开为行，可附加从一开始的序号。多个数组按位置对齐，短数组以 NULL 补足。

示例 `SELECT * FROM UNNEST(ARRAY[7,8]) WITH ORDINALITY`。本例返回 `INTEGER, INTEGER`，`7, 1 / 8, 2`。

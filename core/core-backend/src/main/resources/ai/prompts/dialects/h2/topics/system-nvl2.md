# 空值、数组、会话或元数据 · NVL2 至 TRANSACTION_ID

> 按空值选择分支、检查只读状态或会话号时读。NVL2、READONLY、ROWNUM、SESSION_ID、SET、TRANSACTION_ID。

## NVL2

`NVL2(testValue, aValue, bValue)`

首参有值时取第二参，否则取第三参。

示例 `NVL2(NULL,'present','missing')`。本例返回 `CHARACTER VARYING`，`missing`。

## READONLY

`READONLY()`

返回数据库只读状态。

示例 `READONLY()`。本例返回 `BOOLEAN`，取决于打开方式。

## ROWNUM

`ROWNUM()`

返回当前查询阶段的行序号，从一起算。需要排序后的名次时使用 ROW_NUMBER() OVER (ORDER BY ...)。

示例 `ROWNUM()`。本例返回 `BIGINT`，`1`。

## SESSION_ID

`SESSION_ID()`

读取当前连接在库内的数字标识。

示例 `SESSION_ID()`。本例返回 `INTEGER`，连接编号。

## SET

为会话变量赋值，改变随后的会话可见状态。 此项仅用于辨认边界，助手查询使用授权的业务列。

## TRANSACTION_ID

`TRANSACTION_ID()`

读取未提交写事务的 ID，当前没有这类事务时返回 NULL。

示例 `TRANSACTION_ID()`。本例返回 `CHARACTER VARYING`，`NULL`。

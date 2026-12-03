# 日期时间与格式化 · ISO_WEEK 至 SYSTIMESTAMP

> 查询 ISO 周或区别日历年与周年时读。ISO_WEEK、YEAR、ISO_YEAR、TODAY、SYSDATE、SYSTIMESTAMP。

## ISO_WEEK

`ISO_WEEK(dateAndTime)`

返回 ISO 周数，使用 ISO_YEAR 区分跨年同周。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `ISO_WEEK(DATE '2021-01-01')`。本例返回 `INTEGER`，`53`。

## YEAR

`YEAR({dateAndTime|interval})`

提取日历年份或区间年分量。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `YEAR(DATE '2024-02-29')`。本例返回 `INTEGER`，`2024`。

## ISO_YEAR

`ISO_YEAR(dateAndTime)`

返回 ISO 周所属年份。周四所在的日历年为该周年。 该兼容函数已弃用，新查询可用 EXTRACT 取对应字段。

示例 `ISO_YEAR(DATE '2021-01-01')`。本例返回 `INTEGER`，`2020`。

## TODAY

`TODAY()` 仅适用于 LEGACY、HSQLDB 模式。桌面 MySQL 模式选择 CURRENT_DATE、LOCALTIMESTAMP 或 CURRENT_TIMESTAMP，对应日期、本地日期时间或带偏移日期时间。

## SYSDATE

`SYSDATE()` 仅适用于 LEGACY、HSQLDB、Oracle 模式。桌面 MySQL 模式选择 CURRENT_DATE、LOCALTIMESTAMP 或 CURRENT_TIMESTAMP，对应日期、本地日期时间或带偏移日期时间。

## SYSTIMESTAMP

`SYSTIMESTAMP([precision])` 仅适用于 LEGACY、Oracle 模式。桌面 MySQL 模式选择 CURRENT_DATE、LOCALTIMESTAMP 或 CURRENT_TIMESTAMP，对应日期、本地日期时间或带偏移日期时间。

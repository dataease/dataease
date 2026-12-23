# 区间类型与精度 · INTERVAL YEAR Type 至 INTERVAL SECOND Type

> 需要区间类型与精度的签名、输入条件或返回值时读。INTERVAL YEAR Type、INTERVAL MONTH Type、INTERVAL DAY Type、INTERVAL HOUR Type、INTERVAL MINUTE Type、INTERVAL SECOND Type。

## INTERVAL YEAR Type

`INTERVAL YEAR [ ( precisionInt ) ]`

按年/月记录日历跨度。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '2' YEAR AS INTERVAL YEAR)`。本例返回 `INTERVAL YEAR`，`INTERVAL '2' YEAR`。

## INTERVAL MONTH Type

`INTERVAL MONTH [ ( precisionInt ) ]`

按年/月记录日历跨度。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '3' MONTH AS INTERVAL MONTH)`。本例的值为 `INTERVAL MONTH`，`INTERVAL '3' MONTH`。

## INTERVAL DAY Type

`INTERVAL DAY [ ( precisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '4' DAY AS INTERVAL DAY)`。本例返回 `INTERVAL DAY`，`INTERVAL '4' DAY`。

## INTERVAL HOUR Type

`INTERVAL HOUR [ ( precisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '5' HOUR AS INTERVAL HOUR)`。本例返回 `INTERVAL HOUR`，`INTERVAL '5' HOUR`。

## INTERVAL MINUTE Type

`INTERVAL MINUTE [ ( precisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '6' MINUTE AS INTERVAL MINUTE)`。本例返回 `INTERVAL MINUTE`，`INTERVAL '6' MINUTE`。

## INTERVAL SECOND Type

`INTERVAL SECOND [ ( precisionInt [, fractionalPrecisionInt ] ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '7.125' SECOND AS INTERVAL SECOND)`。本例返回 `INTERVAL SECOND`，`INTERVAL '7.125' SECOND`。

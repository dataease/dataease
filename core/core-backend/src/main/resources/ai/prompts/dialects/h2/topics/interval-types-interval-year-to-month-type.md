# 区间类型与精度 · INTERVAL YEAR TO MONTH Type 至 INTERVAL HOUR TO SECOND Type

> 需要区间类型与精度的签名、输入条件或返回值时读。INTERVAL YEAR TO MONTH Type、INTERVAL DAY TO HOUR Type、INTERVAL DAY TO MINUTE Type、INTERVAL DAY TO SECOND Type、INTERVAL HOUR TO MINUTE Type、INTERVAL HOUR TO SECOND Type。

## INTERVAL YEAR TO MONTH Type

`INTERVAL YEAR [ ( precisionInt ) ] TO MONTH`

按年/月记录日历跨度。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '2-3' YEAR TO MONTH AS INTERVAL YEAR TO MONTH)`。本例返回 `INTERVAL YEAR TO MONTH`，`INTERVAL '2-3' YEAR TO MONTH`。

## INTERVAL DAY TO HOUR Type

`INTERVAL DAY [ ( precisionInt ) ] TO HOUR`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '2 03' DAY TO HOUR AS INTERVAL DAY TO HOUR)`。本例返回 `INTERVAL DAY TO HOUR`，`INTERVAL '2 03' DAY TO HOUR`。

## INTERVAL DAY TO MINUTE Type

`INTERVAL DAY [ ( precisionInt ) ] TO MINUTE`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '2 03:04' DAY TO MINUTE AS INTERVAL DAY TO MINUTE)`。本例返回 `INTERVAL DAY TO MINUTE`，`INTERVAL '2 03:04' DAY TO MINUTE`。

## INTERVAL DAY TO SECOND Type

`INTERVAL DAY [ ( precisionInt ) ] TO SECOND [ ( fractionalPrecisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '2 03:04:05.25' DAY TO SECOND AS INTERVAL DAY TO SECOND)`。本例返回 `INTERVAL DAY TO SECOND`，`INTERVAL '2 03:04:05.25' DAY TO SECOND`。

## INTERVAL HOUR TO MINUTE Type

`INTERVAL HOUR [ ( precisionInt ) ] TO MINUTE`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '3:04' HOUR TO MINUTE AS INTERVAL HOUR TO MINUTE)`。本例返回 `INTERVAL HOUR TO MINUTE`，`INTERVAL '3:04' HOUR TO MINUTE`。

## INTERVAL HOUR TO SECOND Type

`INTERVAL HOUR [ ( precisionInt ) ] TO SECOND [ ( fractionalPrecisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '3:04:05.25' HOUR TO SECOND AS INTERVAL HOUR TO SECOND)`。本例返回 `INTERVAL HOUR TO SECOND`，`INTERVAL '3:04:05.25' HOUR TO SECOND`。

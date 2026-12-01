# 常量与字面量 · INTERVAL HOUR TO MINUTE 至 INTERVAL MINUTE TO SECOND

> 需要常量与字面量的签名、输入条件或返回值时读。INTERVAL HOUR TO MINUTE、INTERVAL HOUR TO SECOND、INTERVAL MINUTE TO SECOND。

## INTERVAL HOUR TO MINUTE

`INTERVAL [-|+] '[-|+]hh:mm' HOUR [ ( precisionInt ) ] TO MINUTE`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '3:04' HOUR TO MINUTE`。本例返回 `INTERVAL HOUR TO MINUTE`，`INTERVAL '3:04' HOUR TO MINUTE`。

## INTERVAL HOUR TO SECOND

`INTERVAL [-|+] '[-|+]hh:mm:ss[.nnnnnnnnn]' HOUR [ ( precisionInt ) ] TO SECOND [ ( fractionalPrecisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '3:04:05.25' HOUR TO SECOND`。本例返回 `INTERVAL HOUR TO SECOND`，`INTERVAL '3:04:05.25' HOUR TO SECOND`。

## INTERVAL MINUTE TO SECOND

`INTERVAL [-|+] '[-|+]mm:ss[.nnnnnnnnn]' MINUTE [ ( precisionInt ) ] TO SECOND [ ( fractionalPrecisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '4:05.25' MINUTE TO SECOND`。本例返回 `INTERVAL MINUTE TO SECOND`，`INTERVAL '4:05.25' MINUTE TO SECOND`。

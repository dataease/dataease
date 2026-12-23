# 常量与字面量 · INTERVAL MINUTE 至 INTERVAL DAY TO SECOND

> 需要常量与字面量的签名、输入条件或返回值时读。INTERVAL MINUTE、INTERVAL SECOND、INTERVAL YEAR TO MONTH、INTERVAL DAY TO HOUR、INTERVAL DAY TO MINUTE、INTERVAL DAY TO SECOND。

## INTERVAL MINUTE

`INTERVAL [-|+] '[-|+]minuteInt' MINUTE [ ( precisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '6' MINUTE`。本例返回 `INTERVAL MINUTE`，`INTERVAL '6' MINUTE`。

## INTERVAL SECOND

`INTERVAL [-|+] '[-|+]secondInt[.nnnnnnnnn]' SECOND [ ( precisionInt [, fractionalPrecisionInt ] ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '7.125' SECOND`。本例返回 `INTERVAL SECOND`，`INTERVAL '7.125' SECOND`。

## INTERVAL YEAR TO MONTH

`INTERVAL [-|+] '[-|+]yearInt-monthInt' YEAR [ ( precisionInt ) ] TO MONTH`

按年/月记录日历跨度。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '2-3' YEAR TO MONTH`。本例返回 `INTERVAL YEAR TO MONTH`，`INTERVAL '2-3' YEAR TO MONTH`。

## INTERVAL DAY TO HOUR

`INTERVAL [-|+] '[-|+]dayInt hoursInt' DAY [ ( precisionInt ) ] TO HOUR`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '2 03' DAY TO HOUR`。本例返回 `INTERVAL DAY TO HOUR`，`INTERVAL '2 03' DAY TO HOUR`。

## INTERVAL DAY TO MINUTE

`INTERVAL [-|+] '[-|+]dayInt hh:mm' DAY [ ( precisionInt ) ] TO MINUTE`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '2 03:04' DAY TO MINUTE`。本例返回 `INTERVAL DAY TO MINUTE`，`INTERVAL '2 03:04' DAY TO MINUTE`。

## INTERVAL DAY TO SECOND

`INTERVAL [-|+] '[-|+]dayInt hh:mm:ss[.nnnnnnnnn]' DAY [ ( precisionInt ) ] TO SECOND [ ( fractionalPrecisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。

示例 `INTERVAL '2 03:04:05.25' DAY TO SECOND`。本例返回 `INTERVAL DAY TO SECOND`，`INTERVAL '2 03:04:05.25' DAY TO SECOND`。

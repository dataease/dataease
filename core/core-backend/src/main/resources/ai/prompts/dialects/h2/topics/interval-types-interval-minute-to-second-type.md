# 区间类型与精度 · INTERVAL MINUTE TO SECOND Type

> 需要区间类型与精度的签名、输入条件或返回值时读。INTERVAL MINUTE TO SECOND Type。

## INTERVAL MINUTE TO SECOND Type

`INTERVAL MINUTE [ ( precisionInt ) ] TO SECOND [ ( fractionalPrecisionInt ) ]`

表示日到秒范围的时间差。首字段可有多位，次字段受单位范围约束。可指定首字段精度，末字段为秒时可指定小数位数。

示例 `CAST(INTERVAL '4:05.25' MINUTE TO SECOND AS INTERVAL MINUTE TO SECOND)`。本例返回 `INTERVAL MINUTE TO SECOND`，`INTERVAL '4:05.25' MINUTE TO SECOND`。

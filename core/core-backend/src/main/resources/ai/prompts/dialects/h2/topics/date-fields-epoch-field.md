# 日期时间字段与单位 · Epoch field

> 需要日期时间字段与单位的签名、输入条件或返回值时读。Epoch field。

## Epoch field

`EPOCH`

提取Unix秒。

示例 `EXTRACT(EPOCH FROM TIMESTAMP WITH TIME ZONE '2024-02-29 12:34:56.123456789+05:30')`。本例返回 `NUMERIC`，`1709190296.123456789`。

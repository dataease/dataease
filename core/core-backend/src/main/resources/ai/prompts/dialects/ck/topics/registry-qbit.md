# 注册表 QBit · dequantizeInt8ToBFloat16 至 quantizeBFloat16ToInt8

> 在 ClickHouse 26.11 查 注册表 QBit 的参数、写法或返回结果时读。

### dequantizeInt8ToBFloat16

`dequantizeInt8ToBFloat16(x)`

起始版本 26.7.0。参数类型 x Int8 / Array(Int8) / QBit(Int8)。返回 BFloat16, Array(BFloat16), QBit(BFloat16)。

示例 `SELECT round(toFloat32(dequantizeInt8ToBFloat16(quantizeBFloat16ToInt8(0.5::BFloat16))), 4)`

### quantizeBFloat16ToInt8

`quantizeBFloat16ToInt8(x)`

起始版本 26.7.0。参数类型 x BFloat16 / Array(BFloat16) / QBit(BFloat16)。返回 Int8, Array(Int8), QBit(Int8)。

示例 `SELECT quantizeBFloat16ToInt8(2.0::BFloat16)`

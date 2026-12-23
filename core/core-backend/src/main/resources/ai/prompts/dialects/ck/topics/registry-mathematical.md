# 注册表 Mathematical · ln 至 width_bucket

> 在 ClickHouse 26.11 查 注册表 Mathematical 的参数、写法或返回结果时读。

### ln

`ln(x)`

等价名称 log。起始版本 1.1.0。参数类型 x (U)Int* / Float* / Decimal*。返回 Float*。

示例 `SELECT log(10)`

### power

`power(x, y)`

等价名称 pow。起始版本 1.1.0。参数类型 x (U)Int8/16/32/64 / Float* / BFloat16 / Decimal*；y (U)Int8/16/32/64 / Float* / BFloat16 / Decimal*。返回 Float64。

示例 `SELECT pow(2, 3)`

### width_bucket

`width_bucket(operand, low, high, count)`

等价名称 widthBucket。起始版本 23.3.0。参数类型 operand (U)Int8/16/32/64；low (U)Int8/16/32/64；high (U)Int8/16/32/64；count UInt8/16/32/64。返回 UInt8/16/32/64。

示例 `SELECT widthBucket(10.15, -8.6, 23, 18)`

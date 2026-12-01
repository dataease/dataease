# 注册表 Encoding · decodeQuotedPrintable 至 to_hex

> 在 ClickHouse 26.11 查 注册表 Encoding 的参数、写法或返回结果时读。

### decodeQuotedPrintable

`decodeQuotedPrintable(s)`

起始版本 26.10.0。参数类型 s String。返回 String。

示例 `SELECT decodeQuotedPrintable('Caf=C3=A9 =3D 3 =E2=82=AC') AS decoded`

### encodeQuotedPrintable

`encodeQuotedPrintable(s)`

起始版本 26.10.0。参数类型 s String。返回 String。

示例 `SELECT encodeQuotedPrintable('Café = 3 €') AS encoded`

### from_hex

`from_hex(arg)`

等价名称 unhex。起始版本 1.1.0。参数类型 arg String / FixedString。返回 String。

示例 `SELECT unhex('303132'), UNHEX('4D7953514C')`

### sqid

`sqid(n1[, n2, ...])`

等价名称 sqidEncode。起始版本 24.1.0。参数类型 n1[, n2, ...] UInt8/16/32/64。返回 String。

示例 `SELECT sqidEncode(1, 2, 3, 4, 5)`

### to_hex

`to_hex(arg)`

等价名称 hex。起始版本 1.1.0。参数类型 arg String / (U)Int* / Float* / Decimal / Date / DateTime。返回 String。

示例 `SELECT hex(1)`

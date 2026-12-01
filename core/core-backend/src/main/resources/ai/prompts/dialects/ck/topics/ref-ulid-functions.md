# ulid-functions · ULIDStringToDateTime 至 generateULID

> 在 ClickHouse 查 ulid-functions 的参数、写法或返回结果时读。

### ULIDStringToDateTime

`ULIDStringToDateTime(ulid[, timezone])`

具有毫秒精度的时间戳。DateTime64(3)

示例 `SELECT ULIDStringToDateTime('01GNB2S2FGN2P93QPXDNB4EN2R')`

### generateULID

`generateULID([x])`

适用于 23.2.0 起。返回一个 ULID。FixedString(26)

示例 `SELECT generateULID()`

# embedded-dict-functions · embedded-dict-functions

> 在 ClickHouse 查 embedded-dict-functions 的参数、写法或返回结果时读。

### embedded-dict-functions

`regionToName(id\[, lang\])`

* 由 geobase 指定的对应语言中的区域名称。String。

示例 `SELECT regionToName(number::UInt32,'en') FROM numbers(0,5)`

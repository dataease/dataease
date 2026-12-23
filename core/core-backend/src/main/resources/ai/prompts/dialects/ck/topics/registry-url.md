# 注册表 URL · url_decode 至 url_extract_protocol

> 在 ClickHouse 26.11 查 注册表 URL 的参数、写法或返回结果时读。

### url_decode

`url_decode(url)`

等价名称 decodeURLFormComponent。起始版本 1.1.0。参数类型 url String。返回 String。

### url_encode

`url_encode(url)`

等价名称 encodeURLFormComponent。起始版本 22.3.0。参数类型 url String。返回 String。

### url_extract_host

`url_extract_host(url)`

等价名称 domainRFC。起始版本 22.10.0。参数类型 url String。返回 String。

示例 `SELECT url_extract_host('https://example.org/orders')`

### url_extract_protocol

`url_extract_protocol(url)`

等价名称 protocol。起始版本 1.1.0。参数类型 url String。返回 String。

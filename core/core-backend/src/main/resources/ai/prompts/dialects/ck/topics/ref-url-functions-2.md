# url-functions · port 至 topLevelDomainRFC

> 在 ClickHouse 查 url-functions 的参数、写法或返回结果时读。

### port

`port(url[, default_port])`

返回 URL 中的端口；如果 URL 中未指定端口，或发生验证错误，则返回默认端口。UInt16

### portRFC

`portRFC(url[, default_port])`

适用于 22.10.0 起。返回端口号；如果 URL 中未包含端口，或发生校验错误，则返回默认端口号。UInt16

### protocol

`protocol(url)`

返回 URL 的协议，若无法确定则返回空字符串。String

### queryString

`queryString(url)`

返回 URL 的查询字符串 (不包括开头的问号和片段部分) 。String

### queryStringAndFragment

`queryStringAndFragment(url)`

返回 URL 的查询字符串和片段标识符。String

### topLevelDomain

`topLevelDomain(url)`

如果输入字符串能被解析为 URL，则返回域名；否则返回空字符串。String

示例 `SELECT topLevelDomain('svn+ssh://www.some.svn-hosting.com:80/repo/trunk')`

### topLevelDomainRFC

`topLevelDomainRFC(url)`

如果输入字符串可以解析为 URL，则返回其域名，否则返回空字符串。String

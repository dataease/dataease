# url-functions · URLHierarchy 至 pathFull

> 在 ClickHouse 查 url-functions 的参数、写法或返回结果时读。

### URLHierarchy

`URLHierarchy(url)`

适用于 1.1.0 起。返回一个数组，包含依次递增长度、构成层级结构的 URL。Array(String)

### URLPathHierarchy

`URLPathHierarchy(url)`

适用于 1.1.0 起。返回一个由逐渐变长的 URL 路径段组成的数组，构成一个层级结构。Array(String)

### cutFragment

`cutFragment(url)`

适用于 1.1.0 起。返回去除片段标识符的 URL。String

### cutQueryString

`cutQueryString(url)`

返回移除了查询字符串的 URL。String

### cutQueryStringAndFragment

`cutQueryStringAndFragment(url)`

返回去除查询字符串和片段标识符后的 URL。String

### cutToFirstSignificantSubdomain

`cutToFirstSignificantSubdomain(url)`

适用于 1.1.0 起。返回域名中，从顶级后缀起向左直至第一个重要子域名 (含) 为止的那一部分；如果无法确定，则返回空字符串。String

### cutToFirstSignificantSubdomainCustom

`cutToFirstSignificantSubdomainCustom(url, tld_list_name)`

适用于 21.1.0 起。返回域名的一部分，该部分包含自顶级域名起直到第一个重要子域的所有子域。String

示例 `SELECT cutToFirstSignificantSubdomainCustom('bar.foo.there-is-no-such-domain', 'public_suffix_list')`

### cutToFirstSignificantSubdomainCustomRFC

`cutToFirstSignificantSubdomainCustomRFC(url, tld_list_name)`

适用于 22.10.0 起。返回域名中从顶级子域到第一个重要子域 (含) 这一部分。String

示例 `SELECT cutToFirstSignificantSubdomainCustomRFC('www.foo', 'public_suffix_list')`

### cutToFirstSignificantSubdomainCustomWithWWW

`cutToFirstSignificantSubdomainCustomWithWWW(url, tld_list_name)`

适用于 21.1.0 起。包含从最顶层子域名到第一个有意义子域名的域名部分，且不会去除 &#39;www&#39;。String

示例 `SELECT cutToFirstSignificantSubdomainCustomWithWWW('www.foo', 'public_suffix_list')`

### cutToFirstSignificantSubdomainCustomWithWWWRFC

`cutToFirstSignificantSubdomainCustomWithWWWRFC(url, tld_list_name)`

适用于 22.10.0 起。返回域名中包含顶级域及其子域、直到第一个有意义子域的部分，但不会去除 www。String

### cutToFirstSignificantSubdomainRFC

`cutToFirstSignificantSubdomainRFC(url)`

适用于 22.10.0 起。返回域名中从顶级子域到第一个重要子域的这部分 (如果可能) ，否则返回空字符串。String

### cutToFirstSignificantSubdomainWithWWW

`cutToFirstSignificantSubdomainWithWWW(url)`

适用于 20.12.0 起。返回域名中从顶级子域开始直到第一个重要子域 (含 www) 这一部分；若无法确定，则返回空字符串。String

### cutToFirstSignificantSubdomainWithWWWRFC

`cutToFirstSignificantSubdomainWithWWWRFC(url)`

适用于 22.10.0 起。返回域名中从顶级子域名开始 (在可能的情况下包含 &#39;www&#39;) ，一直到第一个重要子域名为止的部分；否则返回空字符串 String。

### cutURLParameter

`cutURLParameter(url, name)`

移除了名为 name 的 URL 参数的 URL。String

### cutWWW

`cutWWW(url)`

适用于 1.1.0 起。返回去掉域名开头 www. 的 URL。String

### decodeURLComponent

`decodeURLComponent(url)`

返回解码后的 URL。String

### decodeURLFormComponent

`decodeURLFormComponent(url)`

适用于 1.1.0 起。返回解码后的 URL。String

### domain

`domain(url)`

如果输入字符串能够解析为 URL，则返回主机名，否则返回空字符串。String

示例 `SELECT domain('svn+ssh://some.svn-hosting.com:80/repo/trunk')`

### domainRFC

`domainRFC(url)`

如果输入字符串可以解析为 URL，则返回主机名，否则返回空字符串。String

### domainWithoutWWW

`domainWithoutWWW(url)`

适用于 1.1.0 起。如果输入字符串可以解析为 URL，则返回域名 (不包含前缀 www.) ，否则返回空字符串。String

### domainWithoutWWWRFC

`domainWithoutWWWRFC(url)`

如果输入字符串可以解析为 URL，则返回域名 (不带前缀 www.) ，否则返回空字符串。String

### encodeURLComponent

`encodeURLComponent(url)`

返回编码后的 URL。String

### encodeURLFormComponent

`encodeURLFormComponent(url)`

返回编码后的 URL。String

### extractURLParameter

`extractURLParameter(url, name)`

适用于 1.1.0 起。返回指定名称的 URL 参数值。String

### extractURLParameterNames

`extractURLParameterNames(url)`

返回一个字符串数组，包含 URL 参数的名称。Array(String)

### extractURLParameters

`extractURLParameters(url)`

返回一个字符串数组，元素为与 URL 参数对应的 name=value 字符串。Array(String)

### firstSignificantSubdomain

`firstSignificantSubdomain(url)`

**示例**

### firstSignificantSubdomainCustom

`firstSignificantSubdomainCustom(url, tld_list_name)`

适用于 21.1.0 起。返回第一个有效子域名。String

### firstSignificantSubdomainCustomRFC

`firstSignificantSubdomainCustomRFC(url, tld_list_name)`

适用于 22.10.0 起。返回第一个有意义的子域名。String

### firstSignificantSubdomainRFC

`firstSignificantSubdomainRFC(url)`

适用于 22.10.0 起。**示例**

### fragment

`fragment(url)`

适用于 1.1.0 起。返回不包含开头井号 (#) 的 fragment 标识符。String

### netloc

`netloc(url)`

适用于 20.5.0 起。从给定的 URL 中提取并返回 username:password@host:port。String

### path

`path(url)`

返回去掉查询字符串后的 URL 路径部分。String

### pathFull

`pathFull(url)`

适用于 1.1.0 起。返回 URL 的路径，包括查询字符串和片段 (fragment) 。String

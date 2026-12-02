# ip functions · CUT_IPV6 至 TO_IPV6_OR_NULL

> 在 Apache Doris 3.x 查询 ip functions 的参数、写法或返回值时读。

### CUT_IPV6

`CUT_IPV6(<ipv6>, <cut_ipv6_bytes>, <cut_ipv4_bytes>)`

接受一个 IPv6 类型的地址，并以文本格式返回一个包含指定字节数的地址的字符串。

示例 `select cut_ipv6(to_ipv6('2001:0DB8:AC10:FE01:FEED:BABE:CAFE:F00D'), 10, 0)`

### IPV4_CIDR_TO_RANGE

`IPV4_CIDR_TO_RANGE(<ip_v4>, <cidr>)`

接收一个 IPv4 和一个包含 CIDR 的 Int16 值。返回一个结构体，其中包含两个 IPv4 字段分别表示子网的较低范围（min）和较高范围（max）。

示例 `SELECT ipv4_cidr_to_range(to_ipv4('192.168.5.2'), 16) as re1, ipv4_cidr_to_range(NULL, NULL) as re3`

### IPV4_NUM_TO_STRING

`IPV4_NUM_TO_STRING(<ipv4_num>)`

接受一个类型为 Int16、Int32、Int64 且大端表示的 IPv4 的地址，返回相应 IPv4 的字符串表现形式，格式为 A.B.C.D（以点分割的十进制数字）。

示例 `select ipv4_num_to_string(3232235521)`

### IPV4_STRING_TO_NUM

`IPV4_STRING_TO_NUM(<ipv4_string>)`

获取包含 IPv4 地址的字符串，格式为 A.B.C.D（点分隔的十进制数字）。返回一个 BIGINT 数字，表示相应的大端 IPv4 地址。

示例 `select ipv4_string_to_num('192.168.0.1')`

### IPV4_STRING_TO_NUM_OR_DEFAULT

`IPV4_STRING_TO_NUM_OR_DEFAULT(<ipv4_string>)`

获取包含 IPv4 地址的字符串，格式为 A.B.C.D（点分隔的十进制数字）。返回一个 BIGINT 数字，表示相应的大端 IPv4 地址。

示例 `select ipv4_string_to_num_or_default('192.168.0.1')`

### IPV4_STRING_TO_NUM_OR_NULL

`IPV4_STRING_TO_NUM_OR_NULL(<ipv4_string>)`

获取包含 IPv4 地址的字符串，格式为 A.B.C.D（点分隔的十进制数字）。返回一个 BIGINT 数字，表示相应的大端 IPv4 地址。

示例 `select ipv4_string_to_num_or_null('192.168.0.1')`

### IPV4_TO_IPV6

`IPV4_TO_IPV6(<ipv4>)`

接受一个类型为 IPv4 的地址，返回相应 IPv6 的形式。

示例 `select ipv6_num_to_string(ipv4_to_ipv6(to_ipv4('192.168.0.1')))`

### IPV6_CIDR_TO_RANGE

`IPV6_CIDR_TO_RANGE(ip_v6, cidr)`

接收一个 IPv6 和一个包含 CIDR 的 Int16 值。返回一个结构体，其中包含两个 IPv6 字段分别表示子网的较低范围（min）和较高范围（max）。

示例 `SELECT ipv6_cidr_to_range(to_ipv6('2001:0db8:0000:85a3:0000:0000:ac1f:8001'), 32), ipv6_cidr_to_range(NULL, NULL)`

### IPV6_NUM_TO_STRING

`IPV6_NUM_TO_STRING(<ipv6_num>)`

接受字符串类型的二进制格式的 IPv6 地址。以文本格式返回此地址的字符串。

示例 `select ipv6_num_to_string(unhex('2A0206B8000000000000000000000011')) as addr, ipv6_num_to_string("-23vno12i34nlfwlsj")`

### IPV6_STRING_TO_NUM

`IPV6_STRING_TO_NUM(<ipv6_string>)`

IPv6NumToString 的反向函数，它接受一个 IP 地址字符串并返回二进制格式的 IPv6 地址。

示例 `select hex(ipv6_string_to_num('1111::ffff')), hex(ipv6_string_to_num('192.168.0.1'))`

### IPV6_STRING_TO_NUM_OR_DEFAULT

`IPV6_STRING_TO_NUM_OR_DEFAULT(<ipv6_string>)`

IPv6NumToString 的反向函数，它接受一个 IP 地址字符串并返回二进制格式的 IPv6 地址。

示例 `select hex(ipv6_string_to_num_or_default('1111::ffff')) as r1,hex(ipv6_string_to_num_or_default('192.168.0.1')) as r2, hex(ipv6_string_to_num_or_default('notaaddress')) as r3`

### IPV6_STRING_TO_NUM_OR_NULL

`IPV6_STRING_TO_NUM_OR_NULL(<ipv6_string>)`

IPv6NumToString 的反向函数，它接受一个 IP 地址字符串并返回二进制格式的 IPv6 地址。

示例 `select hex(ipv6_string_to_num_or_null('1111::ffff')) as r1, hex(ipv6_string_to_num_or_null('192.168.0.1')) as r2, hex(ipv6_string_to_num_or_null('notaaddress')) as r3`

### IS_IP_ADDRESS_IN_RANGE

`IS_IP_ADDRESS_IN_RANGE(ip_str, cidr_prefix)`

判断 IP（IPv4 或 IPv6）地址是否包含在以 CIDR 表示法表示的网络中。

示例 `SELECT is_ip_address_in_range('127.0.0.1', '127.0.0.0/8') as v4, is_ip_address_in_range('::ffff:192.168.0.1', '::ffff:192.168.0.4/128') as v6, is_ip_address_in_range('127.0.0.1', NULL) as nil`

### IS_IPV4_COMPAT

`IS_IPV4_COMPAT(INET6_ATON(<ipv4_addr>))`

该函数采用以数字形式表示的二进制字符串形式的 IPv6 地址，由 INET6_ATON 返回。INET6_ATON 是 IPV6_STRING_TO_NUM_OR_NULL 的别名 - IPv4 兼容地址的格式为`::ipv4_address`

示例 `SELECT IS_IPV4_COMPAT(INET6_ATON('::ffff:10.0.5.9')) AS re1, IS_IPV4_COMPAT(INET6_ATON('::10.0.5.9')) AS re2`

### IS_IPV4_MAPPED

`IS_IPV4_MAPPED(INET6_ATON(<ipv4_addr>))`

该函数采用以数字形式表示的二进制字符串形式的 lPv6 地址，由 INET6_ATON 返回。INET6_ATON 是 IPV6_STRING_TO_NUM_OR_NULL 的别名 - IPv4 映射地址的格式为`::ffff:ipv4_address`

示例 `SELECT IS_IPV4_MAPPED(INET6_ATON('::ffff:10.0.5.9')) AS re1, IS_IPV4_MAPPED(INET6_ATON('::10.0.5.9')) AS re2`

### IS_IPV4_STRING

`IS_IPV4_STRING(<ipv4_str>)`

接收一个表示形式为字符串的 IPv4 地址作为参数，如果为格式正确且合法的 IPv4 地址，返回 true；反之，返回 false。

### IS_IPV6_STRING

`IS_IPV6_STRING(<ipv6_str>)`

接收一个表示形式为字符串的 IPv6 地址作为参数，如果为格式正确且合法的 IPv6 地址，返回 true；反之，返回 false。

### TO_IPV4

`TO_IPV4(<ipv4_str>)`

输入 IPv4 地址的字符串形式，并返回 IPv4 类型的值。

示例 `SELECT to_ipv4('255.255.255.255')`

### TO_IPV4_OR_DEFAULT

`TO_IPV4_OR_DEFAULT(<ipv4_str>)`

输入 IPv4 地址的字符串形式，并返回 IPv4 类型的值。

示例 `SELECT to_ipv4_or_default('255.255.255.255'), to_ipv4_or_default('.'), to_ipv4_or_default(NULL)`

### TO_IPV4_OR_NULL

`TO_IPV4_OR_NULL(<ipv4_str>)`

输入 IPv4 地址的字符串形式，并返回 IPv4 类型的值。

示例 `SELECT to_ipv4_or_null('255.255.255.255'), to_ipv4_or_null('.'), to_ipv4_or_null(NULL)`

### TO_IPV6

`TO_IPV6(<ipv6_str>)`

输入 IPv6 地址的字符串形式，并返回 IPv6 类型的值。该值的二进制形式等于 ipv6_string_to_num 函数返回值的二进制形式。

示例 `SELECT to_ipv6('::'),to_ipv6('2001:1b70:a1:610::b102:2')`

### TO_IPV6_OR_DEFAULT

`TO_IPV6_OR_DEFAULT(<ipv6_str>)`

输入 IPv6 地址的字符串形式，并返回 IPv6 类型的值。

示例 `SELECT to_ipv6_or_default('.'), to_ipv6_or_default('2001:1b70:a1:610::b102:2')`

### TO_IPV6_OR_NULL

`TO_IPV6_OR_NULL(<ipv6_str>)`

输入 IPv6 地址的字符串形式，并返回 IPv6 类型的值。

示例 `SELECT to_ipv6_or_null('.'), to_ipv6_or_null('2001:1b70:a1:610::b102:2')`

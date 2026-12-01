# ip-address-functions · IPv4CIDRToRange 至 toIPv6OrZero

> 在 ClickHouse 查 ip-address-functions 的参数、写法或返回结果时读。

### IPv4CIDRToRange

`IPv4CIDRToRange(ipv4, cidr)`

适用于 20.1.0 起。返回一个包含两个 IPv4 地址的元组，表示子网范围。Tuple(IPv4, IPv4)

示例 `SELECT IPv4CIDRToRange(toIPv4('192.168.5.2'), 16)`

### IPv4NumToString

`IPv4NumToString(num)`

适用于 1.1.0 起。别名 INET_NTOA。返回表示 IPv4 地址的字符串，如果格式无效则返回 0。String

### IPv4NumToStringClassC

`IPv4NumToStringClassC(num)`

返回 IPv4 地址字符串，并将最后一个八位组替换为 xxx。String

### IPv4StringToNum

`IPv4StringToNum(string)`

适用于 1.1.0 起。别名 INET_ATON。返回 IPv4 地址的数值表示形式。UInt32

### IPv4StringToNumOrDefault

`IPv4StringToNumOrDefault(string)`

适用于 22.3.0 起。返回 IPv4 地址，如果无效则返回 0。UInt32

### IPv4StringToNumOrNull

`IPv4StringToNumOrNull(string)`

返回 IPv4 地址，如果地址无效则返回 NULL。Nullable(UInt32)

### IPv4ToIPv6

`IPv4ToIPv6(x)`

适用于 1.1.0 起。返回以二进制格式表示的 IPv6 地址。FixedString(16)

示例 `SELECT IPv6NumToString(IPv4ToIPv6(IPv4StringToNum('192.168.0.1'))) AS addr`

### IPv6CIDRToRange

`IPv6CIDRToRange(ipv6, cidr)`

返回一个包含两个 IPv6 地址的元组，用于表示子网范围。Tuple(IPv6, IPv6)

示例 `SELECT IPv6CIDRToRange(toIPv6('2001:0db8:0000:85a3:0000:0000:ac1f:8001'), 32)`

### IPv6NumToString

`IPv6NumToString(x)`

适用于 1.1.0 起。别名 INET6_NTOA。返回以文本格式表示的 IPv6 地址字符串。String

示例 `SELECT IPv6NumToString(toFixedString(unhex('2A0206B8000000000000000000000011'), 16)) AS addr`

### IPv6StringToNum

`IPv6StringToNum(string)`

适用于 1.1.0 起。别名 INET6_ATON。返回 IPv6 地址的二进制格式。FixedString(16)

示例 `SELECT addr, cutIPv6(IPv6StringToNum(addr), 0, 0) FROM (SELECT ['notaddress', '127.0.0.1', '1111::ffff'] AS addr) ARRAY JOIN addr`

### IPv6StringToNumOrDefault

`IPv6StringToNumOrDefault(string)`

二进制格式的 IPv6 地址；如果无效，则返回零填充的 FixedString(16)。FixedString(16)

### IPv6StringToNumOrNull

`IPv6StringToNumOrNull(string)`

适用于 22.3.0 起。以二进制格式返回 IPv6 地址；如果地址无效，则返回 NULL。Nullable(FixedString(16))

### cutIPv6

`cutIPv6(x, bytesToCutForIPv6, bytesToCutForIPv4)`

适用于 1.1.0 起。返回一个字符串，包含在移除指定字节后得到的文本格式 IPv6 地址。String

### isIPAddressInRange

`isIPAddressInRange(address, prefix)`

适用于 21.4.0 起。如果地址的 IP 版本与 CIDR 匹配，则返回 1，否则返回 0。UInt8

示例 `SELECT isIPAddressInRange('127.0.0.1', '127.0.0.0/8')`

### isIPv4String

`isIPv4String(string)`

如果 string 是 IPv4 地址，则返回 1，否则返回 0。UInt8

示例 `SELECT addr, isIPv4String(addr)`

### isIPv6String

`isIPv6String(string)`

如果 string 是 IPv6 地址，则返回 1，否则返回 0。UInt8

示例 `SELECT addr, isIPv6String(addr)`

### toIPv4

`toIPv4(x)`

返回一个 IPv4 地址。IPv4

示例 `SELECT toIPv4('171.225.130.45')`

### toIPv4OrDefault

`toIPv4OrDefault(string[, default])`

适用于 22.3.0 起。返回由字符串转换得到的 IPv4 地址；如果转换失败，则返回默认值。IPv4

### toIPv4OrNull

`toIPv4OrNull(x)`

适用于 22.3.0 起。成功时返回 IPv4 地址，否则返回 NULL。IPv4 或 NULL

### toIPv4OrZero

`toIPv4OrZero(x)`

成功时返回一个 IPv4 地址，否则返回 IPv4 零地址 (0.0.0.0) 。IPv4

### toIPv6

`toIPv6(x)`

适用于 20.1.0 起。返回一个 IPv6 地址。IPv6

示例 `SELECT toIPv6('127.0.0.1')`

### toIPv6OrDefault

`toIPv6OrDefault(string[, default])`

适用于 22.3.0 起。返回 IPv6 地址；如果参数 string 格式无效，则返回 :: 或提供的可选默认值。IPv6

### toIPv6OrNull

`toIPv6OrNull(x)`

适用于 22.3.0 起。转换成功时返回 IPv6 地址，否则返回 NULL。IPv6 或 NULL

### toIPv6OrZero

`toIPv6OrZero(x)`

适用于 23.1.0 起。如果成功，返回一个 IPv6 地址，否则返回全零 IPv6 地址 (::)。IPv6

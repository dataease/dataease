# 注册表 IP Address · INET6_ATON 至 ipcryptPrefixEncrypt

> 在 ClickHouse 26.11 查 注册表 IP Address 的参数、写法或返回结果时读。

### INET6_ATON

`INET6_ATON(string)`

等价名称 IPv6StringToNum。起始版本 1.1.0。参数类型 string String。返回 FixedString(16)。

示例 `SELECT addr, cutIPv6(IPv6StringToNum(addr), 0, 0) FROM (SELECT ['127.0.0.1', '1111::ffff'] AS addr) ARRAY JOIN addr`

### INET6_NTOA

`INET6_NTOA(x)`

等价名称 IPv6NumToString。起始版本 1.1.0。参数类型 x FixedString(16) / IPv6。返回 String。

示例 `SELECT IPv6NumToString(toFixedString(unhex('2A0206B8000000000000000000000011'), 16)) AS addr`

### INET_ATON

`INET_ATON(string)`

等价名称 IPv4StringToNum。起始版本 1.1.0。参数类型 string String。返回 UInt32。

示例 `SELECT IPv4StringToNum('192.168.0.1')`

### INET_NTOA

`INET_NTOA(num)`

等价名称 IPv4NumToString。起始版本 1.1.0。参数类型 num UInt32。返回 String。

示例 `SELECT IPv4NumToString(3232235521)`

### ipcryptDecrypt

`ipcryptDecrypt(encrypted_ip, key)`

起始版本 26.10.0。参数类型 encrypted_ip IPv4 / IPv6 / String；key String / FixedString。返回 IPv6, String。

示例 `SELECT ipcryptDecrypt(ipcryptEncrypt(toIPv4('192.168.1.1'), unhex('00112233445566778899aabbccddeeff')), unhex('00112233445566778899aabbccddeeff'))`

### ipcryptEncrypt

`ipcryptEncrypt(ip, key)`

起始版本 26.10.0。参数类型 ip IPv4 / IPv6 / String；key String / FixedString。返回 IPv6, String。

示例 `SELECT ipcryptEncrypt(toIPv4('192.168.1.1'), unhex('00112233445566778899aabbccddeeff'))`

### ipcryptPrefixDecrypt

`ipcryptPrefixDecrypt(encrypted_ip, key)`

起始版本 26.10.0。参数类型 encrypted_ip IPv4 / IPv6 / String；key String / FixedString。返回 IPv4, IPv6, String。

### ipcryptPrefixEncrypt

`ipcryptPrefixEncrypt(ip, key)`

起始版本 26.10.0。参数类型 ip IPv4 / IPv6 / String；key String / FixedString。返回 IPv4, IPv6, String。

示例 `SELECT ipcryptPrefixEncrypt(toIPv4('192.168.1.1'), unhex('00112233445566778899aabbccddeeffffeeddccbbaa99887766554433221100'))`

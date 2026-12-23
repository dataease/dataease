# ip · IPV4 至 IPV6

> 在 Apache Doris 3.x 查询 ip 的参数、写法或返回值时读。

### IPV4

IPv4 类型，以 UInt32 的形式存储在 4 个字节中，用于表示 IPv4 地址。 取值范围是 ['0.0.0.0', '255.255.255.255']。

### IPV6

IPv6 类型，以 UInt128 的形式存储在 16 个字节中，用于表示 IPv6 地址。 取值范围是 ['::', 'ffff:ffff:ffff:ffff:ffff:ffff:ffff:ffff']。

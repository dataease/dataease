# Miscellaneous Functions · INET6_ATON 至 UUID_SHORT

> 需要转换 IP 地址、查询命名锁是否被占用、生成 UUID 或核对标识格式时读。

### INET6_ATON

`INET6_ATON(expr)`

该示例返回 `0A000101`。

示例 `SELECT HEX(INET6_ATON('10.0.1.1'))`

### INET6_NTOA

`INET6_NTOA(expr)`

该示例返回 `10.0.1.1`。

示例 `SELECT INET6_NTOA(UNHEX('0A000101'))`

### INET_ATON

`INET_ATON(expr)`

该示例返回 `3232235777`。

示例 `SELECT INET_ATON('192.168.1.1')`

### INET_NTOA

`INET_NTOA(expr)`

该示例返回 `192.168.1.1`。

示例 `SELECT INET_NTOA(3232235777)`

### IS_FREE_LOCK

`IS_FREE_LOCK(str)` 查询指定锁名，空闲时为 1，被占用为 0。查询状态不会获得锁。

### IS_IPV4

`IS_IPV4(expr)`

该示例返回 `0`。

示例 `SELECT IS_IPV4('1110.0.1.1')`

### IS_IPV4_COMPAT

`IS_IPV4_COMPAT(expr)`

该示例返回 `1`。

示例 `SELECT IS_IPV4_COMPAT(INET6_ATON('::10.0.1.1'))`

### IS_IPV4_MAPPED

`IS_IPV4_MAPPED(expr)`

该示例返回 `0`。

示例 `SELECT IS_IPV4_MAPPED(INET6_ATON('::10.0.1.1'))`

### IS_IPV6

`IS_IPV6(expr)`

该示例返回 `1`。

示例 `SELECT IS_IPV6('48f3::d432:1431:ba23:846f')`

### IS_USED_LOCK

`IS_USED_LOCK(str)` 返回持有该锁的连接编号，未被占用时为 NULL。获取、释放命名锁会改变会话状态。

### NAME_CONST

`NAME_CONST(name,value)`

该示例返回 `14`。

示例 `SELECT NAME_CONST('myname', 14)`

### SYS_GUID

`SYS_GUID()`

返回不带连字符的 UUID，具体值随求值而变。

示例 `SELECT SYS_GUID()`

### UUID

`UUID()`

返回带连字符的 UUID，具体值随求值而变。

示例 `SELECT UUID()`

### UUID_SHORT

`UUID_SHORT()`

返回 64 位整数标识，唯一性取决于实例配置、启动时间及生成速率。

示例 `SELECT UUID_SHORT()`

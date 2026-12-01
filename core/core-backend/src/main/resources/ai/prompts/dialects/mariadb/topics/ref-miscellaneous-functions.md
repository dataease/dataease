# Miscellaneous Functions · INET6_ATON 至 UUID_SHORT

> 在 MariaDB 13.0.2 查 Miscellaneous Functions 的参数、写法或返回结果时读。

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

`IS_FREE_LOCK(str)`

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

`IS_USED_LOCK(str)`

### NAME_CONST

`NAME_CONST(name,value)`

该示例返回 `14`。

示例 `SELECT NAME_CONST('myname', 14)`

### SYS_GUID

`SYS_GUID()`

该示例返回 `2C574E45BA2811EBB265F859713E4BE4`。

示例 `SELECT SYS_GUID()`

### UUID

`UUID()`

该示例返回 `cd41294a-afb0-11df-bc9b-00241dd75637`。

示例 `SELECT UUID()`

### UUID_SHORT

`UUID_SHORT()`

该示例返回 `21517162376069120`。

示例 `SELECT UUID_SHORT()`

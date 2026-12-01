# 网络地址与掩码

> 计算网段、地址族、包含关系或掩码时读。

inet 可包含主机位，cidr 输入须符合网络边界。IPv4 与 IPv6 的地址族不同。例如 `inet '192.0.2.3' << inet '192.0.2.0/24'` 为 true。

## abbrev

abbrev / text / host，分别取紧凑文本、带掩码文本或仅主机地址文本。

- `abbrev(inet) → text`
- `abbrev(cidr) → text`

目录重载（参数 → 返回）

- `abbrev(cidr) → text`
- `abbrev(inet) → text`

例如 `abbrev(inet '192.0.2.25/24')`。该样例得到 `192.0.2.25/24`。

## broadcast

取广播地址、网段、网络掩码或主机掩码。

- `broadcast(inet) → inet`

目录重载（参数 → 返回）

- `broadcast(inet) → inet`

例如 `broadcast(inet '192.0.2.25/24')`。该样例得到 `192.0.2.255/24`。

## family

返回地址族编号 4/6 或前缀位数。

- `family(inet) → integer`

目录重载（参数 → 返回）

- `family(inet) → integer`

例如 `family(inet '2001:db8::1/64')`。该样例得到 `6`。

## host

abbrev / text / host，分别取紧凑文本、带掩码文本或仅主机地址文本。

- `host(inet) → text`

目录重载（参数 → 返回）

- `host(inet) → text`

例如 `host(inet '192.0.2.25/24')`。该样例得到 `192.0.2.25`。

## hostmask

取广播地址、网段、网络掩码或主机掩码。

- `hostmask(inet) → inet`

目录重载（参数 → 返回）

- `hostmask(inet) → inet`

例如 `hostmask(inet '192.0.2.25/24')`。该样例得到 `0.0.0.255`。

## inet_merge

返回同时容纳两个地址的最小网段。

- `inet_merge(inet, inet) → cidr`

目录重载（参数 → 返回）

- `inet_merge(inet, inet) → cidr`

例如 `inet_merge(inet '192.0.2.1',inet '192.0.2.4')`。该样例得到 `192.0.2.0/29`。

## inet_same_family

判断同属 IPv4 或同属 IPv6。

- `inet_same_family(inet, inet) → boolean`

目录重载（参数 → 返回）

- `inet_same_family(inet, inet) → boolean`

例如 `inet_same_family(inet '::1',inet '192.0.2.25')`。该样例得到 `f`。

## macaddr8_set7bit

设置 MAC 首字节的 universal/local 位，供转换 IPv6 地址接口标识使用。

- `macaddr8_set7bit(macaddr8) → macaddr8`

目录重载（参数 → 返回）

- `macaddr8_set7bit(macaddr8) → macaddr8`

例如 `macaddr8_set7bit(macaddr8 '08:00:2b:ff:fe:11:22:33')`。该样例得到 `0a:00:2b:ff:fe:11:22:33`。

## masklen

返回地址族编号 4/6 或前缀位数。

- `masklen(inet) → integer`

目录重载（参数 → 返回）

- `masklen(inet) → integer`

例如 `masklen(inet '2001:db8::1/64')`。该样例得到 `64`。

## netmask

取广播地址、网段、网络掩码或主机掩码。

- `netmask(inet) → inet`

目录重载（参数 → 返回）

- `netmask(inet) → inet`

例如 `netmask(inet '192.0.2.25/24')`。该样例得到 `255.255.255.0`。

## network

取广播地址、网段、网络掩码或主机掩码。

- `network(inet) → cidr`

目录重载（参数 → 返回）

- `network(inet) → cidr`

例如 `network(inet '192.0.2.25/24')`。该样例得到 `192.0.2.0/24`。

## set_masklen

修改前缀长度。inet 保留主机位，cidr 归零相应位。

- `set_masklen(inet, integer) → inet`
- `set_masklen(cidr, integer) → cidr`

目录重载（参数 → 返回）

- `set_masklen(cidr, integer) → cidr`
- `set_masklen(inet, integer) → inet`

例如 `set_masklen(inet '192.0.2.25/24',28)`。该样例得到 `192.0.2.25/28`。

## text

abbrev / text / host，分别取紧凑文本、带掩码文本或仅主机地址文本。

- `text(inet) → text`

目录重载（参数 → 返回）

- `text(inet) → text`

例如 `text(inet '192.0.2.25/24')`。该样例得到 `192.0.2.25/24`。

## trunc

将硬件地址按制厂商标识的前三字节截断，余位清零。

- `trunc(macaddr) → macaddr`
- `trunc(macaddr8) → macaddr8`

目录重载（参数 → 返回）

- `trunc(macaddr) → macaddr`
- `trunc(macaddr8) → macaddr8`

例如 `trunc(macaddr '08:00:2b:11:22:33')`。该样例得到 `08:00:2b:00:00:00`。

## 运算符与谓词

- `inet << inet → boolean`
- `inet <<= inet → boolean`
- `inet >> inet → boolean`
- `inet >>= inet → boolean`
- `inet && inet → boolean`
- `~ inet → inet`
- `inet & inet → inet`
- `inet | inet → inet`
- `inet + bigint → inet`
- `bigint + inet → inet`
- `inet - bigint → inet`
- `inet - inet → bigint`

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-net.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

# GaussDB 网络地址

> IPv4、IPv6、子网掩码、地址的文本表示时读。

例如 `masklen(inet '10.0.4.2/24')` 得 24。

### abbrev

- `abbrev(inet)` → text。生成缩略形式的网络地址文本。
- `abbrev(cidr)` → text。生成缩略形式的网络地址文本。

### broadcast

- `broadcast(inet)` → inet。计算所在子网的广播地址。

### family

- `family(inet)` → int。区分 IPv4 与 IPv6。

### host

- `host(inet)` → text。以文本形式取主机地址。

### hostmask

- `hostmask(inet)` → inet。获得主机掩码或子网掩码。

### masklen

- `masklen(inet)` → int。以位数表示网络前缀长度。

### netmask

- `netmask(inet)` → inet。获得主机掩码或子网掩码。

### network

- `network(inet)` → cidr。由地址和掩码求所属网络。

### set_masklen

- `set_masklen(inet, int)` → inet。保留地址并在返回值中应用指定前缀长度。
- `set_masklen(cidr, int)` → cidr。保留地址并在返回值中应用指定前缀长度。

### text

- `text(inet)` → text。

[华为云 GaussDB 集中式 V2.0-8.x · cidr和inet函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2026.html)

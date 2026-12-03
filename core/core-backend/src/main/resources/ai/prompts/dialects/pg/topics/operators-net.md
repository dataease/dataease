# 网络地址与掩码的运算符重载

> 比较网段包含、子网重叠、IP 地址偏移或 MAC 地址位运算时读。

inet 可包含主机位，cidr 输入须符合网络边界。IPv4 与 IPv6 的地址族不同。例如 `inet '192.0.2.3' << inet '192.0.2.0/24'` 为 true。

## &

- `inet & inet → inet`　逐位与。
- `macaddr & macaddr → macaddr`　逐位与。
- `macaddr8 & macaddr8 → macaddr8`　逐位与。

例如 `SELECT inet '192.0.2.4/24' & inet '192.0.2.4/24'` 得到 `192.0.2.4/24`。

## &&

- `inet && inet → boolean`　地址段重叠。

例如 `SELECT inet '192.0.2.4/24' && inet '192.0.2.4/24'` 得到 `t`。

## +

- `inet + bigint → inet`　加法。
- `bigint + inet → inet`　加法。

例如 `SELECT inet '192.0.2.4/24' + 2::bigint` 得到 `192.0.2.6/24`。

## -

- `inet - bigint → inet`　求差。
- `inet - inet → bigint`　求差。

例如 `SELECT inet '192.0.2.4/24' - 2::bigint` 得到 `192.0.2.2/24`。

例如 `SELECT inet '192.0.2.8' - inet '192.0.2.3'`。两个地址相减得到整数 5，表示地址间的偏移。

## <

- `inet < inet → boolean`　小于。
- `macaddr < macaddr → boolean`　小于。
- `macaddr8 < macaddr8 → boolean`　小于。

例如 `SELECT inet '192.0.2.4/24' < inet '192.0.2.4/24'` 得到 `f`。

## <<

- `inet << inet → boolean`　严格子网。

例如 `SELECT inet '192.0.2.4/24' << inet '192.0.2.4/24'` 得到 `f`。

## <<=

- `inet <<= inet → boolean`　子网或相同网段。

例如 `SELECT inet '192.0.2.4/24' <<= inet '192.0.2.4/24'` 得到 `t`。

## <=

- `inet <= inet → boolean`　小于等于。
- `macaddr <= macaddr → boolean`　小于等于。
- `macaddr8 <= macaddr8 → boolean`　小于等于。

例如 `SELECT inet '192.0.2.4/24' <= inet '192.0.2.4/24'` 得到 `t`。

## <>

- `inet <> inet → boolean`　不相等。
- `macaddr <> macaddr → boolean`　不相等。
- `macaddr8 <> macaddr8 → boolean`　不相等。

例如 `SELECT inet '192.0.2.4/24' <> inet '192.0.2.4/24'` 得到 `f`。

## =

- `inet = inet → boolean`　相等。
- `macaddr = macaddr → boolean`　相等。
- `macaddr8 = macaddr8 → boolean`　相等。

例如 `SELECT inet '192.0.2.4/24' = inet '192.0.2.4/24'` 得到 `t`。

## >

- `inet > inet → boolean`　大于。
- `macaddr > macaddr → boolean`　大于。
- `macaddr8 > macaddr8 → boolean`　大于。

例如 `SELECT inet '192.0.2.4/24' > inet '192.0.2.4/24'` 得到 `f`。

## >=

- `inet >= inet → boolean`　大于等于。
- `macaddr >= macaddr → boolean`　大于等于。
- `macaddr8 >= macaddr8 → boolean`　大于等于。

例如 `SELECT inet '192.0.2.4/24' >= inet '192.0.2.4/24'` 得到 `t`。

## >>

- `inet >> inet → boolean`　严格超网。

例如 `SELECT inet '192.0.2.4/24' >> inet '192.0.2.4/24'` 得到 `f`。

## >>=

- `inet >>= inet → boolean`　超网或相同网段。

例如 `SELECT inet '192.0.2.4/24' >>= inet '192.0.2.4/24'` 得到 `t`。

## |

- `inet | inet → inet`　逐位或。
- `macaddr | macaddr → macaddr`　逐位或。
- `macaddr8 | macaddr8 → macaddr8`　逐位或。

例如 `SELECT inet '192.0.2.4/24' | inet '192.0.2.4/24'` 得到 `192.0.2.4/24`。

## ~

- `~ inet → inet`　逐位取反。
- `~ macaddr → macaddr`　逐位取反。
- `~ macaddr8 → macaddr8`　逐位取反。

例如 `SELECT ~ inet '192.0.2.4/24'` 得到 `63.255.253.251/24`。

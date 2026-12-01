# uuid-ossp · 按算法生成 UUID

> 目标库启用了 uuid-ossp，需要按算法生成 UUID时读。

需要在本数据库启用 uuid-ossp 1.1，并可解析扩展所在模式。在已装库可用 v1/v1mc（时间型）、v3/v5（命名空间加名称）、v4（随机）及预置命名空间。v1 可包含主机标识。

例如 `SELECT uuid_generate_v5(uuid_ns_dns(),'sku.example') = uuid_generate_v5(uuid_ns_dns(),'sku.example')`。结果为true。

## uuid_generate_v1

分别按时间与真实/随机节点标识、命名空间 MD5、随机或命名空间 SHA-1 生成 UUID。

- `uuid_generate_v1() → uuid`

例如 `SELECT uuid_generate_v1()`。返回带时间与真实节点标识的 v1 UUID。

## uuid_generate_v1mc

分别按时间与真实/随机节点标识、命名空间 MD5、随机或命名空间 SHA-1 生成 UUID。

- `uuid_generate_v1mc() → uuid`

例如 `SELECT uuid_generate_v1mc()`。返回带时间与随机多播节点标识的 v1 UUID。

## uuid_generate_v3

分别按时间与真实/随机节点标识、命名空间 MD5、随机或命名空间 SHA-1 生成 UUID。

- `uuid_generate_v3(namespace uuid, name text) → uuid`

例如 `SELECT uuid_generate_v3('2f60a6fa-2133-48d1-81b7-5bf861bde123'::uuid,'Q2'::text)`，得到 `a1d59a1d-cb37-3710-b3df-586dcb23406f`。

## uuid_generate_v4

分别按时间与真实/随机节点标识、命名空间 MD5、随机或命名空间 SHA-1 生成 UUID。

- `uuid_generate_v4() → uuid`

例如 `SELECT uuid_generate_v4()`。返回随机 v4 UUID。

## uuid_generate_v5

分别按时间与真实/随机节点标识、命名空间 MD5、随机或命名空间 SHA-1 生成 UUID。

- `uuid_generate_v5(namespace uuid, name text) → uuid`

例如 `SELECT uuid_generate_v5('2f60a6fa-2133-48d1-81b7-5bf861bde123'::uuid,'Q2'::text)`，得到 `57cc78b4-1924-5624-9a8d-09627517aaab`。

## uuid_nil

返回全零 UUID 或 DNS、OID、URL、X.500 预定义命名空间常量。

- `uuid_nil() → uuid`

例如 `SELECT uuid_nil()`，得到 `00000000-0000-0000-0000-000000000000`。

## uuid_ns_dns

返回全零 UUID 或 DNS、OID、URL、X.500 预定义命名空间常量。

- `uuid_ns_dns() → uuid`

例如 `SELECT uuid_ns_dns()`，得到 `6ba7b810-9dad-11d1-80b4-00c04fd430c8`。

## uuid_ns_oid

返回全零 UUID 或 DNS、OID、URL、X.500 预定义命名空间常量。

- `uuid_ns_oid() → uuid`

例如 `SELECT uuid_ns_oid()`，得到 `6ba7b812-9dad-11d1-80b4-00c04fd430c8`。

## uuid_ns_url

返回全零 UUID 或 DNS、OID、URL、X.500 预定义命名空间常量。

- `uuid_ns_url() → uuid`

例如 `SELECT uuid_ns_url()`，得到 `6ba7b811-9dad-11d1-80b4-00c04fd430c8`。

## uuid_ns_x500

返回全零 UUID 或 DNS、OID、URL、X.500 预定义命名空间常量。

- `uuid_ns_x500() → uuid`

例如 `SELECT uuid_ns_x500()`，得到 `6ba7b814-9dad-11d1-80b4-00c04fd430c8`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/uuid-ossp.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/uuid-ossp)

# UUID 版本与时间

> 生成标识或读取 UUID 元信息时读。

gen_random_uuid 为核心。uuid-ossp 提供额外算法，需要在该数据库启用。
PostgreSQL 17.12 的 uuid_extract_timestamp 只提取版本 1 的时间。
即使 UUID 版本 7 编码了时间，在本版也得到 SQL NULL。版本未知时核对本库的 UUID 函数。

## gen_random_uuid

生成随机版本 4 UUID，每次求值可不同。

- `gen_random_uuid() → uuid`

目录重载（参数 → 返回）

- `gen_random_uuid() → uuid`

例如 `gen_random_uuid()`。

## uuid_extract_timestamp

按本库版本解释时间；17.12 对版本 1 以外的值返回 NULL。

- `uuid_extract_timestamp(uuid) → timestamp with time zone`

目录重载（参数 → 返回）

- `uuid_extract_timestamp(uuid) → timestamptz`

例如 `uuid_extract_timestamp('2f60a6fa-2133-48d1-81b7-5bf861bde123'::uuid)`。

## uuid_extract_version

读取 RFC 4122 变体的版本号，其他变体返回 SQL NULL。

- `uuid_extract_version(uuid) → smallint`

目录重载（参数 → 返回）

- `uuid_extract_version(uuid) → smallint`

例如 `uuid_extract_version('2f60a6fa-2133-48d1-81b7-5bf861bde123'::uuid)`。该样例得到 `4`。

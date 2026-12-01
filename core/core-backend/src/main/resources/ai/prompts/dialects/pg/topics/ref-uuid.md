# UUID 版本与时间

> 生成标识或读取 UUID 元信息时读。

gen_random_uuid 为核心。uuid-ossp 提供额外算法，需要在该数据库启用。时间抽取对无时间信息的版本返回 NULL。

## gen_random_uuid

生成随机版本 4 UUID，每次求值可不同。

- `gen_random_uuid() → uuid`

目录重载（参数 → 返回）

- `gen_random_uuid() → uuid`

例如 `gen_random_uuid()`。

## uuid_extract_timestamp

前者从支持时间信息的版本提取时间点，否则返回 NULL。后者读取 RFC UUID 版本，无法识别时返回 NULL。

- `uuid_extract_timestamp(uuid) → timestamp with time zone`

目录重载（参数 → 返回）

- `uuid_extract_timestamp(uuid) → timestamptz`

例如 `uuid_extract_timestamp('2f60a6fa-2133-48d1-81b7-5bf861bde123'::uuid)`。

## uuid_extract_version

前者从支持时间信息的版本提取时间点，否则返回 NULL。后者读取 RFC UUID 版本，无法识别时返回 NULL。

- `uuid_extract_version(uuid) → smallint`

目录重载（参数 → 返回）

- `uuid_extract_version(uuid) → smallint`

例如 `uuid_extract_version('2f60a6fa-2133-48d1-81b7-5bf861bde123'::uuid)`。该样例得到 `4`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-uuid.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

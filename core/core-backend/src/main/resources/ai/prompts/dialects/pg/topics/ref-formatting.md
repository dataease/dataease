# 格式化数字与日期

> 在文本、日期、数字间按模板转换时读。

模板的日期、周与时间字段有各自含义，如 IYYY-IW 表示 ISO 年周。避免与日历年 YYYY 混用。数字模板 D/G 分别使用当前区域的小数符和分组符。

## to_char

按日期时间、interval 或数值模板展示 text。日期用 YYYY-MM-DD，分钟用 MI。

- `to_char(timestamp, text) → text`
- `to_char(timestamp with time zone, text) → text`
- `to_char(interval, text) → text`
- `to_char(numeric_type, text) → text`

目录重载（参数 → 返回）

- `to_char(bigint, text) → text`
- `to_char(float8, text) → text`
- `to_char(integer, text) → text`
- `to_char(interval, text) → text`
- `to_char(numeric, text) → text`
- `to_char(real, text) → text`
- `to_char(timestamptz, text) → text`
- `to_char(timestamp, text) → text`

例如 `to_char(timestamp '2025-03-17 15:06','YYYY-MM-DD HH24:MI')`。该样例得到 `2025-03-17 15:06`。

## to_date

把文本按模板解成 date。

- `to_date(text, text) → date`

目录重载（参数 → 返回）

- `to_date(text, text) → date`

例如 `to_date('2025/03/17','YYYY/MM/DD')`。该样例得到 `2025-03-17`。

## to_number

按小数点、分组与符号模板解析 numeric。

- `to_number(text, text) → numeric`

目录重载（参数 → 返回）

- `to_number(text, text) → numeric`

例如 `to_number('1,240.50','9G999D99')`。

## to_timestamp

把文本按模板解析为 timestamptz。单参重载接受 Unix 秒。

- `to_timestamp(text, text) → timestamp with time zone`

目录重载（参数 → 返回）

- `to_timestamp(text, text) → timestamptz`

例如 `to_timestamp('2025/03/17','YYYY/MM/DD')`。

PostgreSQL 17.12，2026-12-01 核对。[手册](https://www.postgresql.org/docs/17/functions-formatting.html) · [17.12 目录](https://github.com/postgres/postgres/blob/REL_17_12/src/include/catalog/pg_proc.dat)

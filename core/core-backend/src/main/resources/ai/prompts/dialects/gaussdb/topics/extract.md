# GaussDB 提取日期分量

> 提取年、月份数字、时分秒或星期时读。

- `EXTRACT(field FROM source)` → double precision。保留字段分量。 例如 `EXTRACT(MONTH FROM TIMESTAMP '2025-02-24')` 得到 2。

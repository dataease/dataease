# GaussDB 提取日期分量

> 提取年、月份数字、时分秒或星期时读。

`EXTRACT(field FROM source)` 从 timestamp、time 或 interval 取指定分量，常规签名返回 double precision，DATE 可转换为 timestamp。例如 `EXTRACT(MONTH FROM TIMESTAMP '2025-02-24')` 得到 2。

集中式 8.x 在 B 模式且 `b_format_version=5.7`、`b_format_dev_version=s1` 时，
按 `EXTRACT(unit FROM date)` 的兼容规则执行，返回 bigint。版本或模式未知时，先核对结果类型再绑定到报表字段。

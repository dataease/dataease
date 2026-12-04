# 自然年月与月份数字

> 按自然年月分组、提取月份数字、遇到零月或零日、按会话时区转换秒或毫秒时间戳时读。

{{shared:mysql/month}}

{{shared:mysql/month-text}}

{{shared:mysql/incomplete-dates}}

MySQL 8.0 的 `DATE_FORMAT('2025-00-10','%Y-%m')` 得到 '2025-00'，
`DATE_FORMAT('2025-01-00','%Y-%m')` 则得到 '2025-01'。

{{shared:mysql/unix-time}}

MySQL 8.0.28 起，64 位平台的转换上限为 32536771199.999999 秒。
早期 8.0 或 32 位平台的上限为 2147483647.999999 秒。版本或平台未知时先核对。

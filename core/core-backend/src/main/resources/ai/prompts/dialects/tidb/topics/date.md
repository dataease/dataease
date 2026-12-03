# 自然年月与月份数字

> 按自然年月分组、提取月份数字、遇到零月或零日、按会话时区转换秒或毫秒时间戳时读。

{{shared:mysql/month}}

{{shared:mysql/month-text}}

{{shared:mysql/incomplete-dates}}

TiDB 8.5 用 `DATE_FORMAT('2025-00-10','%Y-%m')` 或 `DATE_FORMAT('2025-01-00','%Y-%m')`
分组均得到 NULL。

{{shared:mysql/unix-time}}

TiDB 8.5.8 的 `FROM_UNIXTIME` 接受 0 至 32536771199.999999 秒，负数或超过该上限的整数秒返回 NULL。版本未知时先核对实例的有效范围。

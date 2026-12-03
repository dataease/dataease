# 自然年月、date_trunc 与月份数字

> 按月汇总、截取自然周、提取月份数字或指定业务时区时读。

{{shared:pg/month}}

PostgreSQL 14 起 EXTRACT 返回 numeric，早期版本返回 double precision。

{{shared:pg/month-timezone}}

季度和周可使用 'quarter' 和 'week'，周从周一开始。未指定时区时，带时区的时间戳按会话时区取年月。PostgreSQL 12 起也可用三参 `date_trunc('month', created_at, 'Asia/Shanghai')` 得到对应月初的 timestamptz 时间点。

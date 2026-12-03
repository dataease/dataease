# GaussDB 自然年月、月份数字与时间边界

> 按年月汇总、比较跨年一月、提取月份数字或按业务时区确定月界时读。

{{shared:pg/postgresql-first}}

{{shared:pg/month}}

{{shared:pg/month-timezone}}

openGauss 5.0.0 A 模式实测，带时区列可用 `TO_CHAR(created_at AT TIME ZONE 'Asia/Shanghai', 'YYYY-MM')`。
商业 GaussDB 集中式 8.x 请按目标实例核对适用写法。

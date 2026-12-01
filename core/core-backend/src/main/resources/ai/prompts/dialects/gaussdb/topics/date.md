# GaussDB 自然年月、月份数字与时间边界

> 按年月汇总、比较跨年一月或提取月份数字时读。

按报表月份分组，在 SELECT 与 GROUP BY 使用同一表达式 `{{month_bucket}}`。结果是四位年和两位月组成的文本，2024 年 1 月和 2025 年 1 月分别得到 2024-01 和 2025-01。

只提取月份数字用 `EXTRACT(MONTH FROM date_column)`，范围 1 至 12，两条一月记录都会得到 1。需要时间类型的排序键时用 `DATE_TRUNC('month', created_at)` 返回月初。若输入含时区，先确定业务时区，月末深夜的订单在相邻时区可能归入不同月份。

[时间/日期函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) · [EXTRACT](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2018.html) · [函数类型转换](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2020.html)

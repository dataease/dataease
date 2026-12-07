`date_part('field', source)` 用文本指定日期时间或时间间隔的分量。
例如 `date_part('hour', TIMESTAMP '2025-04-20 17:24')` 得 17。
对 interval 取月份只返回年以外的月数，`date_part('month', interval '2 years 3 months')` 得 3。

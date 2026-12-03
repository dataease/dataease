# Impala 日期单位、周起点与格式化标记

> 要截到周一、季度或月初，计算 INTERVAL，选择 EXTRACT 单位，或给 CAST 写日期格式时读。

`DATE_TRUNC(unit, value)` 支持 DATE 和 TIMESTAMP 的 DAY、WEEK、MONTH、YEAR、DECADE、CENTURY、MILLENNIUM。TIMESTAMP 还支持 HOUR、MINUTE、SECOND、MILLISECONDS、MICROSECONDS。`TRUNC(value, unit)` 使用另一组标记。按年用 SYYYY、YYYY、YEAR、SYEAR、YYY、YY 或 Y，按季度用 Q，按月用 MONTH、MON、MM 或 RM。按自然日用 DDD、DD 或 J，按周一起始用 DAY、DY 或 D。WW 的周起点对齐当年首日的星期，W 对齐当月首日。小时 HH、HH12、HH24 和分钟 MI 只适用于时间戳。

`EXTRACT(YEAR FROM d)` 和 `EXTRACT(d, 'YEAR')` 返回 BIGINT。DATE 和 TIMESTAMP 共用 YEAR、QUARTER、MONTH、DAY，时间戳另外支持 HOUR、MINUTE、SECOND、MILLISECOND、EPOCH。EXTRACT 的 MILLISECOND 包含当分钟的整秒乘 1000 加毫秒，`MILLISECOND(ts)` 只取秒内毫秒。`DATE_ADD(d, INTERVAL 1 MONTH)` 与 `DATE_SUB(d, INTERVAL 1 MONTH)` 接受 INTERVAL 写法。加减整日可用第二参整数，亚日单位使用 TIMESTAMP。

`CAST(text AS TIMESTAMP FORMAT 'YYYY-MM-DDTHH24:MI:SSZ')` 使用 SQL 日期格式。年标记 Y、YY、YYY、YYYY，RR 或 RRRR 可按当前年份处理两位数年份。月用 MM、MON 或 MONTH。日用 DD，年内日序用 DDD。格式化输出还可用 Q、WW、W、D、DAY、DY。小时用 HH、HH12 或 HH24，分钟 MI，秒 SS，日内秒数 SSSSS，秒的小数 FF 或 FF1 至 FF9，十二小时制用 AM、PM、A.M. 或 P.M.。T 和 Z 可匹配 ISO 8601 文字。TZH、TZM 可以解析输入偏移，Impala TIMESTAMP 不保存该时区，显式时区换算使用 TO_UTC_TIMESTAMP 和 FROM_UTC_TIMESTAMP。FX 在格式开头要求精确匹配，FM 对对应元素放宽填充，双引号可以包含固定文本。日期文本存在歧义时明确使用四位年份。

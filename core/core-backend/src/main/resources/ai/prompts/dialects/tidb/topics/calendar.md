# 年月日、周历、格式化与时间戳

> 提取年/月/周、把字符串解析为日期、转换 Unix 秒或按自然年月分组时读。

TiDB 的 STR_TO_DATE 只能解析部分格式，避免 %a、%D、%U、%u、%V、%v、%W、%w、%X、%x。

{{shared:mysql/calendar}}

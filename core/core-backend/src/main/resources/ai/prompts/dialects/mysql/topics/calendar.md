# 年月日、周历、格式化与时间戳

> 提取年/月/周、把字符串解析为日期、转换 Unix 秒或按自然年月分组时读。

MySQL 的 DAYNAME 和 MONTHNAME 返回本地化文本，受 lc_time_names 影响。8.0.35 起 STR_TO_DATE 增加对转换后日期合法范围的完整检查。
CONVERT_TZ 使用命名时区时依赖已装载的系统时区表。

{{shared:mysql/calendar}}

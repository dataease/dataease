# ODBC 函数转义与日期时间别名

> 读取已有 {fn ...} 查询、ODBC 日期别名或按位/字节衡量文本时读。

ODBC 花括号函数形式为 `{fn name(arguments)}`。BIT_LENGTH(string) 返回位数，OCTET_LENGTH(string) 返回字节数，CONCAT(a,b) 连接文本，TRUNCATE(number,places) 截断到指定位置。示例 `SELECT {fn OCTET_LENGTH('abc')} AS bytes, {fn DAYOFMONTH({d '2025-02-11'})} AS day_of_month` 的预期值为 3 和 11。
CURRENT_DATE()、CURDATE() 返回当前日期。CURRENT_TIME([precision])、CURTIME() 取当前时间。DAYNAME(d)、MONTHNAME(d) 返回名称，DAYOFMONTH(d)、DAYOFWEEK(d)、QUARTER(d)、WEEK(d)、HOUR(t)、MINUTE(t)、SECOND(t) 返回整数。DAYOFWEEK 把星期日记为 1。ODBC 驱动支持情况要随连接确认。同义的本地函数可直接在 T-SQL 中调用。

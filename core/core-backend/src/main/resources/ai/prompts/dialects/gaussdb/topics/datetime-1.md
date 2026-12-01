# GaussDB 日期时间函数（add_months 至 daterange）

> 提取月份、日期间隔、交易时间或会话时区时读。

例如 `DATE_PART('year', TIMESTAMP '2025-04-20')` 得到年份 2025。B 模式专属函数应按条目标出的参数组合使用。

### add_months

- `add_months(d,n)` → timestamp。关联设置 a_format_dev_version, a_format_version。从给定日期平移指定月数，月末记录需核对目标月。

### adddate

- `adddate(date, INTERVAL val unit)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。向起始日期加上间隔，核对重载的单位和目标模式。
- `adddate(expr, days)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。向起始日期加上间隔，核对重载的单位和目标模式。

### addtime

- `addtime(expr1,expr2)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### age

- `age(timestamp, timestamp)` → interval。返回按年、月、日表示的间隔。双实参使用第一个时间减第二个时间。
- `age(timestamp)` → interval。返回按年、月、日表示的间隔。双实参使用第一个时间减第二个时间。

### clock_timestamp

- `clock_timestamp()` → timestamp with time zone。同一条查询的多次调用也可能得到不同时间。

### convert_tz

- `convert_tz(dt, from_tz, to_tz)` → datetime。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### curdate

- `curdate()` → date。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### current_date

- `current_date` → date。关联设置 a_format_date_timestamp, a_format_dev_version, a_format_version, b_format_dev_version, b_format_version, sql_compatibility。A 模式的 a_format_date_timestamp 可改变返回类型和时间起点。B 5.7/s1 允许带空括号。

### current_sysdate

- `current_sysdate()` → timestamp。

### current_time

- `current_time` 关联设置 b_format_dev_version, b_format_version, sql_compatibility。B 5.7/s1 的时间不含时区，取本条语句开始时刻；其他配置核对时区及事务起点。
- `current_time([precision])` → time without time zone。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。B 5.7/s1 的时间不含时区，取本条语句开始时刻；其他配置核对时区及事务起点。

### current_timestamp

- `current_timestamp` 关联设置 a_format_date_timestamp, b_format_dev_version, b_format_version, sql_compatibility。B 5.7/s1 返回无时区时间戳；需要保留偏移量时须先核对连接设置。
- `current_timestamp()` → timestamp without time zone。适用条件涉及 B 5.7/s1。B 5.7/s1 返回无时区时间戳；需要保留偏移量时须先核对连接设置。
- `current_timestamp(precision)` 关联设置 a_format_date_timestamp, a_format_dev_version, a_format_version, b_format_dev_version, b_format_version, sql_compatibility。B 5.7/s1 返回无时区时间戳；需要保留偏移量时须先核对连接设置。

### curtime

- `curtime([precision])` → time without time zone。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。

### date_add

- `date_add(date,INTERVAL val unit)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。向起始日期加上间隔，核对重载的单位和目标模式。
- `date_add(expr, days)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。向起始日期加上间隔，核对重载的单位和目标模式。

### date_format

- `date_format(date, format)` → text。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。用格式字符串把日期或时间转成文本，排序时保留原生时间值。

### date_part

- `date_part(text, timestamp)` → double precision。提取指定时间分量，取月份数字时不保留年份。
- `date_part(text, interval)` → double precision。提取指定时间分量，取月份数字时不保留年份。

### date_sub

- `date_sub(date, INTERVAL val unit)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从起始日期减去间隔。
- `date_sub(expr, days)` 适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。从起始日期减去间隔。

### date_trunc

- `date_trunc(text, timestamp)` → interval / timestamp with time zone / timestamp without time zone（依输入或兼容配置）。用时间粒度截断输入。 例如 `DATE_TRUNC('month', TIMESTAMP '2025-02-24 08:30:00')` 得到 2 月 1 日零时。

### datediff

- `datediff(expr1, expr2)` → int。适用 B 兼容、b_format_version=5.7、b_format_dev_version=s1。按天计算差值，参数顺序决定符号。

### daterange

- `daterange(arg1, arg2)` → daterange。
- `daterange(arg1, arg2, text)` → daterange。

[华为云 GaussDB 集中式 V2.0-8.x · 时间/日期函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html)

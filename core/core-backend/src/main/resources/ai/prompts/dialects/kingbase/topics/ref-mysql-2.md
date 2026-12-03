# MySQL模式 · MICROSECOND（MySQL模式） 至 YEARWEEK（MySQL模式）

> 查询 KingbaseES V8 的 MySQL 兼容模式函数，包括周编号、时间戳与截取字符串时读。

本篇记录 KingbaseES V8 在 MySQL 兼容模式下的原生 SQL。
DataEase 单源默认按 PostgreSQL 生成。已知是 MySQL 模式也优先使用 PostgreSQL 写法。
PG 写法无法解决当前问题时，再核实版本与模式，考虑本篇的模式专用函数。计算字段以编辑器提供并可绑定校验的公式为准。

### MICROSECOND（MySQL模式）

`microsecond(n)`

示例 `SELECT MICROSECOND(DATE'2022-01-02') "MICROSECOND"`

### MINUTE（MySQL模式）

`minute(n)`

示例 `SELECT MINUTE(DATE'2022-01-02') "MINUTE"`

### MONTHNAME（MySQL模式）

`monthname(n)`

示例 `SELECT MONTHNAME(DATE'2022-01-02') "MONTHNAME"`

### MONTH（MySQL模式）

`month(n)`

示例 `SELECT MONTH(DATE'2022-01-02') "MONTH"`

### PERIOD_ADD（MySQL模式）

`period_add(p,n)`

示例 `SELECT PERIOD_ADD(202002,1) "PERIOD_ADD"`

### PERIOD_DIFF（MySQL模式）

`period_diff(p,n)`

示例 `SELECT PERIOD_DIFF(202002,202001) "PERIOD_DIFF"`

### QUARTER（MySQL模式）

`quarter(n)`

示例 `SELECT QUARTER(DATE'2022-01-02') "QUARTER"`

### ROW_COUNT（MySQL模式）

`ROW_COUNT()`

示例 `SELECT row_count()`

### SECOND（MySQL模式）

`second(n)`

示例 `SELECT SECOND(DATE'2022-01-02') "SECOND"`

### SEC_TO_TIME（MySQL模式）

`sec_to_time(n)`

示例 `SELECT SEC_TO_TIME(100) "SEC_TO_TIME"`

### STDDEV（MySQL模式）

`STDDEV (expr)`

示例 `SELECT stddev(id) FROM (VALUES(1),(2),(3),(100)) AS t(id)`

### SUBDATE（MySQL模式）

`subdate(n,interval)`

返回date。

示例 `SELECT SUBDATE(date'2022-03-10' , interval '2-4' year_month)`

### SUBSTRING_INDEX（MySQL模式）

`substring_index(str,delimiter,count)`

示例 `SELECT SUBSTRING_INDEX('abc,ABC,bcd,BCD','bc',2) "Substring_index"`

### SUBSTRING（MySQL模式）

`SUBSTRING`

返回text。

示例 `SELECT substring('abcd', 1)`

### SUBSTR（MySQL模式）

`substr(str { , | FROM } pos)`

示例 `SELECT substr('abcd', -1)`

### SUBTIME（MySQL模式）

`subtime(n1, n2)`

返回日期。

示例 `SELECT SUBTIME(date'2020-01-01',time'12:00:00') "SUBTIME"`

### TIMEDIFF（MySQL模式）

`timediff(n1,n2)`

示例 `SELECT TIMEDIFF(date'2020-01-01',date'2020-01-02') "TIMEDIFF"`

### TIMESTAMPADD（MySQL模式）

`timestampadd( ['] unit ['], interval, n)`

返回date。

示例 `SELECT TIMESTAMPADD(YEAR,1.2,date'2003-01-02')`

### TIMESTAMPDIFF（MySQL模式）

`timestampdiff( ['] unit ['], n1, n2)`

示例 `SELECT TIMESTAMPDIFF('year',date'2022-01-01',date'2000-01-01') "TIMESTAMPDIFF"`

### TIMESTAMP（MySQL模式）

`timestamp( n1 [ , n2] )`

示例 `SELECT TIMESTAMP(date'2020-01-01',time'1:00:00')`

### TIME_FORMAT（MySQL模式）

`time_format(time,format)`

示例 `SELECT time_format('13:56:09','%H %h %k %l %I %i %S %s %p %r %T %f')`

### TIME_TO_SEC（MySQL模式）

`TIME_TO_SEC()`

示例 `SELECT time_to_sec(time'21:30:00')`

### TIME（MySQL模式）

`time(n)`

示例 `SELECT TIME(DATE'2022-01-02')`

### TO_BASE64（MySQL模式）

`to_base64(string text)`

示例 `SELECT to_base64('abc')`

### TO_DAYS（MySQL模式）

`to_days(n)`

返回日期。

示例 `SELECT TO_DAYS(date'2020-01-01') "TO_DAYS"`

### TO_SECONDS（MySQL模式）

`to_seconds(n)`

返回日期。

示例 `SELECT TO_SECONDS(date'2020-01-01') "TO_SECONDS"`

### UNIX_TIMESTAMP（MySQL模式）

`unix_timestamp`、`unix_timestamp()` 或 `unix_timestamp(n)`。
单参数形式有 date、timestamp、time、integer、bigint、numeric 和 text 重载。

返回numeric。

示例 `SELECT UNIX_TIMESTAMP()`

### UTC_DATE（MySQL模式）

`utc_date()`

示例 `SELECT UTC_DATE() "UTC_DATE"`

### UTC_TIMESTAMP（MySQL模式）

`utc_timestamp([n])`

示例 `SELECT UTC_TIMESTAMP() "UTC_TIMESTAMP"`

### UTC_TIME（MySQL模式）

`utc_time([n])`

示例 `SELECT UTC_TIME() "UTC_TIME"`

### VALUES（MySQL模式）

`VALUES(col_name)`

### VARIANCE（MySQL模式）

`VARIANCE(expr)`

示例 `SELECT variance(id) FROM (VALUES(1),(2),(3),(100)) AS t(id)`

### WEEKDAY（MySQL模式）

`weekday(n)`

示例 `SELECT WEEKDAY(DATE'2022-01-02') "WEEKDAY"`

### WEEKOFYEAR（MySQL模式）

`weekofyear(n)`

示例 `SELECT WEEKOFYEAR(DATE'2022-01-02') "WEEKOFYEAR"`

### WEEK（MySQL模式）

`week(n [, mode])`

`mode` 指定周编号的计算规则。默认值 0 以周日为每周第一天，返回 0 至 53 的整数。下面的日期在此规则下返回 1。

示例 `SELECT WEEK(DATE'2022-01-02') "WEEK"`

### YEARWEEK（MySQL模式）

`yearweek(n [, mode])`

示例 `SELECT YEARWEEK(DATE'2022-01-02') "YEARWEEK"`

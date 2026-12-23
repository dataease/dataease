# date-time · CURRENT_DATE/CURDATE 至 YEAR

> 在 Elasticsearch SQL 8.17 查 date-time 的参数、写法或返回结果时读。

### CURRENT_DATE/CURDATE

同一函数的登记名称为 `CURRENT_DATE`、`CURDATE`、`TODAY`。

`CURRENT_DATE CURRENT_DATE() CURDATE()`

返回 date。

示例 `SELECT CURRENT_DATE AS result`

### CURRENT_TIME/CURTIME

同一函数的登记名称为 `CURRENT_TIME`、`CURTIME`。

`CURRENT_TIME CURRENT_TIME([precision]) CURTIME`

返回 time。

示例 `SELECT CURRENT_TIME AS result`

### CURRENT_TIMESTAMP

同一函数的登记名称为 `CURRENT_TIMESTAMP`、`NOW`。

`CURRENT_TIMESTAMP CURRENT_TIMESTAMP([precision])`

返回 date/time。

示例 `SELECT CURRENT_TIMESTAMP AS result`

### DATETIME_FORMAT

`DATETIME_FORMAT( date_exp/datetime_exp/time_exp, string_exp)`

返回 string。

示例 `SELECT DATETIME_FORMAT(CAST('2020-04-05' AS DATE), 'dd/MM/yyyy') AS "date"`

### DATETIME_PARSE

`DATETIME_PARSE( string_exp, string_exp)`

返回 datetime。

示例 `SELECT DATETIME_PARSE('07/04/2020 10:20:30.123', 'dd/MM/yyyy HH:mm:ss.SSS') AS "datetime"`

### DATE_ADD/DATEADD/TIMESTAMP_ADD/TIMESTAMPADD

同一函数的登记名称为 `DATEADD`、`DATE_ADD`、`TIMESTAMPADD`、`TIMESTAMP_ADD`。

`DATE_ADD( string_exp, integer_exp, datetime_exp)`

返回 datetime。

示例 `SELECT DATE_ADD('years', 10, '2019-09-04T11:22:33.000Z'::datetime) AS "+10 years"`

### DATE_DIFF/DATEDIFF/TIMESTAMP_DIFF/TIMESTAMPDIFF

同一函数的登记名称为 `DATEDIFF`、`DATE_DIFF`、`TIMESTAMPDIFF`、`TIMESTAMP_DIFF`。

`DATE_DIFF( string_exp, datetime_exp, datetime_exp)`

返回 integer。

示例 `SELECT DATE_DIFF('years', '2019-09-04T11:22:33.000Z'::datetime, '2032-09-04T22:33:11.000Z'::datetime) AS "diffInYears"`

### DATE_FORMAT

`DATE_FORMAT( date_exp/datetime_exp/time_exp, string_exp)`

返回 string。

示例 `SELECT DATE_FORMAT(CAST('2020-04-05' AS DATE), '%d/%m/%Y') AS "date"`

### DATE_PARSE

`DATE_PARSE( string_exp, string_exp)`

返回 date。

示例 `SELECT DATE_PARSE('07/04/2020', 'dd/MM/yyyy') AS "date"`

### DATE_PART/DATEPART

同一函数的登记名称为 `DATEPART`、`DATE_PART`。

`DATE_PART( string_exp, datetime_exp)`

返回 integer。

示例 `SELECT DATE_PART('year', '2019-09-22T11:22:33.123Z'::datetime) AS "years"`

### DATE_TRUNC/DATETRUNC

同一函数的登记名称为 `DATETRUNC`、`DATE_TRUNC`。

`DATE_TRUNC( string_exp, datetime_exp/interval_exp)`

返回 datetime/interval。

示例 `SELECT DATE_TRUNC('millennium', '2019-09-04T11:22:33.123Z'::datetime) AS millennium`

### DAY_NAME/DAYNAME

同一函数的登记名称为 `DAY_NAME`、`DAYNAME`。

`DAY_NAME(datetime_exp)`

返回 string。

示例 `SELECT DAY_NAME(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS day`

### DAY_OF_MONTH/DOM/DAY

同一函数的登记名称为 `DAY_OF_MONTH`、`DAYOFMONTH`、`DAY`、`DOM`。

`DAY_OF_MONTH(datetime_exp)`

返回 integer。

示例 `SELECT DAY_OF_MONTH(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS day`

### DAY_OF_WEEK/DAYOFWEEK/DOW

同一函数的登记名称为 `DAY_OF_WEEK`、`DAYOFWEEK`、`DOW`。

`DAY_OF_WEEK(datetime_exp)`

返回 integer。

示例 `SELECT DAY_OF_WEEK(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS day`

### DAY_OF_YEAR/DOY

同一函数的登记名称为 `DAY_OF_YEAR`、`DAYOFYEAR`、`DOY`。

`DAY_OF_YEAR(datetime_exp)`

返回 integer。

示例 `SELECT DAY_OF_YEAR(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS day`

### EXTRACT

`EXTRACT( datetime_function FROM datetime_exp)`

返回 integer。

示例 `SELECT EXTRACT(DAY_OF_YEAR FROM CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS day`

### FORMAT

`FORMAT( date_exp/datetime_exp/time_exp, string_exp)`

返回 string。

示例 `SELECT FORMAT(CAST('2020-04-05' AS DATE), 'dd/MM/yyyy') AS "date"`

### HOUR_OF_DAY/HOUR

同一函数的登记名称为 `HOUR_OF_DAY`、`HOUR`。

`HOUR_OF_DAY(datetime_exp)`

返回 integer。

示例 `SELECT HOUR_OF_DAY(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS hour`

### ISO_DAY_OF_WEEK/ISODAYOFWEEK/ISODOW/IDOW

同一函数的登记名称为 `ISO_DAY_OF_WEEK`、`ISODAYOFWEEK`、`ISODOW`、`IDOW`。

`ISO_DAY_OF_WEEK(datetime_exp)`

返回 integer。

示例 `SELECT ISO_DAY_OF_WEEK(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS day`

### ISO_WEEK_OF_YEAR/ISOWEEKOFYEAR/ISOWEEK/IWOY/IW

同一函数的登记名称为 `ISO_WEEK_OF_YEAR`、`ISOWEEKOFYEAR`、`ISOWEEK`、`IWOY`、`IW`。

`ISO_WEEK_OF_YEAR(datetime_exp)`

返回 integer。

示例 `SELECT ISO_WEEK_OF_YEAR(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS week`

### MINUTE_OF_DAY

`MINUTE_OF_DAY(datetime_exp)`

返回 integer。

示例 `SELECT MINUTE_OF_DAY(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS minute`

### MINUTE_OF_HOUR/MINUTE

同一函数的登记名称为 `MINUTE_OF_HOUR`、`MINUTE`。

`MINUTE_OF_HOUR(datetime_exp)`

返回 integer。

示例 `SELECT MINUTE_OF_HOUR(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS minute`

### MONTH_NAME/MONTHNAME

同一函数的登记名称为 `MONTH_NAME`、`MONTHNAME`。

`MONTH_NAME(datetime_exp)`

返回 string。

示例 `SELECT MONTH_NAME(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS month`

### MONTH_OF_YEAR/MONTH

同一函数的登记名称为 `MONTH_OF_YEAR`、`MONTH`。

`MONTH(datetime_exp)`

返回 integer。

示例 `SELECT MONTH_OF_YEAR(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS month`

### NOW

`NOW()`

返回 datetime。

示例 `SELECT NOW() AS result`

### QUARTER

`QUARTER(datetime_exp)`

返回 integer。

示例 `SELECT QUARTER(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS quarter`

### SECOND_OF_MINUTE/SECOND

同一函数的登记名称为 `SECOND_OF_MINUTE`、`SECOND`。

`SECOND_OF_MINUTE(datetime_exp)`

返回 integer。

示例 `SELECT SECOND_OF_MINUTE(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS second`

### TIME_PARSE

`TIME_PARSE( string_exp, string_exp)`

返回 time。

示例 `SELECT TIME_PARSE('10:20:30.123', 'HH:mm:ss.SSS') AS "time"`

### TODAY

`TODAY()`

返回 date。

示例 `SELECT TODAY() AS result`

### TO_CHAR

`TO_CHAR( date_exp/datetime_exp/time_exp, string_exp)`

返回 string。

示例 `SELECT TO_CHAR(CAST('2020-04-05' AS DATE), 'DD/MM/YYYY') AS "date"`

### WEEK_OF_YEAR/WEEK

同一函数的登记名称为 `WEEK_OF_YEAR`、`WEEK`。

`WEEK_OF_YEAR(datetime_exp)`

返回 integer。

示例 `SELECT WEEK(CAST('1988-01-05T09:22:10Z' AS TIMESTAMP)) AS week, ISOWEEK(CAST('1988-01-05T09:22:10Z' AS TIMESTAMP)) AS isoweek`

### YEAR

`YEAR(datetime_exp)`

返回 integer。

示例 `SELECT YEAR(CAST('2018-02-19T10:23:27Z' AS TIMESTAMP)) AS year`

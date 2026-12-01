# JDBC 转义函数：时间

> 查询 JDBC 花括号写法、核对 时间 转义名、参数或返回类型时读。

在 DataEase Calcite 1.35.40-de 直接执行以下表达式。JDBC 转义以花括号包住 fn 和调用。示例按单行常量求值，数据库身份、
当前时间以及随机值依运行环境而变。

- `{fn CURDATE()}`。例 `{fn CURDATE()}` → `随环境或求值时刻而变`（DATE）。
- `{fn CURTIME()}`。例 `{fn CURTIME()}` → `随环境或求值时刻而变`（TIME）。
- `{fn NOW()}`。例 `{fn NOW()}` → `随环境或求值时刻而变`（TIMESTAMP）。
- `{fn YEAR(date)}`。例 `{fn YEAR(DATE '2025-01-02')}` → `2025`（BIGINT）。
- `{fn QUARTER(date)}`。例 `{fn QUARTER(DATE '2025-01-02')}` → `1`（BIGINT）。
- `{fn MONTH(date)}`。例 `{fn MONTH(DATE '2025-01-02')}` → `1`（BIGINT）。
- `{fn WEEK(date)}`。例 `{fn WEEK(DATE '2025-01-02')}` → `1`（BIGINT）。
- `{fn DAYOFYEAR(date)}`。例 `{fn DAYOFYEAR(DATE '2025-01-02')}` → `2`（BIGINT）。
- `{fn DAYOFMONTH(date)}`。例 `{fn DAYOFMONTH(DATE '2025-01-02')}` → `2`（BIGINT）。
- `{fn DAYOFWEEK(date)}`。例 `{fn DAYOFWEEK(DATE '2025-01-02')}` → `5`（BIGINT）。
- `{fn HOUR(date)}`。例 `{fn HOUR(TIMESTAMP '2025-01-02 13:45:50')}` → `13`（
  BIGINT）。
- `{fn MINUTE(date)}`。例 `{fn MINUTE(TIMESTAMP '2025-01-02 13:45:50')}` → `45`（
  BIGINT）。
- `{fn SECOND(date)}`。例 `{fn SECOND(TIMESTAMP '2025-01-02 13:45:50')}` → `50`（
  BIGINT）。
- `{fn TIMESTAMPADD(timeUnit, count, datetime)}`。例
  `{fn TIMESTAMPADD(SQL_TSI_DAY, 1, TIMESTAMP '2025-01-02 13:45:50')}` →
  `2025-01-03 13:45:50`（TIMESTAMP）。
- `{fn TIMESTAMPDIFF(timeUnit, timestamp1, timestamp2)}`。例 `{fn
  TIMESTAMPDIFF(SQL_TSI_DAY, TIMESTAMP '2025-01-01 00:00:00', TIMESTAMP
  '2025-01-02 00:00:00')}` → `1`（INTEGER）。

宿主 JDBC 转义表还登记以下形式。

- `{fn TO_TIMESTAMP('2024-01-12','YYYY-MM-DD')}` 按格式把文本转为日期时间。样本校验为 DATE，
  本地计划未执行成功。
- `{fn TO_DATE('2024-01-12','YYYY-MM-DD')}` 按格式把文本转为日期。样本校验为 DATE，本地计划未执行成功。
- `{fn TO_CHAR(TIMESTAMP '2024-01-12 14:30:01','YYYY-MM-DD')}` 按格式将时间转为文本。实测得到
  `2024-01-12`（VARCHAR）。
- `{fn CONVERT_TIMEZONE('UTC','Asia/Tokyo',TIMESTAMP '2024-01-12 14:30:01')}`
  按源时区和目标时区换算时间。样本校验为 DATE，本地计划未执行成功。
- `{fn MONTHNAME(DATE '2024-01-12')}` 取月份名称。实测得到 `Jan`（VARCHAR）。
- `{fn DAYNAME(DATE '2024-01-12')}` 取星期名称。实测得到 `Fri`（VARCHAR）。

[Apache Calcite 1.35.0 JDBC 转义参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#jdbc-function-escape)
。核对日期 2026-12-01。

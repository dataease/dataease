# 类型、字面量、排序规则与显式转换

> 确认整数和小数精度、日期时区、字符集、CAST、CONVERT、JSON 或空间类型时读。

{{shared:mysql/types-literals}}

MySQL 的 BIT(M) 为 1 至 64 位。DECIMAL 最大精度为 65，最多 30 位小数。
UNSIGNED 还影响减法。整数显示宽度、ZEROFILL、非整型 UNSIGNED 等历史修饰符有弃用限制。
LONG VARBINARY 对应 MEDIUMBLOB，LONG VARCHAR 或 LONG 对应 MEDIUMTEXT。

TIME 可表示负时长，TIMESTAMP 列典型范围为 1970 至 2038 年，TIMESTAMP 字面量产生 DATETIME。
ODBC 兼容语法如 {d '2025-02-03'}、{t '12:01:02'}、{ts '2025-02-03 12:01:02'} 也可表示时间字面量。
两位年、零日期或不规范分隔符受规则、告警和 sql_mode 影响。

JSON 带原生文档类型。GEOMETRY、POINT、LINESTRING、POLYGON、MULTIPOINT、MULTILINESTRING、
MULTIPOLYGON、GEOMETRYCOLLECTION 存储空间对象并携带 SRID。MySQL 8.0 无通用 SQL 数组类型。使用 JSON
数组和 JSON_TABLE 展开。

`_utf8mb4'Cafe' COLLATE utf8mb4_0900_ai_ci` 选择字符集及比较规则。_ci/_cs
表示大小写规则，_ai/_as 表示重音规则。`_binary'ABC'` 为二进制串，`N'text'` 使用 national character set。
`CHARSET(s)` 给出字符集，`COLLATION(s)`
给出排序规则，`COERCIBILITY(s)` 数值越小则推导规则优先级越高。
`SELECT COLLATION(_utf8mb4'a' COLLATE utf8mb4_bin)` 返回 utf8mb4_bin。

CAST 还支持 CHAR[(N)] CHARACTER SET cs、NCHAR[(N)]。FLOAT、DOUBLE、REAL 从 8.0.17 起，YEAR 从 8.0.22 起。
空间目标类型从 8.0.24 起支持，受合法源和目标组合限制。表达式结果后可加 COLLATE。`BINARY expr` 自 8.0.27 弃用，用
`CAST(expr AS BINARY)`。`CAST(ts AT TIME ZONE 'UTC' AS DATETIME(6))` 自 8.0.22 起可将
TIMESTAMP 转成 UTC。也支持 '+00:00'。

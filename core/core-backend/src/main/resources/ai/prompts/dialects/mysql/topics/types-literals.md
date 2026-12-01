# 类型、字面量、排序规则与显式转换

> 确认整数和小数精度、日期时区、字符集、CAST、CONVERT、JSON 或空间类型时读。

读结构时以当前列定义为准。`TINYINT/SMALLINT/MEDIUMINT/INT(INTEGER)/BIGINT` 分别占 1/2/3/4/8 字节，
UNSIGNED 影响范围和减法。BOOL、BOOLEAN 为 TINYINT(1) 别名，TRUE/FALSE 为 1/0。BIT(M) 为 1 到 64 位。
`DECIMAL(M,D)`、DEC、NUMERIC、FIXED 属精确小数，M 最大 65、D 最大 30。FLOAT、DOUBLE、DOUBLE
PRECISION 为近似数，REAL 默认 DOUBLE，REAL_AS_FLOAT 时为 FLOAT。整数显示宽度、ZEROFILL、非整型
UNSIGNED 等历史修饰符有弃用限制。金额用 DECIMAL，如 `CAST('12.340' AS DECIMAL(9,2))` 返回 12.34。
数据类型别名如 INT1/INT2/INT3/INT4/INT8 分别对应上述五种整数宽度，MIDDLEINT 即 MEDIUMINT，
FLOAT4/FLOAT8 分别对应 FLOAT/DOUBLE。LONG VARBINARY 对应 MEDIUMBLOB，LONG VARCHAR 或 LONG
对应 MEDIUMTEXT。

`DATE` 是日历日，`TIME(fsp)` 可表示负时长，`DATETIME(fsp)` 保存日历日期时间，`TIMESTAMP(fsp)`
经过连接时区转换，典型范围为 1970 至 2038 年，`YEAR` 表示年份。小数秒精度 fsp 为 0 至 6。`DATE '2025-02-03'`、
`TIME '12:01:02'` 与 `TIMESTAMP '2025-02-03 12:01:02'` 为显式时间字面量。后一形式产生 DATETIME。
ODBC 兼容语法如 {d '2025-02-03'}、{t '12:01:02'}、{ts '2025-02-03 12:01:02'} 也可表示时间字面量。
两位年、零日期或不规范分隔符受规则、告警和 sql_mode 影响。

CHAR/VARCHAR、TINYTEXT/TEXT/MEDIUMTEXT/LONGTEXT 为文本类型。CHARACTER、CHARACTER VARYING、
NCHAR、NVARCHAR、NATIONAL CHAR/VARCHAR 为相关标准写法。BINARY/VARBINARY、
TINYBLOB/BLOB/MEDIUMBLOB/LONGBLOB 按字节处理。ENUM 为单一枚举、SET 为多个成员。数字上下文可触发枚举位置或位掩码。
JSON 带原生文档类型。GEOMETRY、POINT、LINESTRING、POLYGON、MULTIPOINT、MULTILINESTRING、
MULTIPOLYGON、GEOMETRYCOLLECTION 存储空间对象并携带 SRID。MySQL 8.0 无通用 SQL 数组类型。使用 JSON
数组和 JSON_TABLE 展开。

字符串用单引号，内嵌引号写两次。`_utf8mb4'Cafe' COLLATE utf8mb4_0900_ai_ci` 选择字符集及比较规则。_ci/_cs
表示大小写规则，_ai/_as 表示重音规则。`_binary'ABC'` 为二进制串，`N'text'` 使用 national character set。
十六进制 `X'0F'`、`0x0F` 和位串 `b'101'`、`0b101` 的数值/字节含义取决于上下文。整数字面量、点小数、指数（如
1e2）分别进入整数、精确数、近似数运算。NULL 表示未知，空串与 0 各自是已知值。`CHARSET(s)` 给出字符集，`COLLATION(s)`
给出排序规则，`COERCIBILITY(s)` 数值越小则推导规则优先级越高。
`SELECT COLLATION(_utf8mb4'a' COLLATE utf8mb4_bin)` 返回 utf8mb4_bin。

`CAST(x AS target)` 与 `CONVERT(x,target)` 产生该目标类型。可选 BINARY[(N)]、CHAR[(N)]
[CHARACTER SET cs]、NCHAR[(N)]、DATE、DATETIME[(fsp)]、TIME[(fsp)]、DECIMAL[(M[,D])]、
SIGNED [INTEGER]、UNSIGNED [INTEGER]、JSON、FLOAT[(p)]、DOUBLE、REAL、YEAR，以及 8.0.24+
支持的空间目标类型。FLOAT、DOUBLE、REAL 从 8.0.17 起，YEAR 从 8.0.22 起。空间转换受合法源/目标组合限制。
`CONVERT(s USING utf8mb4)` 进行字符转码。表达式结果后可加 COLLATE。`BINARY expr` 自 8.0.27 弃用，用
`CAST(expr AS BINARY)`。`CAST(ts AT TIME ZONE 'UTC' AS DATETIME(6))` 自 8.0.22 起可将
TIMESTAMP 转成 UTC。也支持 '+00:00'。`CAST(... AS type ARRAY)` 为多值索引用的建索引表达式。普通 SELECT
读 JSON 数组用 JSON_TABLE。混合数字与字符比较可能转成近似数，例如标识码用同类型比较以保留前导零。

MySQL 8.0.46 · 2026-12-01。
[data-types](https://dev.mysql.com/doc/refman/8.0/en/data-types.html)
[other-vendor-data-types](https://dev.mysql.com/doc/refman/8.0/en/other-vendor-data-types.html)
[literals](https://dev.mysql.com/doc/refman/8.0/en/literals.html)
[cast-functions](https://dev.mysql.com/doc/refman/8.0/en/cast-functions.html)
[type-conversion](https://dev.mysql.com/doc/refman/8.0/en/type-conversion.html)
[charset-collation-coercibility](https://dev.mysql.com/doc/refman/8.0/en/charset-collation-coercibility.html)

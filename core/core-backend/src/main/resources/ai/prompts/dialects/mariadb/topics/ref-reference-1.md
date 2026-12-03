# 版本扩展与别名 · != 至 ST_MULTIPOINTFROMWKB

> 在 MariaDB 查算术和模式别名、SHA 散列摘要、几何构造或版本扩展的实际写法时读。

### !=

`a != b` 或 `a <> b` 比较两值是否不等；含 NULL 的普通比较得到 NULL。

示例 `SELECT 1 != 2` 返回 1。

### %

`a % b` 求余数。示例 `SELECT 7 % 3` 返回 1。

### *

`a * b` 求积。示例 `SELECT 7 * 3` 返回 21。

### +

`a + b` 求和。示例 `SELECT 7 + 3` 返回 10。

### -

`a - b` 求差。示例 `SELECT 7 - 3` 返回 4。

### /

`a / b` 做除法。示例 `SELECT 7 / 2` 返回 3.5。整数商另用 DIV。

### :=

`@variable := expression` 给会话变量赋值，会改变会话状态。分析查询可直接返回表达式并用 AS 指定列名。

### CASE

按值匹配写 `CASE value WHEN candidate THEN result [ELSE fallback] END`，
按条件匹配写 `CASE WHEN condition THEN result [ELSE fallback] END`。

示例 `SELECT CASE 1 WHEN 1 THEN 'one' WHEN 2 THEN 'two' ELSE 'more' END`

### CHARACTER_LENGTH

`CHARACTER_LENGTH(s)`

CHAR_LENGTH 的别名，返回字符数。

### CONCAT_OPERATOR_ORACLE

`CONCAT_OPERATOR_ORACLE(s1,s2)` 使用 Oracle 兼容拼接。
`CONCAT_OPERATOR_ORACLE(NULL,'b')` 返回 b。

### FORMAT_BYTES

把字节数转换为带单位的文本。

示例 `SELECT FORMAT_BYTES(1000), FORMAT_BYTES(1024)` 分别返回 1000 bytes 和 1.00 KiB。

### JSON_KEY_VALUE

`JSON_KEY_VALUE(document, path)`

提取指定 JSON 对象成员的键和值。

示例 `SELECT JSON_KEY_VALUE('[[1, {"key1":"val1", "key2":"val2"}, 3], 2, 3]', '$[0][1]')`

### LASTVAL

`LASTVAL(sequence_name)` 或 `PREVIOUS VALUE FOR sequence_name` 读取本连接上次从该序列取得的值。
需要序列已存在且有 SELECT 权限。当前会话尚未取值时返回 NULL。

### LPAD_ORACLE

`LPAD_ORACLE(s,len,pad)` 从左边补齐字符。示例 `LPAD_ORACLE('X',3,'.')` 返回 ..X。

### LTRIM_ORACLE

`LTRIM_ORACLE(s)` 删除左侧空格。示例 `LTRIM_ORACLE('  X')` 返回 X。

### MBRCOVEREDBY

`MBRCoveredBy(g1, g2)`

### MBREQUALS

`MBREqual(g1,g2) MBREquals(g1,g2)`

### MEDIAN

`MEDIAN(amount) OVER (PARTITION BY team)`

按分区返回中位数；保留明细行。

示例 `SELECT name, median(star_rating) OVER (PARTITION BY name) FROM book_rating`

### MONTHS_BETWEEN

`MONTHS_BETWEEN(d1,d2)`

返回月份差，是否出现小数依日期是否同一日或均为月末决定。

### REPLACE_ORACLE

`REPLACE_ORACLE(s,from_str,to_str)` 替换文本。示例 `REPLACE_ORACLE('abc','b','x')` 返回 axc。

### RLIKE

`expr REGEXP pat, expr RLIKE pat`

### RPAD_ORACLE

`RPAD_ORACLE(s,len,pad)` 从右边补齐字符。示例 `RPAD_ORACLE('X',3,'.')` 返回 X..。

### RTRIM_ORACLE

`RTRIM_ORACLE(s)` 删除右侧空格。示例 `RTRIM_ORACLE('X  ')` 返回 X。

### SCHEMAS

查当前默认数据库使用 `SCHEMA()` 或 `DATABASE()`，未选库时返回 NULL。
注册表中的复数名 SCHEMAS 在 13.0.2 默认模式下直接写 SCHEMAS() 会报语法错误。

### SHA

`SHA(str)` 是 SHA1 的别名，返回 40 位十六进制摘要文本；输入 SQL NULL 时返回 NULL。

示例 `SELECT SHA('abc')` 返回 a9993e364706816aba3e25717850c26c9cd0d89d。

### ST_COLLECT

`ST_COLLECT(geom)`

按组收集几何对象，返回几何集合。

示例 `SELECT ST_EQUALS( (SELECT ST_COLLECT( location ) AS t FROM t1), ST_GEOMFROMTEXT('MULTIPOINT(0 0,0 0,1 0,2 0,3 0) ',4326)) AS equals`

### ST_GEOHASH

`ST_GeoHash(longitude, latitude, max_length) ST_GeoHash(point, max_length)`

示例 `SELECT ST_GeoHash(ST_GeomFromText('POINT(1 1)'),15), ST_GeoHash(0,30,15)`

### ST_ISVALID

`ST_IsValid(g)`

示例 `SELECT ST_IsValid(ST_GeomFromText('LINESTRING (0 0, 1 1)'))`

### ST_LATFROMGEOHASH

`ST_LatFromGeoHash(geohash)`

示例 `SELECT ST_LatFromGeoHash('zzzzzzzzz'), ST_LatFromGeoHash('xvrfxvrfxvrfxvr')`

### ST_LONGFROMGEOHASH

`ST_LongFromGeoHash(geohash)`

示例 `SELECT ST_LongFromGeoHash('zzzzzzzzz'), ST_LongFromGeoHash('sj248j248j248j2')`

### ST_MLINEFROMTEXT

`ST_MLineFromText(wkt[,srid])`

### ST_MLINEFROMWKB

`ST_MLineFromWKB(wkb[,srid])`

### ST_MPOINTFROMTEXT

`ST_MPointFromText(wkt[,srid])`

### ST_MPOINTFROMWKB

`ST_MPointFromWKB(wkb[,srid])`

### ST_MPOLYFROMTEXT

`ST_MPolyFromText(wkt[,srid])`

### ST_MPOLYFROMWKB

`ST_MPolyFromWKB(wkb[,srid])`

### ST_MULTILINESTRINGFROMTEXT

`ST_MultiLineStringFromText(wkt[,srid])`

### ST_MULTILINESTRINGFROMWKB

`ST_MultiLineStringFromWKB(wkb[,srid])`

### ST_MULTIPOINTFROMTEXT

`ST_MultiPointFromText(wkt[,srid])`

### ST_MULTIPOINTFROMWKB

`ST_MultiPointFromWKB(wkb[,srid])`

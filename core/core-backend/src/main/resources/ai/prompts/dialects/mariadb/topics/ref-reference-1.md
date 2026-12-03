# 版本扩展与别名 · != 至 ST_MULTIPOINTFROMWKB

> 在 MariaDB 13.0.2 查 版本扩展与别名 的参数、写法或返回结果时读。

### !=

`<>, !=`

示例 `SELECT (t1.a, t1.b) != (t2.x, t2.y) FROM t1 INNER JOIN t2`

### %

`<>, !=`

示例 `SELECT (t1.a, t1.b) != (t2.x, t2.y) FROM t1 INNER JOIN t2`

### *

`<>, !=`

示例 `SELECT (t1.a, t1.b) != (t2.x, t2.y) FROM t1 INNER JOIN t2`

### +

`<>, !=`

示例 `SELECT (t1.a, t1.b) != (t2.x, t2.y) FROM t1 INNER JOIN t2`

### -

`<>, !=`

示例 `SELECT (t1.a, t1.b) != (t2.x, t2.y) FROM t1 INNER JOIN t2`

### /

`<>, !=`

示例 `SELECT (t1.a, t1.b) != (t2.x, t2.y) FROM t1 INNER JOIN t2`

### :=

`<>, !=`

示例 `SELECT (t1.a, t1.b) != (t2.x, t2.y) FROM t1 INNER JOIN t2`

### CASE

`CASE value WHEN [compare_value] THEN result [WHEN [compare_value] THEN result ...] [ELSE result] END CASE WHEN [condition] THEN result [WHEN [condition] THEN result ...] [ELSE result] END`

示例 `SELECT CASE 1 WHEN 1 THEN 'one' WHEN 2 THEN 'two' ELSE 'more' END`

### CHARACTER_LENGTH

`CHARACTER_LENGTH(s)`

CHAR_LENGTH 的别名，返回字符数。

### CONCAT_OPERATOR_ORACLE

`CONCAT_OPERATOR_ORACLE（CONCAT 的别名）`

### FORMAT_BYTES

`FORMAT_BYTES(count)`

把字节数转换为人类可读的大小文本，如 FORMAT_BYTES(1024) 返回 1.00 KiB。

示例 `SELECT FORMAT_BYTES(1000)FORMAT_BYTES(1024)`

### JSON_KEY_VALUE

`JSON_KEY_VALUE(document, path)`

提取指定 JSON 对象成员的键和值。

示例 `SELECT JSON_KEY_VALUE('[[1, {"key1":"val1", "key2":"val2"}, 3], 2, 3]', '$[0][1]')`

### LASTVAL

`PREVIOUS VALUE FOR sequence_name`

示例 `SELECT PREVIOUS VALUE FOR s`

### LPAD_ORACLE

`LPAD_ORACLE（LPAD 的别名）`

### LTRIM_ORACLE

`LTRIM_ORACLE（LTRIM 的别名）`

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

`REPLACE [LOW_PRIORITY | DELAYED]`

Oracle 兼容语义，特别留意空字符串与 NULL。

### RLIKE

`expr REGEXP pat, expr RLIKE pat`

### RPAD_ORACLE

`RPAD_ORACLE（RPAD 的别名）`

### RTRIM_ORACLE

`RTRIM_ORACLE（RTRIM 的别名）`

### SCHEMAS

`SCHEMAS()`

DATABASE() 的别名，返回当前默认数据库名；未选择数据库时返回 NULL。

### SHA

`SHA(str)`

SHA1 的别名，返回摘要的十六进制文本。

示例 `SELECT SHA1('some boring text')`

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

`ST_GeomFromText(wkt[,srid]) ST_GeometryFromText(wkt[,srid]) GeomFromText(wkt[,srid]) GeometryFromText(wkt[,srid]) ST_MultiLineStringFromText(wkt[,srid]) ST_MLineFromText(wkt[,srid]) ST_MPointFromText(wkt[,srid]) ST_MultiPointFromText(wkt[,srid])`

### ST_MLINEFROMWKB

`ST_GeomFromWKB(wkb[,srid]) ST_GeometryFromWKB(wkb[,srid]) GeomFromWKB(wkb[,srid]) GeometryFromWKB(wkb[,srid])`

### ST_MPOINTFROMTEXT

`ST_GeomFromText(wkt[,srid]) ST_GeometryFromText(wkt[,srid]) GeomFromText(wkt[,srid]) GeometryFromText(wkt[,srid]) ST_MultiLineStringFromText(wkt[,srid]) ST_MLineFromText(wkt[,srid]) ST_MPointFromText(wkt[,srid]) ST_MultiPointFromText(wkt[,srid])`

### ST_MPOINTFROMWKB

`ST_GeomFromWKB(wkb[,srid]) ST_GeometryFromWKB(wkb[,srid]) GeomFromWKB(wkb[,srid]) GeometryFromWKB(wkb[,srid])`

### ST_MPOLYFROMTEXT

`ST_GeomFromText(wkt[,srid]) ST_GeometryFromText(wkt[,srid]) GeomFromText(wkt[,srid]) GeometryFromText(wkt[,srid]) ST_MultiLineStringFromText(wkt[,srid]) ST_MLineFromText(wkt[,srid]) ST_MPointFromText(wkt[,srid]) ST_MultiPointFromText(wkt[,srid])`

### ST_MPOLYFROMWKB

`ST_GeomFromWKB(wkb[,srid]) ST_GeometryFromWKB(wkb[,srid]) GeomFromWKB(wkb[,srid]) GeometryFromWKB(wkb[,srid])`

### ST_MULTILINESTRINGFROMTEXT

`ST_GeomFromText(wkt[,srid]) ST_GeometryFromText(wkt[,srid]) GeomFromText(wkt[,srid]) GeometryFromText(wkt[,srid]) ST_MultiLineStringFromText(wkt[,srid]) ST_MLineFromText(wkt[,srid]) ST_MPointFromText(wkt[,srid]) ST_MultiPointFromText(wkt[,srid])`

### ST_MULTILINESTRINGFROMWKB

`ST_GeomFromWKB(wkb[,srid]) ST_GeometryFromWKB(wkb[,srid]) GeomFromWKB(wkb[,srid]) GeometryFromWKB(wkb[,srid])`

### ST_MULTIPOINTFROMTEXT

`ST_GeomFromText(wkt[,srid]) ST_GeometryFromText(wkt[,srid]) GeomFromText(wkt[,srid]) GeometryFromText(wkt[,srid]) ST_MultiLineStringFromText(wkt[,srid]) ST_MLineFromText(wkt[,srid]) ST_MPointFromText(wkt[,srid]) ST_MultiPointFromText(wkt[,srid])`

### ST_MULTIPOINTFROMWKB

`ST_GeomFromWKB(wkb[,srid]) ST_GeometryFromWKB(wkb[,srid]) GeomFromWKB(wkb[,srid]) GeometryFromWKB(wkb[,srid])`

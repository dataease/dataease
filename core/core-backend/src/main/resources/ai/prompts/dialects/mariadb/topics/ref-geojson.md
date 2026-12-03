# GeoJSON · ST_AsGeoJSON 至 ST_GeomFromGeoJSON

> 在 MariaDB 13.0.2 以 GeoJSON 交换地理坐标，或在 JSON 文本与几何值之间转换时读。

### ST_AsGeoJSON

`ST_AsGeoJSON(g[, max_decimals[, options]])`

该示例返回 `{"type": "Point", "coordinates": [5.3, 7.2]}`。

示例 `SELECT ST_AsGeoJSON(ST_GeomFromText('POINT(5.3 7.2)'))`

### ST_GeomFromGeoJSON

`ST_GeomFromGeoJSON(g[, option])`

读取 GeoJSON 几何。
例如 `ST_AsText(ST_GeomFromGeoJSON('{"type":"Point","coordinates":[2,4]}'))`
返回 POINT(2 4)。

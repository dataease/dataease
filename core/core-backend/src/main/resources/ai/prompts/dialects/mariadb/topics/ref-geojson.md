# GeoJSON · ST_AsGeoJSON 至 ST_GeomFromGeoJSON

> 在 MariaDB 13.0.2 查 GeoJSON 的参数、写法或返回结果时读。

### ST_AsGeoJSON

`ST_AsGeoJSON(g[, max_decimals[, options]])`

该示例返回 `{"type": "Point", "coordinates": [5.3, 7.2]}`。

示例 `SELECT ST_AsGeoJSON(ST_GeomFromText('POINT(5.3 7.2)'))`

### ST_GeomFromGeoJSON

`ST_GeomFromGeoJSON(g[, option])`

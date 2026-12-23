# Spatial · ST_XMax 至 SupportsBBox

> 在 Amazon Redshift 查 Spatial 的参数、写法或返回结果时读。

### ST_XMax

`ST_XMax( geom )`

示例 `SELECT ST_XMax(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'))`

### ST_XMin

`ST_XMin( geom )`

示例 `SELECT ST_XMin(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'))`

### ST_Y

`ST_Y( point )`

示例 `SELECT ST_Y(ST_Point(1,2))`

### ST_YMax

`ST_YMax( geom )`

示例 `SELECT ST_YMax(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'))`

### ST_YMin

`ST_YMin( geom )`

示例 `SELECT ST_YMin(ST_GeomFromText('LINESTRING(77.29 29.07,77.42 29.26,77.27 29.31,77.29 29.07)'))`

### ST_Z

`ST_Z( point )`

示例 `SELECT ST_Z(ST_GeomFromEWKT('POINT Z (1 2 3)'))`

### ST_ZMax

`ST_ZMax( geom )`

示例 `SELECT ST_ZMax(ST_GeomFromEWKT('LINESTRING Z (0 1 2, 3 4 5, 6 7 8)'))`

### ST_ZMin

`ST_ZMin( geom )`

示例 `SELECT ST_ZMin(ST_GeomFromEWKT('LINESTRING Z (0 1 2, 3 4 5, 6 7 8)'))`

### SupportsBBox

`SupportsBBox( geom )`

返回 BOOLEAN。

示例 `SELECT SupportsBBox(AddBBox(ST_GeomFromText('POLYGON((0 0,1 0,0 1,0 0))')))`

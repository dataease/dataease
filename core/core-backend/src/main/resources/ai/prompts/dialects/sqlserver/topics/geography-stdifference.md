# 地球表面空间类型 geography 的方法（STDifference 至 STSrid）

> 在 geography 上构造、读取坐标、测距、分析相交关系、几何形状或空间聚合时读。

```sql
SELECT geography::Point(30,120,4326).STDistance(geography::Point(30,120,4326)) AS distance
```

结果为 0。Point 的参数为纬度、经度。WKT POINT 坐标顺序为经度、纬度。两实例进行空间运算时先核对 SRID。静态方法通过类型名与 :: 调用，实例方法或属性通过点号调用，保留方法大小写。

## STDifference

`spatial_value.STDifference ( other_geography )`

分别返回左侧差集、交集、对称差集与并集的几何对象。 返回类型 geography。

## STDimension

`spatial_value.STDimension ( )`

返回拓扑维数，点为 0、线为 1、面为 2。 返回类型 int。

## STDisjoint

`spatial_value.STDisjoint ( other_geography )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STDistance

`spatial_value.STDistance ( other_geography )`

分别计算面积、长度和到另一个实例的最短距离。度量单位受 SRID 影响。 返回类型 float。

## STEndPoint

`spatial_value.STEndPoint ( )`

返回曲线的终点或起点。 返回类型 geography。

## STEquals

`spatial_value.STEquals ( other_geography )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STGeomCollFromText

`geography::STGeomCollFromText ( 'geometrycollection_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STGeomCollFromWKB

`geography::STGeomCollFromWKB ( 'WKB_geometrycollection' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STGeometryN

`spatial_value.STGeometryN ( expression )`

取第 n 个曲线段、子几何或点。计数从 1 开始。 返回类型 geography。

## STGeometryType

`spatial_value.STGeometryType ( )`

判断或返回空间实例的 OGC 类型。 返回类型 nvarchar(4000)。

## STGeomFromText

`geography::STGeomFromText ( 'geography_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。

## STGeomFromWKB

`geography::STGeomFromWKB ( 'WKB_geography' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STIntersection

`spatial_value.STIntersection ( other_geography )`

分别返回左侧差集、交集、对称差集与并集的几何对象。 返回类型 geography。

## STIntersects

`spatial_value.STIntersects ( other_geography )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STIsClosed

`spatial_value.STIsClosed ( )`

判断是否闭合、为空、构成环或为简单形状，返回 bit。 返回类型 bit。

## STIsEmpty

`spatial_value.STIsEmpty ( )`

判断是否闭合、为空、构成环或为简单形状，返回 bit。 返回类型 bit。

## STIsValid

`spatial_value.STIsValid ( )`

检查有效性、读取原因或产生修复后的形状。修复可能影响类型及坐标。 返回类型 bit。

## STLength

`spatial_value.STLength ( )`

分别计算面积、长度和到另一个实例的最短距离。度量单位受 SRID 影响。 返回类型 float。

## STLineFromText

`geography::STLineFromText ( 'linestring_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STLineFromWKB

`geography::STLineFromWKB ( 'WKB_linestring' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STMLineFromText

`geography::STMLineFromText ( 'multilinestring_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STMLineFromWKB

`geography::STMLineFromWKB ( 'WKB_multilinestring' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STMPointFromText

`geography::STMPointFromText ( 'multipoint_tagged_text', SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STMPointFromWKB

`geography::STMPointFromWKB ( 'WKB_multipoint' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STMPolyFromText

`geography::STMPolyFromText ( 'multipolygon_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STMPolyFromWKB

`geography::STMPolyFromWKB ( 'WKB_multipolygon' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STNumCurves

`spatial_value.STNumCurves()`

返回曲线数、几何元素数或顶点数。 返回类型 geography。

## STNumGeometries

`spatial_value.STNumGeometries ( )`

返回曲线数、几何元素数或顶点数。 返回类型 int。

## STNumPoints

`spatial_value.STNumPoints ( )`

返回曲线数、几何元素数或顶点数。 返回类型 int。

## STOverlaps

`spatial_value.STOverlaps ( other_geography )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STPointFromText

`geography::STPointFromText ( 'point_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STPointFromWKB

`geography::STPointFromWKB ( 'WKB_point' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STPointN

`spatial_value.STPointN ( expression )`

取第 n 个曲线段、子几何或点。计数从 1 开始。 返回类型 geography。

## STPolyFromText

`geography::STPolyFromText ( 'polygon_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STPolyFromWKB

`geography::STPolyFromWKB ( 'WKB_polygon' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geography。

## STSrid

`spatial_value.STSrid`

读取空间参考标识符。 返回类型 int。

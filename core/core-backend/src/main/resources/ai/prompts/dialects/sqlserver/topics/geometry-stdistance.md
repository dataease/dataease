# 二维平面空间类型 geometry 的方法（STDistance 至 STPointN）

> 在 geometry 上构造、读取坐标、测距、分析相交关系、几何形状或空间聚合时读。

```sql
SELECT geometry::Point(0,0,0).STDistance(geometry::Point(3,4,0)) AS distance
```

结果为 5，距离单位由坐标系决定。两实例进行空间运算时先核对 SRID。静态方法通过类型名与 :: 调用，实例方法或属性通过点号调用，保留方法大小写。

## STDistance

`spatial_value.STDistance ( other_geometry )`

分别计算面积、长度和到另一个实例的最短距离。度量单位受 SRID 影响。 返回类型 float。

## STEndpoint

`spatial_value.STEndPoint ( )`

返回曲线的终点或起点。 返回类型 geometry。

## STEnvelope

`spatial_value.STEnvelope ( )`

计算整体外包范围。Aggregate 接收一组空间值。 返回类型 geometry。

## STEquals

`spatial_value.STEquals ( other_geometry )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STExteriorRing

`spatial_value.STExteriorRing ( )`

计算环数或返回指定的内环、外环，索引从 1 开始。 返回类型 geometry。

## STGeomCollFromText

`geometry::STGeomCollFromText ( 'geometrycollection_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STGeomCollFromWKB

`geometry::STGeomCollFromWKB ( 'WKB_geometrycollection' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STGeometryN

`spatial_value.STGeometryN ( expression )`

取第 n 个曲线段、子几何或点。计数从 1 开始。 返回类型 geometry。

## STGeometryType

`spatial_value.STGeometryType ( )`

判断或返回空间实例的 OGC 类型。 返回类型 nvarchar(4000)。

## STGeomFromText

`geometry::STGeomFromText ( 'geometry_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STGeomFromWKB

`geometry::STGeomFromWKB ( 'WKB_geometry' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STInteriorRingN

`spatial_value.STInteriorRingN ( expression )`

计算环数或返回指定的内环、外环，索引从 1 开始。 返回类型 geometry。

## STIntersection

`spatial_value.STIntersection ( other_geometry )`

分别返回左侧差集、交集、对称差集与并集的几何对象。 返回类型 geometry。

## STIntersects

`spatial_value.STIntersects ( other_geometry )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STIsClosed

`spatial_value.STIsClosed ( )`

判断是否闭合、为空、构成环或为简单形状，返回 bit。 返回类型 bit。

## STIsEmpty

`spatial_value.STIsEmpty ( )`

判断是否闭合、为空、构成环或为简单形状，返回 bit。 返回类型 bit。

## STIsRing

`spatial_value.STIsRing ( )`

判断是否闭合、为空、构成环或为简单形状，返回 bit。 返回类型 bit。

## STIsSimple

`spatial_value.STIsSimple ( )`

判断是否闭合、为空、构成环或为简单形状，返回 bit。 返回类型 bit。

## STIsValid

`spatial_value.STIsValid ( )`

检查有效性、读取原因或产生修复后的形状。修复可能影响类型及坐标。 返回类型 bit。

## STLength

`spatial_value.STLength ( )`

分别计算面积、长度和到另一个实例的最短距离。度量单位受 SRID 影响。 返回类型 float。

## STLineFromText

`geometry::STLineFromText ( 'linestring_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STLineFromWKB

`geometry::STLineFromWKB ( 'WKB_linestring' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STMLineFromText

`geometry::STMLineFromText ( 'multilinestring_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STMLineFromWKB

`geometry::STMLineFromWKB ( 'WKB_multilinestring' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STMPointFromText

`geometry::STMPointFromText ( 'multipoint_tagged_text', SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STMPointFromWKB

`geometry::STMPointFromWKB ( 'WKB_multipoint' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STMPolyFromText

`geometry::STMPolyFromText ( 'multipolygon_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STMPolyFromWKB

`geometry::STMPolyFromWKB ( 'WKB_multipolygon' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STNumCurves

`spatial_value.STNumCurves()`

返回曲线数、几何元素数或顶点数。 返回类型 geometry。

## STNumGeometries

`spatial_value.STNumGeometries ( )`

返回曲线数、几何元素数或顶点数。 返回类型 int。

## STNumInteriorRing

`spatial_value.STNumInteriorRing ( )`

计算环数或返回指定的内环、外环，索引从 1 开始。 返回类型 int。

## STNumPoints

`spatial_value.STNumPoints ( )`

返回曲线数、几何元素数或顶点数。 返回类型 int。

## STOverlaps

`spatial_value.STOverlaps ( other_geometry )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STPointFromText

`geometry::STPointFromText ( 'point_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STPointFromWKB

`geometry::STPointFromWKB ( 'WKB_point' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STPointN

`spatial_value.STPointN ( expression )`

取第 n 个曲线段、子几何或点。计数从 1 开始。 返回类型 geometry。

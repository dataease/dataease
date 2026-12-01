# 二维平面空间类型 geometry 的方法（AsBinaryZM 至 STDisjoint）

> 在 geometry 上构造、读取坐标、测距、分析相交关系、几何形状或空间聚合时读。

```sql
SELECT geometry::Point(0,0,0).STDistance(geometry::Point(3,4,0)) AS distance
```

结果为 5，距离单位由坐标系决定。两实例进行空间运算时先核对 SRID。静态方法通过类型名与 :: 调用，实例方法或属性通过点号调用，保留方法大小写。

## AsBinaryZM

`spatial_value.AsBinaryZM()`

按 WKB 或 WKT 序列化空间值，并保留 Z/M 坐标。 返回类型 varbinary(max)。

## AsGml

`spatial_value.AsGml ( )`

转换为 Geography Markup Language XML。 返回类型 xml。

## AsTextZM

`spatial_value.AsTextZM ()`

按 WKB 或 WKT 序列化空间值，并保留 Z/M 坐标。 返回类型 nvarchar(max)。

## BufferWithCurves

`spatial_value.BufferWithCurves ( distance )`

返回距原形状小于等于给定距离的缓冲区。BufferWithCurves 可保留圆弧。 返回类型 geometry。

## BufferWithTolerance

`spatial_value.BufferWithTolerance ( distance, tolerance, relative )`

按距离和绝对或相对容差构造缓冲区。 返回类型 geometry。

## CollectionAggregate

`geometry::CollectionAggregate ( geometry_operand )`

把一组空间对象合并成 GeometryCollection。 返回类型 geometry。

## ConvexHullAggregate

`geometry::ConvexHullAggregate ( geometry_operand )`

返回输入对象的凸包。Aggregate 在多行上聚合。 返回类型 geometry。

## CurveToLineWithTolerance

`spatial_value.CurveToLineWithTolerance ( tolerance, relative )`

将含曲线的几何形状线性化。 返回类型 geometry。

## EnvelopeAggregate

`geometry::EnvelopeAggregate ( geometry_operand )`

计算整体外包范围。Aggregate 接收一组空间值。 返回类型 geometry。

## Filter

`spatial_value.Filter ( other_geometry )`

快速判断是否可能相交。需要确切结果时使用 STIntersects。 返回类型 bit。

## GeomFromGml

`geometry::GeomFromGml ( GML_input, SRID )`

由 GML 与 SRID 构造空间实例。 返回类型 geometry。

## HasM

`spatial_value.HasM`

判断实例是否含 M 度量或 Z 高程。 返回类型 bit。

## HasZ

`spatial_value.HasZ`

判断实例是否含 M 度量或 Z 高程。 返回类型 bit。

## InstanceOf

`spatial_value.InstanceOf (geometry_type )`

判断或返回空间实例的 OGC 类型。 返回类型 bit。

## IsNull

`spatial_value.IsNull`

判断 SQL NULL 或返回空引用。另用 STIsEmpty 判断空形状。 返回类型 bit。 示例 `IsNull(CAST(NULL AS int), 7)`。

## IsValidDetailed

`spatial_value.IsValidDetailed()`

检查有效性、读取原因或产生修复后的形状。修复可能影响类型及坐标。 返回类型 nvarchar(max)。

## M

`spatial_value.M`

取点附带的测量或高程坐标，未提供相应坐标时返回 NULL。 返回类型 float。

## MakeValid

`spatial_value.MakeValid ()`

检查有效性、读取原因或产生修复后的形状。修复可能影响类型及坐标。 返回类型 geometry。

## MinDbCompatibilityLevel

`spatial_value.MinDbCompatibilityLevel ( )`

返回存储或使用该对象需要的最低数据库兼容级别。 返回类型 int。

## Null

`geometry::Null`

判断 SQL NULL 或返回空引用。另用 STIsEmpty 判断空形状。 返回类型 geometry。

## Parse

`geometry::Parse ( 'geometry_tagged_text' )`

在空间实例与其文本表示之间转换。 返回类型 geometry。

## Point

`geometry::Point ( X, Y, SRID )`

按两个坐标及 SRID 构造一个点。geometry 使用 x,y。geography 使用纬度、经度。 返回类型 geometry。

## Reduce

`spatial_value.Reduce ( tolerance )`

按给定容差减少描述形状所用的点。 返回类型 geometry。

## ShortestLineTo

`spatial_value.ShortestLineTo ( geometry_other )`

返回连接两个实例的最短线段。 返回类型 geometry。

## STArea

`spatial_value.STArea ( )`

分别计算面积、长度和到另一个实例的最短距离。度量单位受 SRID 影响。 返回类型 float。

## STAsBinary

`spatial_value.STAsBinary ( )`

序列化为 OGC WKB 或 WKT。要保留 Z/M，选 AsBinaryZM 或 AsTextZM。 返回类型 varbinary(max)。

## STAsText

`spatial_value.STAsText ( )`

序列化为 OGC WKB 或 WKT。要保留 Z/M，选 AsBinaryZM 或 AsTextZM。 返回类型 nvarchar(max)。

## STBoundary

`spatial_value.STBoundary ( )`

分别返回集合的边界或平面形状的几何质心。 返回类型 geometry。

## STBuffer

`spatial_value.STBuffer ( distance )`

返回距原形状小于等于给定距离的缓冲区。BufferWithCurves 可保留圆弧。 返回类型 geometry。

## STCentroid

`spatial_value.STCentroid ( )`

分别返回集合的边界或平面形状的几何质心。 返回类型 geometry。

## STContains

`spatial_value.STContains ( other_geometry )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STConvexHull

`spatial_value.STConvexHull ( )`

返回输入对象的凸包。Aggregate 在多行上聚合。 返回类型 geometry。

## STCrosses

`spatial_value.STCrosses ( other_geometry )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STCurveN

`spatial_value.STCurveN ( curve_index )`

取第 n 个曲线段、子几何或点。计数从 1 开始。 返回类型 geometry。

## STCurveToLine

`spatial_value.STCurveToLine ( )`

将含曲线的几何形状线性化。 返回类型 geometry。

## STDifference

`spatial_value.STDifference ( other_geometry )`

分别返回左侧差集、交集、对称差集与并集的几何对象。 返回类型 geometry。

## STDimension

`spatial_value.STDimension ( )`

返回拓扑维数，点为 0、线为 1、面为 2。 返回类型 int。

## STDisjoint

`spatial_value.STDisjoint ( other_geometry )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

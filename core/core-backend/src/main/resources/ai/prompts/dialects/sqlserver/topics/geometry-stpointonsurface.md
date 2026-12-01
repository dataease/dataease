# 二维平面空间类型 geometry 的方法（STPointOnSurface 至 Z）

> 在 geometry 上构造、读取坐标、测距、分析相交关系、几何形状或空间聚合时读。

```sql
SELECT geometry::Point(0,0,0).STDistance(geometry::Point(3,4,0)) AS distance
```

结果为 5，距离单位由坐标系决定。两实例进行空间运算时先核对 SRID。静态方法通过类型名与 :: 调用，实例方法或属性通过点号调用，保留方法大小写。

## STPointOnSurface

`spatial_value.STPointOnSurface ( )`

返回实例上保证与其相交的一点。 返回类型 geometry。

## STPolyFromText

`geometry::STPolyFromText ( 'polygon_tagged_text' , SRID )`

由 WKT 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STPolyFromWKB

`geometry::STPolyFromWKB ( 'WKB_polygon' , SRID )`

由 WKB 与 SRID 构造相应类型的空间实例。 返回类型 geometry。

## STRelate

`spatial_value.STRelate ( other_geometry, intersection_pattern_matrix )`

依据 DE-9IM 关系模式判断两个平面实例是否满足给定关系。 返回类型 bit。

## STSrid

`spatial_value.STSrid`

读取空间参考标识符。 返回类型 int。

## STStartPoint

`spatial_value.STStartPoint ( )`

返回曲线的终点或起点。 返回类型 geometry。

## STSymDifference

`spatial_value.STSymDifference ( other_geometry )`

分别返回左侧差集、交集、对称差集与并集的几何对象。 返回类型 geometry。

## STTouches

`spatial_value.STTouches ( other_geometry )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STUnion

`spatial_value.STUnion ( other_geometry )`

分别返回左侧差集、交集、对称差集与并集的几何对象。 返回类型 geometry。

## STWithin

`spatial_value.STWithin ( other_geometry )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## STX

`spatial_value.STX`

取点的纬度、经度或平面 X、Y 坐标。非点实例没有单个坐标值。 返回类型 float。

## STY

`spatial_value.STY`

取点的纬度、经度或平面 X、Y 坐标。非点实例没有单个坐标值。 返回类型 float。

## ToString

`spatial_value.ToString ()`

在空间实例与其文本表示之间转换。 返回类型 nvarchar(max)。

## UnionAggregate

`geometry::UnionAggregate ( geometry_operand )`

返回一组实例的空间并集。 返回类型 geometry。

## Z

`spatial_value.Z`

取点附带的测量或高程坐标，未提供相应坐标时返回 NULL。 返回类型 float。

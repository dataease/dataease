# 地球表面空间类型 geography 的方法（STStartPoint 至 Z）

> 在 geography 上构造、读取坐标、测距、分析相交关系、几何形状或空间聚合时读。

```sql
SELECT geography::Point(30,120,4326).STDistance(geography::Point(30,120,4326)) AS distance
```

结果为 0。Point 的参数为纬度、经度。WKT POINT 坐标顺序为经度、纬度。两实例进行空间运算时先核对 SRID。静态方法通过类型名与 :: 调用，实例方法或属性通过点号调用，保留方法大小写。

## STStartPoint

`spatial_value.STStartPoint ( )`

返回曲线的终点或起点。 返回类型 geography。

## STSymDifference

`spatial_value.STSymDifference ( other_geography )`

分别返回左侧差集、交集、对称差集与并集的几何对象。 返回类型 geography。

## STUnion

`spatial_value.STUnion ( other_geography )`

分别返回左侧差集、交集、对称差集与并集的几何对象。 返回类型 geography。

## STWithin

`spatial_value.STWithin ( other_geography )`

按所命名的拓扑关系判断，返回 bit。两个对象须采用相同 SRID。STEquals 比较几何意义上的相等。 返回类型 bit。

## ToString

`spatial_value.ToString ()`

在空间实例与其文本表示之间转换。 返回类型 nvarchar(max)。

## UnionAggregate

`geography::UnionAggregate ( geography_operand )`

返回一组实例的空间并集。 返回类型 geography。

## Z

`spatial_value.Z`

取点附带的测量或高程坐标，未提供相应坐标时返回 NULL。 返回类型 float。

# polygon · WKT 至 readWKTRing

> 在 ClickHouse 查 polygon 的参数、写法或返回结果时读。

### WKT

`WKT(geo_data)`

* 对于 Point 类型，返回 WKT 几何对象 POINT。

示例 `SELECT wkt((0., 0.))`

### polygonAreaCartesian

示例 `SELECT polygonAreaCartesian([[[(0., 0.), (0., 5.), (5., 5.), (5., 0.)]]])`

### polygonAreaSpherical

示例 `SELECT round(polygonAreaSpherical([[[(4.346693, 50.858306), (4.367945, 50.852455), (4.366227, 50.840809), (4.344961, 50.833264), (4.338074, 50.848677), (4.346693, 50.858306)]]]), 14)`

### polygonConvexHullCartesian

示例 `SELECT wkt(polygonConvexHullCartesian([[[(0., 0.), (0., 5.), (5., 5.), (5., 0.), (2., 3.)]]]))`

### polygonPerimeterCartesian

示例 `SELECT polygonPerimeterCartesian([[[(0., 0.), (0., 5.), (5., 5.), (5., 0.)]]])`

### polygonsDistanceCartesian

示例 `SELECT polygonsDistanceCartesian([[[(0, 0), (0, 0.1), (0.1, 0.1), (0.1, 0)]]], [[[(10., 10.), (10., 40.), (40., 40.), (40., 10.), (10., 10.)]]])`

### polygonsDistanceSpherical

示例 `SELECT polygonsDistanceSpherical([[[(0, 0), (0, 0.1), (0.1, 0.1), (0.1, 0)]]], [[[(10., 10.), (10., 40.), (40., 40.), (40., 10.), (10., 10.)]]])`

### polygonsEqualsCartesian

示例 `SELECT polygonsEqualsCartesian([[[(1., 1.), (1., 4.), (4., 4.), (4., 1.)]]], [[[(1., 1.), (1., 4.), (4., 4.), (4., 1.), (1., 1.)]]])`

### polygonsIntersectCartesian

示例 `SELECT polygonsIntersectCartesian([[[(2., 2.), (2., 3.), (3., 3.), (3., 2.)]]], [[[(1., 1.), (1., 4.), (4., 4.), (4., 1.), (1., 1.)]]])`

### polygonsIntersectionCartesian

示例 `SELECT wkt(polygonsIntersectionCartesian([[[(0., 0.), (0., 3.), (1., 2.9), (2., 2.6), (2.6, 2.), (2.9, 1.), (3., 0.), (0., 0.)]]], [[[(1., 1.), (1., 4.), (4., 4.), (4., 1.), (1., 1.)]]]))`

### polygonsSymDifferenceCartesian

示例 `SELECT wkt(polygonsSymDifferenceCartesian([[[(0, 0), (0, 3), (1, 2.9), (2, 2.6), (2.6, 2), (2.9, 1), (3, 0), (0, 0)]]], [[[(1., 1.), (1., 4.), (4., 4.), (4., 1.), (1., 1.)]]]))`

### polygonsUnionCartesian

示例 `SELECT wkt(polygonsUnionCartesian([[[(0., 0.), (0., 3.), (1., 2.9), (2., 2.6), (2.6, 2.), (2.9, 1), (3., 0.), (0., 0.)]]], [[[(1., 1.), (1., 4.), (4., 4.), (4., 1.), (1., 1.)]]]))`

### polygonsWithinCartesian

示例 `SELECT polygonsWithinCartesian([[[(2., 2.), (2., 3.), (3., 3.), (3., 2.)]]], [[[(1., 1.), (1., 4.), (4., 4.), (4., 1.), (1., 1.)]]])`

### readWKBLineString

示例 `SELECT readWKBLineString(unhex('010200000004000000000000000000f03f000000000000f03f0000000000000040000000000000004000000000000008400000000000000840000000000000f03f000000000000f03f'))`

### readWKBPoint

示例 `SELECT readWKBPoint(unhex('0101000000333333333333f33f3333333333330b40'))`

### readWKTLineString

示例 `SELECT readWKTLineString('LINESTRING (1 1, 2 2, 3 3, 1 1)')`

### readWKTMultiLineString

示例 `SELECT readWKTMultiLineString('MULTILINESTRING ((1 1, 2 2, 3 3), (4 4, 5 5, 6 6))')`

### readWKTPoint

示例 `SELECT readWKTPoint('POINT (1.2 3.4)')`

### readWKTRing

示例 `SELECT readWKTRing('POLYGON ((1 1, 2 2, 3 3, 1 1))')`

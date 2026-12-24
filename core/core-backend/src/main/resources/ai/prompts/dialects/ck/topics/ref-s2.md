# s2 · geoToS2 至 s2ToGeo

> 在 ClickHouse 查 s2 的参数、写法或返回结果时读。

### geoToS2

`geoToS2(lon, lat)`

* S2 点索引。UInt64。

示例 `SELECT geoToS2(37.79506683, 55.71290588) AS s2Index`

### s2CapContains

`s2CapContains(center, degrees, point)`

* 1 — 如果球冠包含该 S2 点索引。UInt8。

示例 `SELECT s2CapContains(1157339245694594829, 1.0, 1157347770437378819) AS capContains`

### s2CapUnion

`s2CapUnion(center1, radius1, center2, radius2)`

* center — 对应于包含这两个输入球冠的最小球冠的中心的 S2 点索引。UInt64。

示例 `SELECT s2CapUnion(3814912406305146967, 1.0, 1157347770437378819, 1.0) AS capUnion`

### s2CellsIntersect

`s2CellsIntersect(s2index1, s2index2)`

* 1 — 如果单元相交。UInt8。

示例 `SELECT s2CellsIntersect(9926595209846587392, 9926594385212866560) AS intersect`

### s2GetNeighbors

`s2GetNeighbors(s2index)`

* 由 4 个相邻索引值组成的数组：array[s2index1, s2index3, s2index2, s2index4]。Array(UInt64)。

示例 `SELECT s2GetNeighbors(5074766849661468672) AS s2Neighbors`

### s2RectAdd

`s2RectAdd(s2pointLow, s2pointHigh, s2Point)`

* s2PointLow — 与扩展后矩形对应的 S2 单元 ID 下界。UInt64。

示例 `SELECT s2RectAdd(5178914411069187297, 5177056748191934217, 5179056748191934217) AS rectAdd`

### s2RectContains

`s2RectContains(s2PointLow, s2PointHi, s2Point)`

* 1 — 如果矩形包含给定的 S2 点。

示例 `SELECT s2RectContains(5179062030687166815, 5177056748191934217, 5177914411069187297) AS rectContains`

### s2RectIntersection

`s2RectIntersection(s2Rect1PointLow, s2Rect1PointHi, s2Rect2PointLow, s2Rect2PointHi)`

* s2UnionRect2PointLow — 对应包含给定矩形交集的矩形的较小 S2 单元 ID。UInt64。

示例 `SELECT s2RectIntersection(5178914411069187297, 5177056748191934217, 5179062030687166815, 5177056748191934217) AS rectIntersection`

### s2RectUnion

`s2RectUnion(s2Rect1PointLow, s2Rect1PointHi, s2Rect2PointLow, s2Rect2PointHi)`

* s2UnionRect2PointLow — 对应并集矩形的 S2 单元 ID 下界。UInt64。

示例 `SELECT s2RectUnion(5178914411069187297, 5177056748191934217, 5179062030687166815, 5177056748191934217) AS rectUnion`

### s2ToGeo

`s2ToGeo(s2index)`

* 一个包含两个值的元组：

示例 `SELECT s2ToGeo(4704772434919038107) AS s2Coordinates`

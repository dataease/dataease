# h3 · geoToH3 至 h3PointDistKm

> 在 ClickHouse 查 h3 的参数、写法或返回结果时读。

### geoToH3

`geoToH3(lat, lon, resolution)`

* 六边形索引号。UInt64。

示例 `SELECT geoToH3(55.71290588, 37.79506683, 15) AS h3Index`

### h3CellAreaM2

`h3CellAreaM2(index)`

* 单元面积 (平方米) 。Float64。

示例 `SELECT h3CellAreaM2(579205133326352383) AS area`

### h3CellAreaRads2

`h3CellAreaRads2(index)`

* 单元面积 (平方弧度) 。Float64。

示例 `SELECT h3CellAreaRads2(579205133326352383) AS area`

### h3Distance

`h3Distance(start,end)`

* 网格单元的数量。Int64。

示例 `SELECT h3Distance(590080540275638271,590103561300344831) AS distance`

### h3EdgeAngle

`h3EdgeAngle(resolution)`

* H3 六边形边长的平均值 (以度为单位) 。Float64。

示例 `SELECT h3EdgeAngle(10) AS edgeAngle`

### h3EdgeLengthKm

`h3EdgeLengthKm(resolution)`

* H3 六边形边长的平均长度 (单位：千米) 。Float64。

示例 `SELECT h3EdgeLengthKm(15) AS edgeLengthKm`

### h3EdgeLengthM

`h3EdgeLengthM(resolution)`

* H3 六边形的平均边长 (单位：米) 。Float64。

示例 `SELECT h3EdgeLengthM(15) AS edgeLengthM`

### h3ExactEdgeLengthKm

`h3ExactEdgeLengthKm(index)`

* 精确的边长 (公里) 。Float64。

示例 `SELECT h3ExactEdgeLengthKm(1310277011704381439) AS exactEdgeLengthKm`

### h3ExactEdgeLengthM

`h3ExactEdgeLengthM(index)`

* 精确的边长 (单位：米) 。Float64。

示例 `SELECT h3ExactEdgeLengthM(1310277011704381439) AS exactEdgeLengthM`

### h3ExactEdgeLengthRads

`h3ExactEdgeLengthRads(index)`

* 精确的边长，单位为弧度。Float64。

示例 `SELECT h3ExactEdgeLengthRads(1310277011704381439) AS exactEdgeLengthRads`

### h3GetBaseCell

`h3GetBaseCell(index)`

* 六边形基础单元编号。UInt8。

示例 `SELECT h3GetBaseCell(612916788725809151) AS basecell`

### h3GetDestinationIndexFromUnidirectionalEdge

`h3GetDestinationIndexFromUnidirectionalEdge(edge)`

* 目标六边形索引编号。 UInt64。

示例 `SELECT h3GetDestinationIndexFromUnidirectionalEdge(1248204388774707197) AS destination`

### h3GetFaces

`h3GetFaces(index)`

* 包含与给定 H3 索引相交的二十面体面的数组。Array(UInt64)。

示例 `SELECT h3GetFaces(599686042433355775) AS faces`

### h3GetIndexesFromUnidirectionalEdge

`h3GetIndexesFromUnidirectionalEdge(edge)`

由两个值组成的元组 tuple(origin,destination)：

示例 `SELECT h3GetIndexesFromUnidirectionalEdge(1248204388774707199) AS indexes`

### h3GetOriginIndexFromUnidirectionalEdge

`h3GetOriginIndexFromUnidirectionalEdge(edge)`

* 起点六边形索引编号。UInt64。

示例 `SELECT h3GetOriginIndexFromUnidirectionalEdge(1248204388774707197) AS origin`

### h3GetPentagonIndexes

`h3GetPentagonIndexes(resolution)`

* 所有 H3 五边形索引的数组。Array(UInt64)。

示例 `SELECT h3GetPentagonIndexes(3) AS indexes`

### h3GetRes0Indexes

`h3GetRes0Indexes()`

* 所有分辨率为 0 的 H3 索引构成的数组。Array(UInt64)。

示例 `SELECT h3GetRes0Indexes AS indexes`

### h3GetResolution

`h3GetResolution(h3index)`

* 索引分辨率。范围：[0, 15]。UInt8。

示例 `SELECT h3GetResolution(639821929606596015) AS resolution`

### h3GetResolution

`h3GetResolution(index)`

* 索引分辨率。范围：[0, 15]。UInt8。

示例 `SELECT h3GetResolution(617420388352917503) AS res`

### h3GetUnidirectionalEdge

`h3GetUnidirectionalEdge(originIndex, destinationIndex)`

* 单向边六边形索引编号。UInt64。

示例 `SELECT h3GetUnidirectionalEdge(599686042433355775, 599686043507097599) AS edge`

### h3GetUnidirectionalEdgeBoundary

`h3GetUnidirectionalEdgeBoundary(index)`

* 由坐标对 &#39;(lon, lat)&#39; 组成的数组。Array(Float64, Float64)。

示例 `SELECT h3GetUnidirectionalEdgeBoundary(1248204388774707199) AS boundary`

### h3GetUnidirectionalEdgesFromHexagon

`h3GetUnidirectionalEdgesFromHexagon(index)`

由表示每条单向边的 H3 索引构成的数组。Array(UInt64)。

示例 `SELECT h3GetUnidirectionalEdgesFromHexagon(1248204388774707199) AS edges`

### h3HexAreaKm2

`h3HexAreaKm2(resolution)`

* 面积 (单位：平方公里) 。Float64。

示例 `SELECT h3HexAreaKm2(13) AS area`

### h3HexAreaM2

`h3HexAreaM2(resolution)`

* 面积，单位为平方米。Float64。

示例 `SELECT h3HexAreaM2(13) AS area`

### h3HexRing

`h3HexRing(index, k)`

* H3 索引数组。Array(UInt64)。

示例 `SELECT h3HexRing(590080540275638271, toUInt16(1)) AS hexRing`

### h3IndexesAreNeighbors

`h3IndexesAreNeighbors(index1, index2)`

* 1 — 两个索引相邻。UInt8。

示例 `SELECT h3IndexesAreNeighbors(617420388351344639, 617420388352655359) AS n`

### h3IsPentagon

`h3IsPentagon(index)`

* 1 — 索引对应一个五边形单元格。UInt8。

示例 `SELECT h3IsPentagon(644721767722457330) AS pentagon`

### h3IsResClassIII

`h3IsResClassIII(index)`

* 1 — 索引的分辨率为 Class III 方向。UInt8。

示例 `SELECT h3IsResClassIII(617420388352917503) AS res`

### h3IsValid

`h3IsValid(h3index)`

* 1 — 该数值是有效的 H3 索引。UInt8。

示例 `SELECT h3IsValid(630814730351855103) AS h3IsValid`

### h3Line

`h3Line(start,end)`

表示连接这两个给定索引的索引路径的 h3 索引数组。Array(UInt64)。

示例 `SELECT h3Line(590080540275638271,590103561300344831) AS indexes`

### h3NumHexagons

`h3NumHexagons(resolution)`

* H3 索引数量。Int64。

示例 `SELECT h3NumHexagons(3) AS numHexagons`

### h3PointDistKm

`h3PointDistKm(lat1, lon1, lat2, lon2)`

* Haversine 或大圆距离，单位：千米。Float64。

示例 `SELECT h3PointDistKm(-10.0 ,0.0, 10.0, 0.0) AS h3PointDistKm`

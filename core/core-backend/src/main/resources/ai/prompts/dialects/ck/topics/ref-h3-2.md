# h3 · h3PointDistM 至 stringToH3

> 在 ClickHouse 查 h3 的参数、写法或返回结果时读。

### h3PointDistM

`h3PointDistM(lat1, lon1, lat2, lon2)`

* Haversine 或大圆距离，单位为米。Float64。

示例 `SELECT h3PointDistM(-10.0 ,0.0, 10.0, 0.0) AS h3PointDistM`

### h3PointDistRads

`h3PointDistRads(lat1, lon1, lat2, lon2)`

* Haversine 距离或大圆距离 (单位：弧度) 。Float64。

示例 `SELECT h3PointDistRads(-10.0 ,0.0, 10.0, 0.0) AS h3PointDistRads`

### h3PolygonToCells

`h3PolygonToCells(geometry, resolution)`

* 所包含 H3 索引的数组。Array(UInt64)。

示例 `SELECT h3PolygonToCells([(-122.4089866999972145,37.813318999983238),(-122.3544736999993603,37.7198061999978478),(-122.4798767000009008,37.8151571999998453)], 7) AS h3index`

### h3PolygonToCellsWithContainment

`h3PolygonToCellsWithContainment(geometry, resolution, flags)`

* 根据所选包含模式生成的 H3 索引数组。Array(UInt64)。

### h3ToCenterChild

`h3ToCenterChild(index, resolution)`

* 在给定分辨率下，给定 H3 所包含的中心子单元的 H3 索引。UInt64。

示例 `SELECT h3ToCenterChild(577023702256844799,1) AS centerToChild`

### h3ToChildren

`h3ToChildren(index, resolution)`

* 子 H3 索引组成的数组。Array(UInt64)。

示例 `SELECT h3ToChildren(599405990164561919, 6) AS children`

### h3ToGeo

`h3ToGeo(h3Index)`

* 一个包含两个值的元组：tuple(lat,lon)。lat — 纬度。Float64。lon — 经度。Float64。

示例 `SELECT h3ToGeo(644325524701193974) AS coordinates`

### h3ToGeoBoundary

`h3ToGeoBoundary(h3Index)`

* 由 '(lat, lon)' (纬度、经度) 对组成的数组。Array(Float64, Float64)。

示例 `SELECT h3ToGeoBoundary(644325524701193974) AS coordinates`

### h3ToParent

`h3ToParent(index, resolution)`

* 父级 H3 索引。UInt64。

示例 `SELECT h3ToParent(599405990164561919, 3) AS parent`

### h3ToString

* H3 索引的字符串表示形式。String。

示例 `SELECT h3ToString(617420388352917503) AS h3_string`

### h3UnidirectionalEdgeIsValid

`h3UnidirectionalEdgeisValid(index)`

* 1 — 该 H3 索引是有效的单向边。UInt8。

示例 `SELECT h3UnidirectionalEdgeIsValid(1248204388774707199) AS validOrNot`

### h3kRing

`h3kRing(h3index, k)`

* H3 索引数组。Array(UInt64)。

示例 `SELECT arrayJoin(h3kRing(644325529233966508, 1)) AS h3index`

### stringToH3

`stringToH3(index_str)`

* 六边形索引编号。发生错误时返回 0。UInt64。

示例 `SELECT stringToH3('89184926cc3ffff') AS index`

# geohash · geohashDecode 至 geohashesInBox

> 在 ClickHouse 查 geohash 的参数、写法或返回结果时读。

### geohashDecode

`geohashDecode(hash_str)`

* 由经度和纬度的 Float64 值组成的元组 (longitude, latitude)。Tuple(Float64)

示例 `SELECT geohashDecode('ezs42') AS res`

### geohashEncode

`geohashEncode(longitude, latitude, [precision])`

* 编码后的坐标所对应的字母数字字符串 (使用经过修改的 base32 编码字母表) 。String。

示例 `SELECT geohashEncode(-5.60302734375, 42.593994140625, 0) AS res`

### geohashesInBox

`geohashesInBox(longitude_min, latitude_min, longitude_max, latitude_max, precision)`

* 一个字符串数组，数组元素为长度为 precision 的 geohash 网格框字符串，覆盖给定区域，且不应依赖元素的顺序。Array(String)。

示例 `SELECT geohashesInBox(24.48, 40.56, 24.785, 40.81, 4) AS thasos`

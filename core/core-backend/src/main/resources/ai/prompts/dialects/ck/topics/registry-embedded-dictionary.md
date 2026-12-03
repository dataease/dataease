# 注册表 Embedded Dictionary · regionHierarchy 至 regionToTopContinent

> 在 ClickHouse 26.11 查 注册表 Embedded Dictionary 的参数、写法或返回结果时读。

### regionHierarchy

`regionHierarchy(id[, geobase])`

起始版本 1.1.0。参数类型 id UInt32；geobase String。返回 Array(UInt32)。

示例 `SELECT regionHierarchy(number::UInt32) AS arr, arrayMap(id -> regionToName(id, 'en'), arr) FROM numbers(5)`

### regionIn

`regionIn(lhs, rhs[, geobase])`

起始版本 1.1.0。参数类型 lhs UInt32；rhs UInt32；geobase String。返回 UInt8。

### regionToArea

`regionToArea(id[, geobase])`

起始版本 1.1.0。参数类型 id UInt32；geobase String。返回 UInt32。

示例 `SELECT DISTINCT regionToName(regionToArea(toUInt32(number), 'ua'))`

### regionToCity

`regionToCity(id[, geobase])`

起始版本 1.1.0。参数类型 id UInt32；geobase String。返回 UInt32。

示例 `SELECT regionToName(number::UInt32, 'en'), regionToCity(number::UInt32) AS id, regionToName(id, 'en') FROM numbers(13)`

### regionToContinent

`regionToContinent(id[, geobase])`

起始版本 1.1.0。参数类型 id UInt32；geobase String。返回 UInt32。

示例 `SELECT regionToName(number::UInt32, 'en'), regionToContinent(number::UInt32) AS id, regionToName(id, 'en') FROM numbers(13)`

### regionToCountry

`regionToCountry(id[, geobase])`

起始版本 1.1.0。参数类型 id UInt32；geobase String。返回 UInt32。

示例 `SELECT regionToName(number::UInt32, 'en'), regionToCountry(number::UInt32) AS id, regionToName(id, 'en') FROM numbers(13)`

### regionToDistrict

`regionToDistrict(id[, geobase])`

起始版本 1.1.0。参数类型 id UInt32；geobase String。返回 UInt32。

### regionToName

`regionToName(id[, lang])`

起始版本 1.1.0。参数类型 id UInt32；lang String。返回 String。

示例 `SELECT regionToName(number::UInt32,'en') FROM numbers(0,5)`

### regionToPopulation

`regionToPopulation(id[, geobase])`

起始版本 1.1.0。参数类型 id UInt32；geobase String。返回 UInt32。

示例 `SELECT regionToName(number::UInt32, 'en'), regionToPopulation(number::UInt32) AS id, regionToName(id, 'en') FROM numbers(13)`

### regionToTopContinent

`regionToTopContinent(id[, geobase])`

起始版本 1.1.0。参数类型 id UInt32；geobase String。返回 UInt32。

示例 `SELECT regionToName(number::UInt32, 'en'), regionToTopContinent(number::UInt32) AS id, regionToName(id, 'en') FROM numbers(13)`

# 注册表 Machine Learning · assignCentroid 至 naiveBayesClassifierWithProb

> 在 ClickHouse 26.11 查 注册表 Machine Learning 的参数、写法或返回结果时读。

### assignCentroid

`assignCentroid(vec, centroids | dict_name)`

起始版本 26.8.0。参数类型 vec Array(Float32) / Array(Float64) / Array(BFloat16)；centroids Array(Array(Float32)) / Array(Array(Float64)) / Array(Array(BFloat16)) / String。返回 UInt32。

示例 `SELECT assignCentroid([1.0, 2.0]::Array(Float32), [[0.0, 0.0], [1.0, 2.0]]::Array(Array(Float32)))`

### evalMLMethod

`evalMLMethod(model, x1[, x2, ...])`

起始版本 20.1.0。参数类型 model AggregateFunctionState；x1, x2, ... Float* / (U)Int*。返回 Float64。

示例 `SELECT toDateTime('2020-01-01 00:00:00', 'UTC') + number * 60, number % 10 + 1, 2.5 * (number % 10 + 1) + 3`

### hierarchicalKMeans

`hierarchicalKMeans(k[, branching[, max_iter[, sample_cap[, seed[, cosine_distance]]]]])(vec)`

起始版本 26.8.0。参数类型 vec Array(Float32) / Array(Float64) / Array(BFloat16)。返回 Array(Array(Float32))。

示例 `SELECT length(hierarchicalKMeans(4)(vec)) FROM (SELECT [toFloat32(number % 4), toFloat32(number % 4)] AS vec FROM numbers(100))`

### naiveBayesClassifierWithAllProbs

`naiveBayesClassifierWithAllProbs(dictionary_name, input_text)`

起始版本 26.7.0。参数类型 dictionary_name String；input_text String。返回 Array(Tuple(UInt32, Float64))。

示例 `SELECT arrayMap(p -> (p.1, round(p.2, 4)), naiveBayesClassifierWithAllProbs('sentiment', 'a good and great film')) AS predictions`

### naiveBayesClassifierWithProb

`naiveBayesClassifierWithProb(dictionary_name, input_text)`

起始版本 26.7.0。参数类型 dictionary_name String；input_text String。返回 Tuple(UInt32, Float64)。

示例 `SELECT (p.1, round(p.2, 4)) AS prediction`

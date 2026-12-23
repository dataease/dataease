# 注册表 Time Series · timeSeriesIdToTagsGroup 至 timeSeriesTagsToMap

> 在 ClickHouse 26.11 查 注册表 Time Series 的参数、写法或返回结果时读。

### timeSeriesIdToTagsGroup

`timeSeriesIdToTagsGroup(id)`

等价名称 timeSeriesIdToGroup。起始版本 26.1.0。参数类型 id Any。返回 UInt64。

示例 `SELECT 8374283493092 AS id,`

### timeSeriesMetricTypeToSuffixes

`timeSeriesMetricTypeToSuffixes(type)`

起始版本 26.8.0。参数类型 type String。返回 Array(String)。

示例 `SELECT timeSeriesMetricTypeToSuffixes('histogram') AS suffixes`

### timeSeriesPrometheusValueToString

`timeSeriesPrometheusValueToString(value)`

起始版本 26.8.0。参数类型 value Float32 / Float64。返回 String。

示例 `SELECT timeSeriesPrometheusValueToString(toFloat64(1e-7))`

### timeSeriesSliceSortedArray

`timeSeriesSliceSortedArray(sorted_samples, min_time, max_time)`

起始版本 26.11.0。参数类型 sorted_samples Array(Tuple(DateTime64, Float*)) / Array(Tuple(DateTime, Float*)) / Array(Tuple(UInt32, Float*))；min_time DateTime64 / DateTime / UInt32 / (U)Int* / Float* / Decimal*；max_time DateTime64 / DateTime / UInt32 / (U)Int* / Float* / Decimal*。返回 Array(Tuple(T1, T2))。

示例 `SELECT timeSeriesSliceSortedArray([(100, 1.), (110, 2.), (120, 3.), (130, 4.)]::Array(Tuple(UInt32, Float64)), 105, 120) AS result`

### timeSeriesTagsGroupToTags

`timeSeriesTagsGroupToTags(group)`

等价名称 timeSeriesGroupToTags。起始版本 26.1.0。参数类型 group UInt64。返回 Array(Tuple(String, String))。

### timeSeriesTagsToMap

`timeSeriesTagsToMap(tags_array, tag_name_1, tag_value_1, tag_name_2, tag_value_2, ...)`

起始版本 26.8.0。参数类型 tags_array Array(Tuple(String, String)) / Map(String, String) / NULL；tag_name_i String / FixedString；tag_value_i String / FixedString / Nullable(String)。返回 Map(String, String)。

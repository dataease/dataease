# time-series-functions · seriesDecomposeSTL 至 timeSeriesThrowDuplicateSeriesIf

> 在 ClickHouse 查 time-series-functions 的参数、写法或返回结果时读。

### seriesDecomposeSTL

`seriesDecomposeSTL(series, period)`

适用于 24.1.0 起。返回一个包含四个数组的数组：第一个数组为季节性成分，第二个数组为趋势成分，第三个数组为残差成分，第四个数组为基线 (季节性 + 趋势) 成分。Array(Array(Float32), Array(Float32), Array(Float32), Array(Float32))

示例 `SELECT seriesDecomposeSTL([10.1, 20.45, 40.34, 10.1, 20.45, 40.34, 10.1, 20.45, 40.34, 10.1, 20.45, 40.34, 10.1, 20.45, 40.34, 10.1, 20.45, 40.34, 10.1, 20.45, 40.34, 10.1, 20.45, 40.34], 3) AS print_0`

### seriesOutliersDetectTukey

`seriesOutliersDetectTukey(series[, min_percentile, max_percentile, K])`

返回一个与输入数组长度相同的数组，其中每个值表示该序列中对应元素可能存在异常的得分。非零得分表示可能存在异常。Array(Float32)

示例 `SELECT seriesOutliersDetectTukey([-3, 2, 15, 3, 5, 6, 4, 5, 12, 45, 12, 3, 3, 4, 5, 6]) AS print_0`

### seriesPeriodDetectFFT

`seriesPeriodDetectFFT(series)`

返回一个表示序列数据周期的实数值。当数据点数量少于四个时返回 NaN。Float64

示例 `SELECT seriesPeriodDetectFFT([1, 4, 6, 1, 4, 6, 1, 4, 6, 1, 4, 6, 1, 4, 6, 1, 4, 6, 1, 4, 6]) AS print_0`

### timeSeriesCopyTag

`timeSeriesCopyTag(dest_group, src_group, tag_to_copy)`

适用于 26.1.0 起。返回一个标签组，其中包含来自 dest_group 的标签以及从 src_group 复制的标签。UInt64

### timeSeriesCopyTags

`timeSeriesCopyTags(dest_group, src_group, tags_to_copy)`

适用于 26.1.0 起。返回一个标签组，包含 dest_group 中已有的标签以及从 src_group 复制的标签。UInt64

### timeSeriesExtractTag

`timeSeriesExtractTag(group)`

返回指定标签的值。Nullable(String)

### timeSeriesFromGrid

`timeSeriesFromGrid(start_timestamp, end_timestamp, step, values)`

适用于 25.8.0 起。返回源数组中的数值，与由 start_timestamp 和 step 定义的等间隔时间网格上的时间戳组合在一起。Array(Tuple(DateTime64, Float64))

示例 `SELECT timeSeriesFromGrid('2025-06-01 00:00:00'::DateTime64(3), '2025-06-01 00:01:30.000'::DateTime64(3), 30, [10, 20, NULL, 30]) AS result`

### timeSeriesGroupToSamplingKey

`timeSeriesGroupToSamplingKey(group)`

适用于 26.4.0 起。根据与该标签组关联的标签计算得出的稳定 UInt64 哈希值。UInt64

### timeSeriesGroupToTags

`timeSeriesGroupToTags(group)`

别名 timeSeriesTagsGroupToTags。返回由若干 (tag_name, tag_value) 对组成的数组。

### timeSeriesIdToGroup

`timeSeriesIdToGroup(id)`

适用于 26.1.0 起。别名 timeSeriesIdToTagsGroup。返回与时间序列标识符 id 关联的标签组。UInt64

### timeSeriesIdToTags

`timeSeriesIdToTags(id)`

返回一个由 (tag_name, tag_value) 组成的二元组数组。

### timeSeriesJoinTags

`timeSeriesJoinTags(group, dest_tag, separator, src_tags)`

适用于 26.1.0 起。返回一个新的标签组，其中 dest_tag 标签被设置为拼接结果。UInt64

### timeSeriesRange

`timeSeriesRange(start_timestamp, end_timestamp, step)`

适用于 25.8.0 起。返回一个时间戳数组。Array(DateTime64)

示例 `SELECT timeSeriesRange('2025-06-01 00:00:00'::DateTime64(3), '2025-06-01 00:01:00'::DateTime64(3), 30)`

### timeSeriesRemoveAllTagsExcept

`timeSeriesRemoveAllTagsExcept(group, tags_to_keep)`

适用于 26.1.0 起。仅保留指定标签的新标签组。UInt64

### timeSeriesRemoveTag

`timeSeriesRemoveTag(group, tag_to_remove)`

返回一个不包含指定标签的新标签组。UInt64

### timeSeriesRemoveTags

`timeSeriesRemoveTags(group, tags_to_remove)`

返回一个不包含指定标签的新标签组。UInt64

### timeSeriesReplaceTag

`timeSeriesReplaceTag(group, dest_tag, replacement, src_tag, regex)`

适用于 26.1.0 起。一个新的 tag 分组，其中可能包含新增的 dest_tag。UInt64

### timeSeriesStoreTags

`timeSeriesStoreTags(id, tags_array, separate_tag_name_1, separate_tag_value_1, ...)`

适用于 25.8.0 起。返回时间序列的标识符 (即第一个参数本身) 。

### timeSeriesTagsToGroup

`timeSeriesTagsToGroup(tags_array, tag_name_1, tag_value_1, tag_name2, tag_value2, ...)`

适用于 26.1.0 起。返回与指定标签关联的一组标签。UInt64

### timeSeriesThrowDuplicateSeriesIf

`timeSeriesThrowDuplicateSeriesIf(condition, group)`

适用于 26.2.0 起。返回值为 0，类型为 UInt8

示例 `SELECT timeSeriesTagsToGroup(tags) AS group`

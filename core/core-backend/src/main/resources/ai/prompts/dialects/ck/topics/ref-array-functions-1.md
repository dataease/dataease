# array-functions · array 至 arrayFill

> 在 ClickHouse 查 array-functions 的参数、写法或返回结果时读。

### array

`array(x1 [, x2, ..., xN])`

适用于 1.1.0 起。返回一个数组，其中 &#39;T&#39; 是所有传入参数的最小公共类型。Array(T)

示例 `SELECT array(toInt32(1), toUInt16(2), toInt8(3)) AS a, toTypeName(a)`

### arrayAUCPR

`arrayAUCPR(scores, labels[, partial_offsets])`

适用于 20.4.0 起。别名 arrayPRAUC。返回精确率-召回率（PR）曲线下的面积。Float64

示例 `SELECT arrayAUCPR([0.1, 0.4, 0.35, 0.8], [0, 0, 1, 1])`

### arrayAll

`arrayAll(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

如果 lambda 函数对所有元素都返回 true，则返回 1，否则返回 0。UInt8

示例 `SELECT arrayAll(x, y -> x=y, [1, 2, 3], [1, 2, 3])`

### arrayAutocorrelation

`arrayAutocorrelation(arr, [max_lag])`

适用于 26.4.0 起。返回 Float64 数组。如果方差为 0，则返回 NaN。Array(Float64)

示例 `SELECT arrayAutocorrelation([1, 2, 3, 4, 5])`

### arrayAvg

`arrayAvg([func(x[, y1, ..., yN])], source_arr[, cond1_arr, ... , condN_arr])`

返回源数组中元素的平均值；如果提供了 lambda 函数，则返回 lambda 结果元素的平均值。Float64

示例 `SELECT arrayAvg([1, 2, 3, 4])`

### arrayBottomK

`arrayBottomK([f,] K, arr [, arr1, ... ,arrN])`

适用于 26.6.0 起。返回 arr 中值最小的最多 K 个元素 (或 lambda 结果最小的元素) ，并按升序排序。

示例 `SELECT arrayBottomK(3, [1, 5, 2, 7, 3])`

### arrayCompact

`arrayCompact(arr)`

返回一个不包含重复值的数组 Array(T)

示例 `SELECT arrayCompact([1, 1, nan, nan, 2, 3, 3, 3])`

### arrayConcat

`arrayConcat(arr1 [, arr2, ... , arrN])`

返回一个由所有输入数组拼接得到的单个数组。Array(T)

示例 `SELECT arrayConcat([1, 2], [3, 4], [5, 6]) AS res`

### arrayCount

`arrayCount([func, ] arr1, ...)`

适用于 1.1.0 起。返回 func 返回 true 的元素数量。否则，返回数组中非零元素的数量。UInt32

示例 `SELECT arrayCount(x -> (x % 2), groupArray(number)) FROM numbers(10)`

### arrayCumSum

`arrayCumSum([func,] arr1[, arr2, ... , arrN])`

适用于 1.1.0 起。返回一个数组，包含源数组中元素的部分和（前缀和）。结果类型与输入数组的数值类型相同。Array(T)

示例 `SELECT arrayCumSum([1, 1, 1, 1]) AS res`

### arrayCumSumNonNegative

`arrayCumSumNonNegative([func,] arr1[, arr2, ... , arrN])`

适用于 18.12.0 起。返回一个数组，其元素为源数组元素的部分和（累计和），其中所有为负的累计和都会被替换为 0。结果类型与输入数组的数值类型相同。Array(T)

示例 `SELECT arrayCumSumNonNegative([1, 1, -4, 1]) AS res`

### arrayDifference

`arrayDifference(arr)`

返回一个包含相邻数组元素差值的数组 UInt*

示例 `SELECT arrayDifference([1, 2, 3, 4])`

### arrayDistinct

`arrayDistinct(arr)`

适用于 1.1.0 起。返回一个包含唯一元素的数组 Array(T)

示例 `SELECT arrayDistinct([1, 2, 2, 3, 1])`

### arrayDotProduct

`arrayDotProduct(v1, v2)`

适用于 23.5.0 起。两个向量的点积。

示例 `SELECT arrayDotProduct([1, 2, 3], [4, 5, 6]) AS res, toTypeName(res)`

### arrayElement

`arrayElement(arr, n)`

适用于 1.1.0 起。返回由提供的数组参数合并得到的单个数组 Array(T)

示例 `SELECT arrayElement(arr, 2) FROM (SELECT [1, 2, 3] AS arr)`

### arrayElementOrNull

`arrayElementOrNull(arrays)`

适用于 1.1.0 起。从给定的数组参数中返回一个合并后的数组。Array(T)

示例 `SELECT arrayElementOrNull(arr, 2) FROM (SELECT [1, 2, 3] AS arr)`

### arrayEnumerate

`arrayEnumerate(arr)`

返回一个数组 [1, 2, 3, ..., length(arr)]。Array(UInt32)

### arrayEnumerateDense

`arrayEnumerateDense(arr)`

适用于 18.12.0 起。返回一个与 arr 长度相同的数组，用于指示每个元素在源数组 Array(T) 中第一次出现的位置。

示例 `SELECT arrayEnumerateDense([10, 20, 10, 30])`

### arrayEnumerateDenseRanked

`arrayEnumerateDenseRanked(clear_depth, arr, max_array_depth)`

适用于 20.1.0 起。返回一个数组，表示每个元素在源数组中首次出现的位置。Array

示例 `SELECT arrayEnumerateDenseRanked(1,[10, 20, 10, 30],1)`

### arrayEnumerateUniq

`arrayEnumerateUniq(arr1[, arr2, ... , arrN])`

返回一个数组，其中每个元素表示其在具有相同值或相同元组的元素中的位置。Array(T)

示例 `SELECT arrayEnumerateUniq([10, 20, 10, 30])`

### arrayEnumerateUniqRanked

`arrayEnumerateUniqRanked(clear_depth, arr, max_array_depth)`

返回一个与 arr 大小相同的 N 维数组，其中每个元素表示该元素在与其具有相同值的其他元素中的位置。Array(T)

示例 `SELECT arrayEnumerateUniqRanked(1, [1, 2, 1], 1)`

### arrayExcept

`arrayExcept(source, except)`

适用于 25.9.0 起。返回一个与输入数组类型相同的数组，包含 source 中那些未出现在 except 中的元素。Array(T)

示例 `SELECT arrayExcept([1, 2, 3, 2, 4], [3, 5])`

### arrayExists

`arrayExists(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

如果对至少一个元素应用 lambda 函数时返回 true，则返回 1，否则返回 0。UInt8

示例 `SELECT arrayExists(x, y -> x=y, [1, 2, 3], [0, 0, 0])`

### arrayFill

`arrayFill(func(x [, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

适用于 20.1.0 起。返回一个数组 Array(T)

示例 `SELECT arrayFill(x -> not isNull(x), [1, null, 2, null]) AS res`

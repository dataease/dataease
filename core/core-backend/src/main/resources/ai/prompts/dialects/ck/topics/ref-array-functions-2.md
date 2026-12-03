# array-functions · arrayFilter 至 arrayPopFront

> 在 ClickHouse 查 array-functions 的参数、写法或返回结果时读。

### arrayFilter

`arrayFilter(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])]`

返回源数组的一个子集 Array(T)

示例 `SELECT arrayFilter(x -> x LIKE '%World%', ['Hello', 'abc World']) AS res`

### arrayFirst

`arrayFirst(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

返回第一个使 λ 为真的源数组元素，否则返回 T 类型的默认值。

示例 `SELECT arrayFirst(x, y -> x=y, ['a', 'b', 'c'], ['c', 'b', 'a'])`

### arrayFirstIndex

`arrayFirstIndex(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

适用于 1.1.0 起。返回在源数组中使 func 为 true 的第一个元素的索引，否则返回 0，类型为 UInt32

示例 `SELECT arrayFirstIndex(x, y -> x=y, ['a', 'b', 'c'], ['c', 'b', 'a'])`

### arrayFirstOrNull

`arrayFirstOrNull(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

返回 func 结果为 true 的源数组中的第一个元素，否则返回 NULL。

示例 `SELECT arrayFirstOrNull(x, y -> x=y, ['a', 'b', 'c'], ['c', 'b', 'a'])`

### arrayFlatten

`arrayFlatten(arr)`

适用于 20.1.0 起。别名 flatten。返回由多维数组展平得到的数组 Array(T)

示例 `SELECT arrayFlatten([[[1]], [[2], [3]]])`

### arrayFold

`arrayFold(λ(acc, x1 [, x2, x3, ... xN]), arr1 [, arr2, arr3, ... arrN], acc)`

返回最终的 acc 值。

示例 `SELECT arrayFold(acc,x -> acc + x*2, [1, 2, 3, 4], 3::Int64) AS res`

### arrayIntersect

`arrayIntersect(arr, arr1, ..., arrN)`

返回一个数组，包含所有 N 个数组共有的、不重复的元素。Array(T)。

### arrayJaccardIndex

`arrayJaccardIndex(arr_x, arr_y)`

返回 arr_x 和 arr_y 的 Jaccard 指数。Float64

示例 `SELECT arrayJaccardIndex([1, 2], [2, 3]) AS res`

### arrayJoin

`arrayJoin(arr)`

适用于 1.1.0 起。别名 unnest。返回由 arr 展开得到的一组行。

示例 `SELECT arrayJoin([1, 2, 3] AS src) AS dst, 'Hello', src`

### arrayLast

`arrayLast(func(x[, y1, ..., yN]), source[, cond1, ... , condN_arr])`

适用于 1.1.0 起。返回使 func 为 true 的源数组中的最后一个元素，否则返回 T 类型的默认值。

示例 `SELECT arrayLast(x, y -> x=y, ['a', 'b', 'c'], ['a', 'b', 'c'])`

### arrayLastIndex

`arrayLastIndex(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

返回源数组中使 func 为 true 的最后一个元素的索引；否则返回 0 UInt32

示例 `SELECT arrayLastIndex(x, y -> x=y, ['a', 'b', 'c'], ['a', 'b', 'c'])`

### arrayLastOrNull

`arrayLastOrNull(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

返回源数组中最后一个使 λ 的返回值不为 true 的元素，否则返回 NULL。

示例 `SELECT arrayLastOrNull(x, y -> x=y, ['a', 'b', 'c'], ['a', 'b', 'c'])`

### arrayLevenshteinDistance

`arrayLevenshteinDistance(from, to)`

第一个数组与第二个数组之间的 Levenshtein 距离。Float64

示例 `SELECT arrayLevenshteinDistance([1, 2, 4], [1, 2, 3])`

### arrayLevenshteinDistanceWeighted

`arrayLevenshteinDistanceWeighted(from, to, from_weights, to_weights)`

第一个数组和第二个数组之间的 Levenshtein 距离，对每个元素使用自定义权重。Float64

示例 `SELECT arrayLevenshteinDistanceWeighted(['A', 'B', 'C'], ['A', 'K', 'L'], [1.0, 2, 3], [3.0, 4, 5])`

### arrayMap

`arrayMap(func, arr)`

适用于 1.1.0 起。返回一个由 lambda 函数结果组成的数组。Array(T)

示例 `SELECT arrayMap(x -> (x + 2), [1, 2, 3]) as res`

### arrayMax

`arrayMax([func(x[, y1, ..., yN])], source_arr[, cond1_arr, ... , condN_arr])`

返回源数组中的最大元素；如果提供了 Lambda 函数，则返回其结果中的最大元素。

示例 `SELECT arrayMax([5, 3, 2, 7])`

### arrayMin

`arrayMin([func(x[, y1, ..., yN])], source_arr[, cond1_arr, ... , condN_arr])`

适用于 21.1.0 起。返回源数组中的最小元素；如果提供了 lambda 函数，则返回其结果中的最小元素。

示例 `SELECT arrayMin([5, 3, 2, 7])`

### arrayNormalizedGini

`arrayNormalizedGini(predicted, label)`

一个元组，包含预测值的 Gini 系数、归一化后数值的 Gini 系数，以及归一化 Gini 系数（= 前两个 Gini 系数的比值）。Tuple(Float64, Float64, Float64)

示例 `SELECT arrayNormalizedGini([0.9, 0.3, 0.8, 0.7],[6, 1, 0, 2])`

### arrayPartialReverseSort

`arrayPartialReverseSort([f,] limit, arr [, arr1, ... ,arrN])`

返回一个与原数组大小相同的数组，其中区间 [1..limit] 内的元素按降序排序。其余区间 (limit..N] 内元素的顺序未定义。

示例 `SELECT arrayPartialReverseSort(2, [5, 9, 1, 3])`

### arrayPartialShuffle

`arrayPartialShuffle(arr [, limit[, seed]])`

适用于 23.2.0 起。元素顺序被部分打乱的数组。Array(T)

示例 `SELECT arrayPartialShuffle([1, 2, 3, 4], 0)`

### arrayPartialSort

`arrayPartialSort([f,] limit, arr [, arr1, ... ,arrN])`

返回一个与原始数组大小相同的数组，其中区间 [1..limit] 内的元素按升序排序。

示例 `SELECT arrayPartialSort(2, [5, 9, 1, 3])`

### arrayPopBack

`arrayPopBack(arr)`

返回一个与 arr 相同但去掉了最后一个元素的数组。Array(T)

示例 `SELECT arrayPopBack([1, 2, 3]) AS res`

### arrayPopFront

`arrayPopFront(arr)`

适用于 1.1.0 起。返回一个与 arr 相同但不包含其第一个元素的数组。Array(T)

示例 `SELECT arrayPopFront([1, 2, 3]) AS res`

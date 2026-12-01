# array-functions · arrayProduct 至 arrayTopK

> 在 ClickHouse 查 array-functions 的参数、写法或返回结果时读。

### arrayProduct

`arrayProduct([func(x[, y1, ..., yN])], source_arr[, cond1_arr, ... , condN_arr])`

适用于 21.1.0 起。返回源数组中元素的乘积；如果提供了 lambda 函数，则返回其结果数组中元素的乘积。Float64

示例 `SELECT arrayProduct([1, 2, 3, 4])`

### arrayPushBack

`arrayPushBack(arr, x)`

返回一个与 arr 相同但在数组末尾多了一个值 x 的数组 Array(T)。

示例 `SELECT arrayPushBack(['a'], 'b') AS res`

### arrayPushFront

`arrayPushFront(arr, x)`

返回一个与 arr 相同的数组，但在数组开头额外包含一个值 x Array(T)。

示例 `SELECT arrayPushFront(['b'], 'a') AS res`

### arrayROCAUC

`arrayROCAUC(scores, labels[, scale[, partial_offsets]])`

适用于 20.4.0 起。别名 arrayAUC。返回接收者操作特性（ROC）曲线下的面积。Float64

示例 `SELECT arrayROCAUC([0.1, 0.4, 0.35, 0.8], [0, 0, 1, 1])`

### arrayRandomSample

`arrayRandomSample(arr, samples)`

适用于 23.10.0 起。一个数组，包含从输入数组中随机抽取的元素的样本。Array(T)

示例 `SELECT arrayRandomSample(['apple', 'banana', 'cherry', 'date'], 2) as res`

### arrayReduce

`arrayReduce(agg_f, arr1[, arr2, ... , arrN])`

适用于 1.1.0 起。返回聚合函数的结果。

示例 `SELECT arrayReduce('max', [1, 2, 3])`

### arrayReduceInRanges

`arrayReduceInRanges(agg_f, ranges, arr1[, arr2, ... ,arrN])`

适用于 20.4.0 起。返回一个数组，其中包含聚合函数在指定范围上的结果。Array(T)

### arrayRemove

`arrayRemove(arr, elem)`

别名 array_remove。返回源数组 Array(T) 的子集。

示例 `SELECT arrayRemove([1, 2, 2, 3], 2)`

### arrayResize

`arrayResize(arr, size[, extender])`

一个长度为 size 的数组。Array(T)

示例 `SELECT arrayResize([1], 3)`

### arrayReverse

`arrayReverse(arr)`

返回一个与原数组大小相同的数组，其中的元素顺序被反转。Array(T)

示例 `SELECT arrayReverse([1, 2, 3])`

### arrayReverseFill

`arrayReverseFill(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

适用于 20.1.0 起。返回一个数组，其中源数组的元素被 Lambda 函数的结果替换。Array(T)

示例 `SELECT arrayReverseFill(x -> not isNull(x), [1, null, 2, null]) AS res`

### arrayReverseSort

`arrayReverseSort([f,] arr [, arr1, ... ,arrN])`

适用于 1.1.0 起。如果未提供 lambda 函数，则返回按降序排序的数组 x；否则，

示例 `SELECT arrayReverseSort((x, y) -> y, [4, 3, 5], ['a', 'b', 'c']) AS res`

### arrayReverseSplit

`arrayReverseSplit(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

适用于 20.1.0 起。返回一个数组的数组。Array(Array(T))

示例 `SELECT arrayReverseSplit((x, y) -> y, [1, 2, 3, 4, 5], [1, 0, 0, 1, 0]) AS res`

### arrayRotateLeft

`arrayRotateLeft(arr, n)`

根据指定元素个数向左旋转后的数组 Array(T)。

示例 `SELECT arrayRotateLeft([1,2,3,4,5,6], 2) as res`

### arrayRotateRight

`arrayRotateRight(arr, n)`

适用于 23.8.0 起。按指定元素个数向右旋转后的数组 Array(T)

示例 `SELECT arrayRotateRight([1,2,3,4,5,6], 2) as res`

### arrayShiftLeft

`arrayShiftLeft(arr, n[, default])`

按指定元素个数向左移位后的数组 Array(T)

示例 `SELECT arrayShiftLeft([1,2,3,4,5,6], 2) as res`

### arrayShiftRight

`arrayShiftRight(arr, n[, default])`

适用于 23.8.0 起。元素向右移位指定个数后得到的数组。Array(T)

示例 `SELECT arrayShiftRight([1, 2, 3, 4, 5, 6], 2) as res`

### arrayShingles

`arrayShingles(arr, l)`

适用于 24.1.0 起。生成的 shingle 组成的数组。Array(T)

示例 `SELECT arrayShingles([1, 2, 3, 4], 3) as res`

### arrayShuffle

`arrayShuffle(arr [, seed])`

元素顺序被打乱的数组 Array(T)

示例 `SELECT arrayShuffle([1, 2, 3, 4])`

### arraySimilarity

`arraySimilarity(from, to, from_weights, to_weights)`

返回一个 Float64 值，表示基于加权 Levenshtein 距离计算得到的两个数组之间的相似度，取值范围在 0 到 1 之间。

示例 `SELECT arraySimilarity(['A', 'B', 'C'], ['A', 'K', 'L'], [1.0, 2, 3], [3.0, 4, 5])`

### arraySlice

`arraySlice(arr, offset [, length])`

从指定的 offset 位置开始，返回包含 length 个元素的数组切片 Array(T)

示例 `SELECT arraySlice([1, 2, NULL, 4, 5], 2, 3) AS res`

### arraySort

`arraySort([f,] arr [, arr1, ... ,arrN])`

适用于 1.1.0 起。如果未提供 lambda 函数，则返回按升序排序的数组 arr；否则，返回根据所提供 lambda 函数逻辑排序后的数组。Array(T)。

示例 `SELECT arraySort([1, 3, 3, 0])`

### arraySplit

`arraySplit(func(x[, y1, ..., yN]), source_arr[, cond1_arr, ... , condN_arr])`

适用于 20.1.0 起。返回一个由数组组成的数组 Array(Array(T))。

示例 `SELECT arraySplit((x, y) -> y, [1, 2, 3, 4, 5], [1, 0, 0, 1, 0]) AS res`

### arraySum

`arraySum([func(x[, y1, ..., yN])], source_arr[, cond1_arr, ... , condN_arr])`

返回源数组中元素的和；如果提供了 Lambda 函数，则返回其结果数组中元素的和。

示例 `SELECT arraySum([1, 2, 3, 4])`

### arraySymmetricDifference

`arraySymmetricDifference(arr1, arr2, ... , arrN)`

适用于 25.4.0 起。返回一个由所有源数组中未在全部数组中同时出现的去重元素组成的数组 Array(T)。

### arrayTopK

`arrayTopK([f,] K, arr [, arr1, ... ,arrN])`

适用于 26.6.0 起。返回 arr 中最多 K 个值最大的元素 (或 lambda 计算结果最大的元素) ，按降序排序。

示例 `SELECT arrayTopK(3, [1, 5, 2, 7, 3])`

# 注册表 Arrays · CARDINALITY 至 randomHadamardTransform

> 在 ClickHouse 26.11 查 注册表 Arrays 的参数、写法或返回结果时读。

### CARDINALITY

`CARDINALITY(x)`

等价名称 length。起始版本 1.1.0。参数类型 x String / FixedString / Array(T) / QBit。返回 UInt64。

示例 `SELECT length('Hello, world!')`

### OCTET_LENGTH

`OCTET_LENGTH(x)`

等价名称 length。起始版本 1.1.0。参数类型 x String / FixedString / Array(T) / QBit。返回 UInt64。

示例 `SELECT length('Hello, world!')`

### arrayAUC

`arrayAUC(scores, labels[, scale[, partial_offsets]])`

等价名称 arrayROCAUC。起始版本 20.4.0。参数类型 scores Array((U)Int*) / Array(Float*)；labels Array((U)Int*) / Enum；scale Bool。返回 Float64。

示例 `SELECT arrayROCAUC([0.1, 0.4, 0.35, 0.8], [0, 0, 1, 1])`

### arrayCombinations

`arrayCombinations(arr, k)`

起始版本 26.10.0。参数类型 arr Array(T)；k (U)Int*。返回 Array(Array(T))。

示例 `SELECT arrayCombinations([1, 2, 3], 2)`

### arrayFlattenedLength

`arrayFlattenedLength(arr)`

起始版本 26.9.0。参数类型 arr Array(T)。返回 UInt64。

示例 `SELECT arrayFlattenedLength([[1, 2], [3, 4]])`

### arrayMaxIndex

`arrayMaxIndex([func(x[, y1, ..., yN])], source_arr[, cond1_arr, ... , condN_arr])`

起始版本 26.10.0。参数类型 func(x[, y1, ..., yN]) Lambda function；source_arr Array(T)；cond1_arr, ... Array(T)。返回 UInt32。

示例 `SELECT arrayMaxIndex([5, 3, 2, 7])`

### arrayMinIndex

`arrayMinIndex([func(x[, y1, ..., yN])], source_arr[, cond1_arr, ... , condN_arr])`

起始版本 26.10.0。参数类型 func(x[, y1, ..., yN]) Lambda function；source_arr Array(T)；cond1_arr, ... Array(T)。返回 UInt32。

示例 `SELECT arrayMinIndex([5, 3, 2, 7])`

### arrayPRAUC

`arrayPRAUC(scores, labels[, partial_offsets])`

等价名称 arrayAUCPR。起始版本 20.4.0。参数类型 cores Array((U)Int*) / Array(Float*)；labels Array((U)Int*) / Array(Enum)。返回 Float64。

示例 `SELECT arrayAUCPR([0.1, 0.4, 0.35, 0.8], [0, 0, 1, 1])`

### arrayPackBitGroupsToFixedString

`arrayPackBitGroupsToFixedString(f, n, g, arr1[, arr2, ...])`

起始版本 26.10.0。参数类型 f Lambda function；n (U)Int8/16/32/64；g (U)Int8/16/32/64；arr1[, arr2, ...] Array(T)。返回 FixedString(n)。

示例 `SELECT arrayPackBitGroupsToFixedString(x -> x, 2, 4, [3, 0, 3, 1])`

### arrayPackBitGroupsToString

`arrayPackBitGroupsToString(f, g, arr1[, arr2, ...])`

起始版本 26.10.0。参数类型 f Lambda function；g (U)Int8/16/32/64；arr1[, arr2, ...] Array(T)。返回 String。

示例 `SELECT arrayPackBitGroupsToString(x -> x, 4, [3, 0, 3, 1])`

### arrayPackBitGroupsToUInt64

`arrayPackBitGroupsToUInt64(f, g, arr1[, arr2, ...])`

起始版本 26.10.0。参数类型 f Lambda function；g (U)Int8/16/32/64；arr1[, arr2, ...] Array(T)。返回 UInt64。

示例 `SELECT arrayPackBitGroupsToUInt64(x -> x, 4, [1, 2, 3])`

### arrayPackBitsToFixedString

`arrayPackBitsToFixedString(f, n, arr1[, arr2, ...])`

起始版本 26.10.0。参数类型 f Lambda function；n (U)Int8/16/32/64；arr1[, arr2, ...] Array(T)。返回 FixedString(n)。

示例 `SELECT arrayPackBitsToFixedString(x -> x, 2, [0, 0, 1, 1, 0, 0, 0, 0, 0, 0, 1, 1, 0, 0, 0, 1])`

### arrayPackBitsToString

`arrayPackBitsToString(f, arr1[, arr2, ...])`

起始版本 26.10.0。参数类型 f Lambda function；arr1[, arr2, ...] Array(T)。返回 String。

示例 `SELECT arrayPackBitsToString(x -> x, [0, 0, 1, 1, 0, 0, 0, 0])`

### arrayPackBitsToUInt64

`arrayPackBitsToUInt64(f, arr1[, arr2, ...])`

起始版本 26.10.0。参数类型 f Lambda function；arr1[, arr2, ...] Array(T)。返回 UInt64。

示例 `SELECT arrayPackBitsToUInt64(x -> x, [1, 0, 0, 0, 0, 0])`

### arrayPartialPermutations

`arrayPartialPermutations(arr, k)`

起始版本 26.10.0。参数类型 arr Array(T)；k (U)Int*。返回 Array(Array(T))。

示例 `SELECT arrayPartialPermutations([1, 2, 3], 2)`

### arrayPermutations

`arrayPermutations(arr)`

起始版本 26.10.0。参数类型 arr Array(T)。返回 Array(Array(T))。

示例 `SELECT arrayPermutations([1, 2, 3])`

### arrayRemoveAt

`arrayRemoveAt(arr, index)`

起始版本 26.10.0。参数类型 arr Array(T)；index (U)Int8/16/32/64。返回 Array(T)。

示例 `SELECT arrayRemoveAt([1, 2, 3, 4], 2)`

### array_position

`array_position(array, element)`

起始版本 26.8.0。参数类型 array Array(T)；element Any。返回 Nullable(UInt64)。

示例 `SELECT array_position(['a', 'b'], 'b')`

### array_remove

`array_remove(arr, elem)`

等价名称 arrayRemove。起始版本 25.11.0。返回 Array(T)。

示例 `SELECT arrayRemove([1, 2, 2, 3], 2)`

### array_union

`array_union(arr1, arr2, ..., arrN)`

等价名称 arrayUnion。起始版本 24.10.0。参数类型 arrN Array(T)。返回 Array(T)。

示例 `SELECT array_union([1, 2], [2, 3])`

### flatten

`flatten(arr)`

等价名称 arrayFlatten。起始版本 20.1.0。参数类型 arr Array(Array(T))。返回 Array(T)。

示例 `SELECT arrayFlatten([[[1]], [[2], [3]]])`

### notHas

`notHas(haystack, needle)`

起始版本 26.8.0。参数类型 haystack Array / Map / JSON。返回 UInt8。

示例 `SELECT notHas([1, 2, 3], 2)`

### randomHadamardTransform

`randomHadamardTransform(vector[, seed[, output_dims]])`

起始版本 26.7.0。参数类型 vector Array(BFloat16) / Array(Float32) / Array(Float64)；seed UInt*；output_dims UInt*。返回 Array(BFloat16), Array(Float32), Array(Float64)。

示例 `SELECT length(randomHadamardTransform([1, 2, 3, 4]::Array(Float32)))`

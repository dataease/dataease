# 注册表 Arrays · slice 至 zip

> 在 ClickHouse 26.11 查 注册表 Arrays 的参数、写法或返回结果时读。

### slice

`slice(arr, offset [, length])`

等价名称 arraySlice。起始版本 1.1.0。参数类型 arr Array(T) / QBit；offset (U)Int*；length (U)Int*。返回 Array(T)。

示例 `SELECT arraySlice([1, 2, NULL, 4, 5], 2, 3) AS res`

### unnest

`unnest(arr)`

等价名称 arrayJoin。起始版本 1.1.0。参数类型 arr Array(T)。

示例 `SELECT arrayJoin([1, 2, 3] AS src) AS dst, 'Hello', src`

### zip

`zip(arr1, arr2, ..., arrN)`

等价名称 arrayZipUnaligned。起始版本 20.1.0。参数类型 arr1, arr2, ..., arrN Array(T)。返回 Array(T), Tuple(T1, T2, ...)。

示例 `SELECT arrayZipUnaligned(['a'], [1, 2, 3])`

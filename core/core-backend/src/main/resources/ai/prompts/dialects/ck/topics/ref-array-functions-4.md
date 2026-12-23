# array-functions · arrayTranspose 至 range

> 在 ClickHouse 查 array-functions 的参数、写法或返回结果时读。

### arrayTranspose

`arrayTranspose(arr)`

适用于 26.4.0 起。转置后的二维数组，其中结果中的元素 [i][j] 等于输入中的元素 [j][i]。Array(Array(T))

示例 `SELECT arrayTranspose([[1, 2], [3, 4]])`

### arrayUnion

`arrayUnion(arr1, arr2, ..., arrN)`

适用于 24.10.0 起。返回一个包含源数组中所有不同元素的数组 Array(T)

### arrayUniq

`arrayUniq(arr1[, arr2, ..., arrN])`

对于单个参数，返回唯一元素的数量。对于多个参数，返回由各数组中相同位置的元素组成的唯一元组的数量。

示例 `SELECT arrayUniq([1, 1, 2, 2])`

### arrayWithConstant

`arrayWithConstant(N, x)`

返回一个包含 N 个元素且每个元素值都为 x 的数组。Array(T)

示例 `SELECT arrayWithConstant(3, 1)`

### arrayZip

`arrayZip(arr1, arr2, ... , arrN)`

返回一个数组，其元素是由源数组的元素分组形成的元组。元组中的数据类型与各输入数组的类型相同，且顺序与数组传入的顺序一致。Array(T)

示例 `SELECT arrayZip(['a', 'b', 'c'], [5, 2, 1])`

### arrayZipUnaligned

`arrayZipUnaligned(arr1, arr2, ..., arrN)`

适用于 20.1.0 起。返回一个数组，其中的元素是从源数组按元组分组得到的。元组中的数据类型与对应输入数组的类型相同，且顺序与数组传入的顺序一致。Array(T) 或 Tuple(T1, T2, ...)

示例 `SELECT arrayZipUnaligned(['a'], [1, 2, 3])`

### countEqual

`countEqual(arr, x)`

返回数组中等于 x 的元素个数。UInt64

示例 `SELECT countEqual([1, 2, NULL, NULL], NULL)`

### empty

`empty(arr)`

适用于 1.1.0 起。如果数组为空，则返回 1；如果数组非空，则返回 0，类型为 UInt8

示例 `SELECT empty([])`

### emptyArrayDate

`emptyArrayDate()`

一个空的 Date 数组。Array(T)

示例 `SELECT emptyArrayDate`

### emptyArrayDateTime

`emptyArrayDateTime()`

空的 DateTime 数组。Array(T)

示例 `SELECT emptyArrayDateTime`

### emptyArrayFloat32

`emptyArrayFloat32()`

一个空的 Float32 类型数组。Array(T)

示例 `SELECT emptyArrayFloat32`

### emptyArrayFloat64

`emptyArrayFloat64()`

一个空的 Float64 数组。Array(T)

示例 `SELECT emptyArrayFloat64`

### emptyArrayInt16

`emptyArrayInt16()`

空的 Int16 数组。Array(T)

示例 `SELECT emptyArrayInt16`

### emptyArrayInt32

`emptyArrayInt32()`

一个空的 Int32 数组。Array(T)

示例 `SELECT emptyArrayInt32`

### emptyArrayInt64

`emptyArrayInt64()`

一个空的 Int64 数组。Array(T)

示例 `SELECT emptyArrayInt64`

### emptyArrayInt8

`emptyArrayInt8()`

空 Int8 数组。Array(T)

示例 `SELECT emptyArrayInt8`

### emptyArrayString

`emptyArrayString()`

适用于 1.1.0 起。一个空的 String 类型数组。Array(T)

示例 `SELECT emptyArrayString`

### emptyArrayToSingle

`emptyArrayToSingle(arr)`

一个仅包含单个元素的数组，该元素的数据类型为该 Array 的默认类型。Array(T)

示例 `SELECT emptyArrayToSingle(a), emptyArrayToSingle(b), emptyArrayToSingle(c) FROM test`

### emptyArrayUInt16

`emptyArrayUInt16()`

一个空的 UInt16 数组。Array(T)

示例 `SELECT emptyArrayUInt16`

### emptyArrayUInt32

`emptyArrayUInt32()`

返回一个空的 UInt32 数组。Array(T)

示例 `SELECT emptyArrayUInt32`

### emptyArrayUInt64

`emptyArrayUInt64()`

空的 UInt64 数组。Array(T)

示例 `SELECT emptyArrayUInt64`

### emptyArrayUInt8

`emptyArrayUInt8()`

适用于 1.1.0 起。返回一个空的 UInt8 数组。Array(T)

示例 `SELECT emptyArrayUInt8`

### has

`has(haystack, needle)`

适用于 1.1.0 起。如果 haystack 包含指定的 needle 则返回 1，否则返回 0。UInt8

示例 `SELECT has([1, 2, 3], 2)`

### hasAll

`hasAll(set, subset)`

适用于 1.1.0 起。* 若 set 包含 subset 中的所有元素，则为 1。

示例 `SELECT hasAll([], [])`

### hasAny

`hasAny(arr_x, arr_y)`

* 如果 arr_x 和 arr_y 至少有一个相同元素，则返回 1。

示例 `SELECT hasAny([1], [])`

### hasSubstr

`hasSubstr(arr1, arr2)`

适用于 20.6.0 起。如果数组 arr1 包含数组 arr2，则返回 1，否则返回 0。返回类型：UInt8

示例 `SELECT hasSubstr([], [])`

### indexOf

`indexOf(arr, x)`

如果存在，返回 arr 中第一个 x 的索引（从 1 开始编号）。否则返回 0。UInt64

示例 `SELECT indexOf([5, 4, 1, 3], 3)`

### indexOfAssumeSorted

`indexOfAssumeSorted(arr, x)`

适用于 24.12.0 起。如果存在，则返回 arr 中第一个 x 的索引（从 1 开始编号）。否则返回 0。UInt64

示例 `SELECT indexOfAssumeSorted([1, 3, 3, 3, 4, 4, 5], 4)`

### kql_array_sort_asc

`kql_array_sort_asc(array1[, array2, ..., nulls_last])`

适用于 23.10.0 起。返回按升序排序后的数组组成的元组。Tuple(Array, ...)

示例 `SELECT kql_array_sort_asc([3, 1, 2])`

### kql_array_sort_desc

`kql_array_sort_desc(array1[, array2, ..., nulls_last])`

适用于 23.10.0 起。返回按降序排序的数组的元组。Tuple(Array, ...)

示例 `SELECT kql_array_sort_desc([3, 1, 2])`

### length

`length(x)`

别名 CARDINALITY, OCTET_LENGTH。返回 String/FixedString x 中的字节数，或数组 x 中的元素数量，类型为 UInt64。

示例 `SELECT length('Hello, world!')`

### notEmpty

`notEmpty(arr)`

适用于 1.1.0 起。对于非空数组返回 1，对于空数组返回 0，类型为 UInt8

示例 `SELECT notEmpty([1,2])`

### range

`range([start, ] end [, step])`

从 start 开始到 end - 1，步长为 step 的数值数组。Array(T)

示例 `SELECT range(5), range(1, 5), range(1, 5, 2), range(-1, 5, 2)`

# array-functions · replicate 至 reverse

> 在 ClickHouse 查 array-functions 的参数、写法或返回结果时读。

### replicate

`replicate(x, arr)`

适用于 1.1.0 起。返回一个与 arr 长度相同、填充为值 x 的数组。Array(T)

示例 `SELECT replicate(1, ['a', 'b', 'c'])`

### reverse

`reverse(arr | str)`

返回一个数组或字符串，其元素或字符的顺序被反转。

示例 `SELECT reverse([1, 2, 3, 4])`

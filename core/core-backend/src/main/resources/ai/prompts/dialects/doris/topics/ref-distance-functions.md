# distance functions · COSINE_DISTANCE 至 L2_DISTANCE

> 在 Apache Doris 3.x 查询 distance functions 的参数、写法或返回值时读。

### COSINE_DISTANCE

`COSINE_DISTANCE(<array1>, <array2>)`

计算两个向量（向量值为坐标）之间的余弦距离

示例 `SELECT COSINE_DISTANCE([1, 2], [2, 3]),COSINE_DISTANCE([3, 6], [4, 7])`

### INNER_PRODUCT

`INNER_PRODUCT(<array1>, <array2>)`

计算两个大小相同的向量的标量积

示例 `SELECT INNER_PRODUCT([1, 2], [2, 3]),INNER_PRODUCT([3, 6], [4, 7])`

### L1_DISTANCE

`L1_DISTANCE(<array1>, <array2>)`

计算 L1 空间中两点（向量值为坐标）之间的距离

示例 `SELECT L1_DISTANCE([4, 5], [6, 8]),L1_DISTANCE([3, 6], [4, 5])`

### L2_DISTANCE

`L2_DISTANCE(<array1>, <array2>)`

计算欧几里得空间中两点（向量值为坐标）之间的距离

示例 `SELECT L2_DISTANCE([4, 5], [6, 8]),L2_DISTANCE([3, 6], [4, 5])`

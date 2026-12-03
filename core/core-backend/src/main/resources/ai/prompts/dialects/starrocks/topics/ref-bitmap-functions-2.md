# bitmap functions · subdivide_bitmap 至 unnest_bitmap

> 在 StarRocks 3.5 查询 bitmap functions 的参数、写法或返回值时读。

### subdivide_bitmap

`BITMAP subdivide_bitmap(bitmap, length)`

将大 bitmap 拆成多个子 bitmap。

### to_bitmap

`BITMAP TO_BITMAP(expr)`

输入为取值在 0 ~ 18446744073709551615 区间的 unsigned bigint，输出为包含该元素的 bitmap。如果输入值不在该范围内，会返回 NULL。

示例 `select bitmap_to_string(to_bitmap(10))`

### unnest_bitmap

`unnest_bitmap(bitmap)`

unnest_bitmap 是一种表函数 (table function)，用于将一个 bitmap 展开成多行。

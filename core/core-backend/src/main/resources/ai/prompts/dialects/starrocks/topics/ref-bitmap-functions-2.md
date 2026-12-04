# bitmap functions · subdivide_bitmap 至 unnest_bitmap

> 在 StarRocks 3.5 从整数构造位图、分割大位图或把位图展开成成员行时读。

### subdivide_bitmap

`BITMAP subdivide_bitmap(bitmap, length)`

将大 bitmap 拆成多个子 bitmap。

### to_bitmap

`BITMAP TO_BITMAP(expr)`

输入为取值在 0 ~ 18446744073709551615 区间的 unsigned bigint，输出为包含该元素的 bitmap。如果输入值不在该范围内，会返回 NULL。

示例 `select bitmap_to_string(to_bitmap(10))`

### unnest_bitmap

`unnest_bitmap(bitmap)`

UNNEST_BITMAP 是在单源 SQL 的 FROM 中使用的表函数。例如位图中的成员为 2 和 7，展开后得到两行，要稳定排序需显式 ORDER BY。
计算字段按原行求值，若需要逐成员计算，先在数据集 SQL 展开。

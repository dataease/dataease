# StarRocks 3.5 排序与分页

> 按唯一键用 LIMIT、OFFSET 取第二页，或核对聚合表中每一行的含义时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。

```sql
SELECT order_id, amount FROM orders
ORDER BY order_id LIMIT 2 OFFSET 2
```

`LIMIT n OFFSET k` 跳过 k 行并最多返回 n 行。先按金额排序时，应追加唯一订单号以固定同额行的先后。非递归 WITH、JOIN 与窗口可组合。ROW_NUMBER 对每个分区单独编号，指定唯一排序键。使用聚合表时，先确定每行代表的分组，再选择能唯一标识分组的排序键。BITMAP 与 HLL 聚合状态不宜作为单个用户 ID。分页属于数据集 SQL。

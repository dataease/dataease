# StarRocks 3.5 类型、字面量与空值

> 选择金额精度、转换数据类型、处理 NULL 或区分空字符串时读。

金额保留 DECIMAL(p,s)；DATETIME 与 DATE 分别保留时分秒或仅保留日期。ARRAY、MAP、STRUCT 与 JSON 有不同的元素访问及返回类型。Bitmap/HLL 状态列需要各自的聚合函数，不能对序列化状态直接 SUM。

```sql
SELECT CAST('12.30' AS DECIMAL(10,2)), IFNULL(amount, 0) FROM orders
```

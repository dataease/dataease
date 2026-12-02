# Apache Doris 3.x 类型、字面量与空值

> 选择金额精度、转换数据类型、处理 NULL 或区分空字符串时读。

DECIMAL 精度与标度影响聚合结果。DATEV2 与 DATETIMEV2 的时间精度不同；格式化函数返回文本。ARRAY、MAP、STRUCT、JSON 的展开会改变行数。BITMAP 与 HLL 是聚合状态类型，读入已有指标时先明确物理列的数据模型。

```sql
SELECT CAST('12.30' AS DECIMAL(10,2)), COALESCE(NULLIF(city, ''), '未知') FROM orders
```

# KingbaseES V8 类型、字面量与空值

> 选择金额精度、转换数据类型、处理 NULL 或区分空字符串时读。

先确定数据库兼容模式，尤其是空字符串、隐式转换、未引用标识符和日期格式。货币计算使用 numeric，明确字符列与数值列的转换方向。DATE、TIMESTAMP、带时区时间戳的分组边界各不相同。

```sql
SELECT CAST('12.30' AS numeric(8,2)), COALESCE(NULLIF(city, ''), '未指定') FROM orders
```

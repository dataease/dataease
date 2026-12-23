# Elasticsearch SQL 8.17 类型、字面量与空值

> 选择金额精度、转换数据类型、处理 NULL 或区分空字符串时读。

一个 SQL 字段来自索引 mapping；text 适用于全文检索，精确分组及排序通常需要 keyword 子字段。标量计算要求单值，启用多值宽容选项会改变结果含义。日期映射、时区、嵌套字段与跨索引类型冲突都会影响可用表达式。

```sql
SELECT COALESCE(city.keyword, '未知') FROM "orders"
```

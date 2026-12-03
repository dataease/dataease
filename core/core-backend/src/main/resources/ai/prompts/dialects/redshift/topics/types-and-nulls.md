# Amazon Redshift 类型、字面量与空值

> 选择金额精度、转换数据类型、处理 NULL 或区分空字符串时读。

金额使用 DECIMAL(p,s)，混用浮点会影响求和与相等比较。TIMESTAMP 与 TIMESTAMPTZ 的时区语义不同；需要按本地日汇总时在截断前转换。SUPER 是半结构化值，用 PartiQL 路径按实际属性读取，JSON_PARSE 将 JSON 文本解析为 SUPER。

```sql
SELECT COALESCE(NULLIF(city, ''), '未指定') FROM orders
```

# ClickHouse 类型、字面量与空值

> 选择金额精度、转换数据类型、处理 NULL 或区分空字符串时读。

Decimal 适合定点金额。Nullable(T) 区分空值，LowCardinality(T) 仍遵循基础类型的比较规则。DateTime、DateTime64 及显式时区影响桶边界；带 OrNull 后缀的转换在无法解析时返回 NULL。对 Array 用 arrayJoin 展开会增加行数。

```sql
SELECT toDecimal64('12.30', 2), ifNull(toNullable(7), 0)
```

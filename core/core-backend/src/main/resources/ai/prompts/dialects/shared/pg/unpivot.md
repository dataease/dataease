固定渠道的列转行优先用 UNION ALL。

```sql
SELECT shop, 'web' AS channel, web AS amount FROM by_shop
UNION ALL
SELECT shop, 'store', store FROM by_shop
```

网店销售额 8、门店销售额 NULL 的一行输入会输出 web、8 和 store、NULL。需要排除空值时，在外层加 `WHERE amount IS NOT NULL`。

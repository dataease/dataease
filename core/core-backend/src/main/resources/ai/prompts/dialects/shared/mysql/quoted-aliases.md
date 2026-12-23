名称自身含反引号时写两次。字符串中的单引号也可写两次。双引号作为标识符引号依赖 ANSI_QUOTES，会话模式未知时用反引号。

```sql
SELECT o.`order` AS `order number`, o.`unit price`
FROM (SELECT 3 AS `order`, 12 AS `unit price`) AS o
```

返回一行，两列 `order number`、`unit price` 的值分别为 3、12。
SELECT 输出别名可用于 ORDER BY、GROUP BY 和 HAVING。WHERE 用输入列，或在外层查询中引用输出别名。

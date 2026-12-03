# 物理字段、表名与别名

> 引用名称含空格、保留字或反引号的物理字段，核对大小写、表别名和计算字段绑定时读。

从授权元数据取库名、表名和列名，保留原有拼写与大小写。每段名称分别用反引号包住，例如 `` `sales`.`order lines`.`order` ``。限定符之间的点写在引号外。名称自身含反引号时写两次。

```sql
SELECT o.`order` AS `order number`, o.`unit price`
FROM (SELECT 3 AS `order`, 12 AS `unit price`) AS o
```

返回一行，两列 `order number`、`unit price` 的值分别为 3、12。
给表取别名后，用该别名限定有歧义的列。SELECT 输出别名可用于 ORDER BY，WHERE 筛选时使用输入列或在外层查询中引用输出别名。

字符串值用单引号。双引号作为标识符引号依赖 ANSI_QUOTES，会话模式未知时用反引号。
计算字段从当前抽屉的字段列表绑定引用，SQL 的表别名和投影留在 SQL 编辑器。

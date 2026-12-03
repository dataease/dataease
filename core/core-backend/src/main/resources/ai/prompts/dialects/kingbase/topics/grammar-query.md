# KingbaseES V8 子查询、层次查询与行列转换

> 使用 DUAL、子查询、递归查询、PIVOT 行转列或 UNPIVOT 列转行时读。

### DUAL表查询

示例 `SELECT SYSDATE AS CURRENT_DATE_TIME FROM DUAL;`

### PIVOT行转列

在支持 V8 手册所列 PIVOT 的模式下，`PIVOT (SUM(amount) FOR channel IN ('web' AS web, 'store' AS store))` 按输入中未参与转换的列分组；若只剩 shop，就按店合计两个渠道。KingbaseES V009R001C010 的 PG 模式实测拒绝该写法。该模式或模式未知时用条件聚合：

```sql
SELECT shop, SUM(CASE WHEN channel = 'web' THEN amount END) AS web,
       SUM(CASE WHEN channel = 'store' THEN amount END) AS store
FROM sales GROUP BY shop
```

### SELECT子句（MySQL模式）

示例 `SELECT 字段值/列名 [as] 'alias'`

### UNPIVOT列转行

V8 手册中的 `UNPIVOT INCLUDE NULLS (amount FOR channel IN (web AS 'web', store AS 'store'))` 对网店销售额 8、门店销售额 NULL 的输入行输出 web、8 和 store、NULL。默认排除 NULL，仅输出 web、8。

V009R001C010 的 PG 模式实测拒绝 UNPIVOT。该模式或模式未知时可用 `SELECT shop, 'web' AS channel, web AS amount FROM by_shop UNION ALL SELECT shop, 'store', store FROM by_shop` 保留两行。如需排除空值，在外层加 `WHERE amount IS NOT NULL`。

### 使用子查询

`FROM (SELECT * FROM table1) AS alias_name 或者 FROM (SELECT * FROM table1)`

`FROM (VALUES ('anne', 'smith'), ('bob', 'jones'), ('joe', 'blow')) AS names(first, last)`

### 关于查询和子查询

`[WITH with_queries] SELECT select_list FROM table_expression [sort_specification]`

`FROM (SELECT * FROM table1) AS alias_name 或者 FROM (SELECT * FROM table1)`

`FROM (VALUES ('anne', 'smith'), ('bob', 'jones'), ('joe', 'blow')) AS names(first, last)`

示例 `SELECT * FROM table1;`

### 层次查询示例

示例 `SELECT LEVEL, LPAD (' ', 2 * (LEVEL - 1)) || ename "employee", empno, mgr FROM emp START WITH mgr IS NULL CONNECT BY PRIOR empno = mgr;`

### 查询结果排序

`ORDER BY expression [ ASC | DESC | USING operator ] [ NULLS { FIRST | LAST } ] [, ...]`

示例 `SELECT name FROM distributors ORDER BY code;`

### 递归查询求值

示例 `WITH RECURSIVE included_parts(sub_part, part, quantity) AS ( SELECT sub_part, part, quantity FROM parts WHERE part = 'our_product' UNION ALL SELECT p.sub_part, p.part, p.quantity FROM included_parts pr, parts p WHERE p.part = pr.sub_part ) SELECT sub_part, SUM(quantity) AS total_quantity FROM included_parts GROUP BY sub_part`

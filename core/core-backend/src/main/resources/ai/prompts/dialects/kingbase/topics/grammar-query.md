# KingbaseES V8 子查询、层次查询与行列转换

> 使用 DUAL、子查询、递归查询、PIVOT 行转列或 UNPIVOT 列转行时读。

### DUAL表查询

示例 `SELECT SYSDATE AS CURRENT_DATE_TIME FROM DUAL;`

### PIVOT行转列

在所有兼容模式下，固定渠道的行转列首先使用 PostgreSQL 条件聚合，按店合计两个渠道的金额。某店没有对应渠道时，该列为 SQL NULL。

```sql
SELECT shop, SUM(CASE WHEN channel = 'web' THEN amount END) AS web,
       SUM(CASE WHEN channel = 'store' THEN amount END) AS store
FROM sales GROUP BY shop
```

仅当 PostgreSQL 写法无法满足需求、且确认版本和模式支持时，可尝试 `PIVOT (SUM(amount) FOR channel IN ('web' AS web, 'store' AS store))`。它按输入中未参与转换的列分组。V009R001C010 的 PG 模式实测拒绝此语法。

### SELECT子句（MySQL模式）

示例 `SELECT 字段值/列名 [as] 'alias'`

### UNPIVOT列转行

固定渠道的列转行首先使用以下查询。

```sql
SELECT shop, 'web' AS channel, web AS amount FROM by_shop
UNION ALL
SELECT shop, 'store', store FROM by_shop
```

网店销售额 8、门店销售额 NULL 的一行输入会输出 web、8 和 store、NULL。
需要排除空值时，在外层加 `WHERE amount IS NOT NULL`。

若 PostgreSQL 写法仍无法满足需求，且已确认版本和模式支持，可使用 V8 的行列转换子句。

```sql
UNPIVOT INCLUDE NULLS (amount FOR channel IN (web AS 'web', store AS 'store'))
```

省略 INCLUDE NULLS 时只输出 web、8。V009R001C010 的 PG 模式实测拒绝 UNPIVOT。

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

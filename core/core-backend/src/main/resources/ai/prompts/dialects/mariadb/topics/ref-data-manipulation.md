# MariaDB 13.0.2 的联表、集合运算和子查询

> 写 JOIN、UNION、INTERSECT、EXCEPT、CTE 或分页查询，检查重复行、空集与 NULL 的结果时读。

以下完整查询使用数据集 SQL 编辑器。计算字段抽屉使用已经绑定的字段和公式，联表、分组粒度和分页由数据集查询确定。

### Comment Syntax

普通块注释用 `/* 说明 */`；行注释用 `-- 说明`，双减号后留一个空格。

### DUAL

常量表达式可以省略 FROM。`SELECT 1 + 1 FROM DUAL` 和 `SELECT 1 + 1` 均返回一行 2。

### EXCEPT

差集保留仅存在于左侧的行，默认去重。`SELECT 1 AS n EXCEPT SELECT 2` 返回一行 1。13.0.2 的 EXCEPT ALL 按行扣除右侧出现的次数，最低为零。

### GROUP BY

`SELECT customer_id, COUNT(*) FROM orders GROUP BY customer_id` 对每个客户返回一行。
WHERE 先筛订单，HAVING 再筛分组。COUNT(*) 统计行数，COUNT(amount) 只统计 amount 有值的行。

### INTERSECT

交集返回两侧都有的行，默认去重。`SELECT 2 AS n INTERSECT SELECT 2` 返回一行 2。
13.0.2 的 INTERSECT ALL 按两侧出现次数中的较小值保留重复行。

### JOIN Syntax

{{shared:mysql/left-join}}

### LIMIT

{{shared:mysql/pagination}}

上例的排序与分页子句等价于 `ORDER BY order_id LIMIT 2, 2`。

### Non-Recursive Common Table Expressions Overview

以下查询返回有已付款订单的客户。CTE 的名字只在当前语句内可用。

```sql
WITH paid AS (SELECT customer_id FROM orders WHERE status = 'paid')
SELECT DISTINCT customer_id FROM paid
```

### ORDER BY

按非唯一键排序分页时追加唯一键，例如 `ORDER BY amount DESC, order_id ASC`。最终结果的顺序由最外层 ORDER BY 决定。

### Precedence Control in Table Operations

默认模式下 INTERSECT 先于 UNION 和 EXCEPT。Oracle 模式下三者优先级相同。
混用时按业务顺序加括号，作用于整个集合的 ORDER BY 和 LIMIT 写在末尾。

### Recursive Common Table Expressions Overview

{{shared:mysql/recursive-cte}}

### Row Subqueries

`WHERE (customer_id, region) = (SELECT id, region FROM selected_customer)` 按位置比较两列。右侧应至多一行。空结果的相等比较为未知；多行报错。

### SELECT

`SELECT amount AS paid_amount FROM orders WHERE amount > 0 ORDER BY paid_amount`
先按输入金额筛行，再按输出别名排序。

### SELECT ... OFFSET ... FETCH

MariaDB 10.6 起支持标准分页。
按唯一订单号取固定长度第二页用 `ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY`。
要保留末位金额的所有并列，使用 `ORDER BY amount DESC FETCH FIRST 2 ROWS WITH TIES`，可能返回两行以上。
WITH TIES 必须有 ORDER BY。

### SELECT WITH ROLLUP

`SELECT year, SUM(sales) FROM booksales GROUP BY year WITH ROLLUP` 依次计算各年合计和总计。
合计行中被汇总的分组列显示为 NULL；明细本身也可能有 NULL。

{{shared:mysql/subqueries}}

### Subqueries in a FROM Clause

先在派生表中按客户算总额，外层再求这些总额的平均值。

```sql
SELECT AVG(t.total) AS avg_customer_total
FROM (SELECT customer_id, SUM(amount) AS total
      FROM orders GROUP BY customer_id) AS t
```

### Subquery Limitations

用 IN、ALL、ANY、SOME 比较子查询时，13.0.2 限制在该子查询直接使用 LIMIT。要筛前两名，可先用派生表按唯一顺序截取两行，再从派生表读取比较键。

### UNION

{{shared:mysql/sets}}

### WITH

`WITH x AS (SELECT 2 AS n), y AS (SELECT n + 1 AS n FROM x) SELECT n FROM y`
返回 3。递归引用使用 WITH RECURSIVE 并限制终止条件。13.0.2 的 CYCLE 列表可配合 RESTRICT 在递归中检测环。

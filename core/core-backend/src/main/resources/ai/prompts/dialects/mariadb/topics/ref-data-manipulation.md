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

在连接条件中限定已付款订单：

```sql
FROM customers c LEFT JOIN orders o
  ON o.customer_id = c.id AND o.status = 'paid'
```

这样保留所有客户，无已付款订单时订单列补 NULL。在 WHERE 再限定右侧状态会滤掉补空行。
右侧一个键对应多行时，一个客户也会输出多行。

### LIMIT

`ORDER BY order_id LIMIT 2 OFFSET 2` 跳过两行并最多取两行，等价于 `ORDER BY order_id LIMIT 2, 2`。四行按唯一订单号 1 至 4 排序时结果为 3、4。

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

以下查询返回 1、2、3。锚点确定列的类型；递归拼接路径时，在锚点 CAST 到足够的宽度。

```sql
WITH RECURSIVE seq(n) AS (
  SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 3
)
SELECT n FROM seq ORDER BY n
```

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

### Scalar Subqueries

标量子查询要求一列、至多一行。`SELECT (SELECT 3 WHERE 1 = 0) AS value` 返回一行 NULL，子查询产生多行时报错。

### Subqueries and ALL

`SELECT 5 > ALL (SELECT 2 UNION ALL SELECT 3)` 返回 1。
空集上的 ALL 为真；存在使比较为假的行时为假，其余比较中有未知值时结果为 NULL。

### Subqueries and ANY

`SELECT 2 = ANY (SELECT 2 UNION ALL SELECT 3)` 返回 1。
SOME 是 ANY 的别名。空集上的 ANY 为假；无匹配且有未知比较结果时返回 NULL。

### Subqueries and EXISTS

`WHERE EXISTS (SELECT 1 FROM orders o WHERE o.customer_id = c.id)` 仅判断匹配行是否存在，保留有订单的外层客户。

### Subqueries and JOINs

客户有多笔订单时，上述 EXISTS 仍只保留每个匹配的外层客户行一次。改为 INNER JOIN 会为每笔匹配订单输出一行；按客户计数前先确认粒度。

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

各分支列数相同，按列的位置组合，输出列名取第一支。`SELECT 1 AS n UNION ALL SELECT 1` 返回两行 1；改用 UNION 后只有一行。

### WITH

`WITH x AS (SELECT 2 AS n), y AS (SELECT n + 1 AS n FROM x) SELECT n FROM y`
返回 3。递归引用使用 WITH RECURSIVE 并限制终止条件。13.0.2 的 CYCLE 列表可配合 RESTRICT 在递归中检测环。

# StarRocks 3.5 SELECT 查询子句、谓词与连接

> 在 StarRocks 3.5 查询联表、半连接、反连接、集合运算、排序和分页的 SELECT 子句时读。

### Alias

用表别名限定字段，用列别名命名结果。

示例 `SELECT o.amount AS paid_amount FROM orders AS o`

### Anti Join

返回右侧没有匹配项的左行。

示例 `SELECT c.id FROM customers AS c LEFT ANTI JOIN orders AS o ON c.id = o.customer_id`

### Arithmetic operator

按乘除先于加减计算，可用括号改变顺序。

示例 `SELECT 2 + 3 * 4`

### Between Operator

包含两端的边界值。

示例 `SELECT order_id FROM orders WHERE amount BETWEEN 10 AND 20`

### Comparison operators

用 IS NULL 判断空值。普通等号对 NULL 的比较产生未知值。

示例 `SELECT order_id FROM orders WHERE amount >= 10`

### Correlated subquery

子查询引用当前外层客户，只判断是否存在匹配行。

示例 `SELECT c.id FROM customers AS c WHERE EXISTS (SELECT 1 FROM orders AS o WHERE o.customer_id = c.id)`

### Cross Join

结果行数是两侧行数的乘积。

示例 `SELECT p.id, c.region FROM products AS p CROSS JOIN regions AS c`

### DISTINCT

按投影中所有列的组合消除重复行。

示例 `SELECT DISTINCT customer_id FROM orders`

### Equi-join and Non-equi-join

等值连接常用于主外键匹配。区间匹配用不等条件，并留意区间重叠。

示例 `SELECT o.order_id, b.label FROM orders AS o JOIN bands AS b ON o.amount >= b.low AND o.amount < b.high`

### EXCEPT / MINUS

返回仅在左侧出现的不同记录。MINUS 是等价写法。

示例 `SELECT 1 AS x EXCEPT SELECT 2 AS x`

### GROUP BY

每个地区产生一行汇总。

示例 `SELECT region, SUM(amount) FROM orders GROUP BY region`

### GROUPING SETS

同时按地区和全表汇总。ROLLUP 生成逐级小计，CUBE 生成各维度组合。

示例 `SELECT region, SUM(amount) FROM orders GROUP BY GROUPING SETS ((region), ())`

### HAVING

对分组后的结果应用条件。

示例 `SELECT region, COUNT(*) FROM orders GROUP BY region HAVING COUNT(*) > 1`

### In Operator

保留状态命中集合的行。NOT IN 的右侧含 NULL 时要考虑三值逻辑。

示例 `SELECT order_id FROM orders WHERE status IN ('paid', 'sent')`

### Inner Join

只返回满足连接条件的行对。

示例 `SELECT o.order_id FROM orders AS o INNER JOIN customers AS c ON o.customer_id = c.id`

### INTERSECT

返回两侧共同拥有的不同记录。

示例 `SELECT 1 AS x INTERSECT SELECT 1 AS x`

### Join

连接前确认键是否唯一。右侧同一键有多行会让左侧明细重复。

示例 `SELECT o.order_id, c.region FROM orders AS o JOIN customers AS c ON o.customer_id = c.id`

### Like Operator

百分号匹配任意长度的字符序列，下划线匹配一个字符。

示例 `SELECT name FROM customers WHERE name LIKE 'Li%'`

### LIMIT

取排序后的前十行。

示例 `SELECT order_id FROM orders ORDER BY order_id LIMIT 10`

### Logical Operator

用 AND、OR、NOT 组合谓词，括号明确分组。

示例 `SELECT order_id FROM orders WHERE amount > 0 AND (status = 'paid' OR status = 'sent')`

### Noncorrelated subquery

子查询独立求客户集合，外层按成员关系筛选。

示例 `SELECT order_id FROM orders WHERE customer_id IN (SELECT id FROM customers)`

### OFFSET

跳过前二十行。排序键应足以唯一定位记录。

示例 `SELECT order_id FROM orders ORDER BY order_id LIMIT 10 OFFSET 20`

### ORDER BY

主排序键相同时由订单号决定顺序。

示例 `SELECT order_id, amount FROM orders ORDER BY amount DESC, order_id ASC`

### Outer Join

左外连接保留全部左侧行，没有匹配时右侧列为 NULL。也支持 RIGHT 和 FULL OUTER JOIN。

示例 `SELECT c.id, o.order_id FROM customers AS c LEFT OUTER JOIN orders AS o ON c.id = o.customer_id`

### PIVOT

把状态值展开成汇总列。源表多余列会参与隐式分组，可先投影所需字段。

示例 `SELECT * FROM orders PIVOT (SUM(amount) FOR status IN ('paid', 'sent'))`

### Regular Expression Operator

REGEXP 按正则模式匹配字符串。模式以 ^ 锚定开头时，才限定从字符串开头匹配。

示例 `SELECT name FROM customers WHERE name REGEXP '^Li'`

### Self Join

同一张表以两个别名分别代表员工和经理。

示例 `SELECT e.id, m.name FROM employees AS e LEFT JOIN employees AS m ON e.manager_id = m.id`

### Semi Join

右侧至少匹配一次时保留左行，多条匹配也只保留该左行一次。

示例 `SELECT c.id FROM customers AS c LEFT SEMI JOIN orders AS o ON c.id = o.customer_id`

### UNION

UNION ALL 保留两行。UNION 对两侧相同结果去重。

示例 `SELECT 1 AS x UNION ALL SELECT 1 AS x`

### WITH

非递归公共表表达式只在当前查询有效。

示例 `WITH recent AS (SELECT order_id FROM orders WHERE amount > 0) SELECT order_id FROM recent`

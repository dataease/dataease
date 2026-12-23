# JOIN Expressions · INNER JOIN 至 USING

> 用 JOIN、LEFT JOIN、NATURAL JOIN 或 USING 关联 mongosqld 映射表，检查未匹配行和重复行时读。

以下例子假设两张映射表按部门编号关联。等号只匹配两边非 NULL 的相同值。先核对映射列的类型，以及部门编号在右表是否唯一；每匹配一对就输出一行。

### INNER JOIN

`orders o INNER JOIN departments d ON o.department_id=d.id`

### JOIN

`orders o JOIN departments d ON o.department_id=d.id`

### LEFT JOIN

`orders o LEFT JOIN departments d ON o.department_id=d.id`

保留所有订单，未匹配的部门列为 NULL。若仍要保留没有符合条件部门的订单，把部门筛选条件放在 ON。

### NATURAL JOIN

`orders NATURAL JOIN departments`

按两表全部同名列连接。映射新增同名列会改变匹配条件，固定业务键时优先显式写 ON 或 USING。

### RIGHT JOIN

`orders o RIGHT JOIN departments d ON o.department_id=d.id`

保留所有部门，未匹配的订单列为 NULL。

### USING

`orders JOIN departments USING (department_id)`

此例要求两边都映射出了 department_id。连接条件、表别名和关联粒度在数据集 SQL 中确定。

# JOIN Expressions · INNER JOIN 至 USING

> 在 MongoDB Connector for BI 2.x 查 JOIN Expressions 的参数、写法或返回结果时读。

### INNER JOIN

`orders o INNER JOIN departments d ON o.department_id=d.id`

### JOIN

`orders o JOIN departments d ON o.department_id=d.id`

### LEFT JOIN

`orders o LEFT JOIN departments d ON o.department_id=d.id`

### NATURAL JOIN

`orders NATURAL JOIN departments`

### RIGHT JOIN

`orders o RIGHT JOIN departments d ON o.department_id=d.id`

### USING

`orders JOIN departments USING (department_id)`

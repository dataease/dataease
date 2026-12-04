按字符截取优先使用 PostgreSQL 的 SUBSTRING，从 1 开始计数。`SUBSTRING('沪A' FROM 2 FOR 1)` 得到 A，`SUBSTRING('orders', 2, 3)` 得到 rde。
计算字段可用 `SUBSTRING([工单代码], 1, 2)` 绑定文本字段并预览截取结果。

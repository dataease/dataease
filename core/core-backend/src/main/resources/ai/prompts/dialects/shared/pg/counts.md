`COUNT(*)` 计行，`COUNT(expr)` 计非空值，`COUNT(DISTINCT expr)` 计不同的非空值。金额为 2、2、NULL 时，COUNT(*)、COUNT(amount)、COUNT(DISTINCT amount) 分别得到 3、2、1。精确去重人数可用 `COUNT(DISTINCT customer_id)`。

若 WHERE 筛掉全部输入且没有 GROUP BY，这三种 COUNT 均返回 0，SUM(amount) 返回 NULL。有 GROUP BY 且没有任何分组时，结果是零行。

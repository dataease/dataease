普通 GROUP BY 每组返回一行。金额 10、10、25 按 `GROUP BY amount` 分组后，金额 10 有两笔、`SUM(amount)` 为 20，金额 25 有一笔、合计 25。
`COUNT(*)` 计所有行，`COUNT(amount)` 只计非空金额，`COUNT(DISTINCT amount)` 精确统计不同的非空金额。
再加入一行 NULL 后，对四行整体执行以下查询，结果依次为 4、3、2。

```sql
SELECT COUNT(*), COUNT(amount), COUNT(DISTINCT amount) FROM orders
```

去重人数可用 `COUNT(DISTINCT customer_id)`。完整分组查询写在数据集 SQL 中，计算字段须选用编辑器支持的聚合公式，绑定字段并预览，再按图表分组粒度验证。

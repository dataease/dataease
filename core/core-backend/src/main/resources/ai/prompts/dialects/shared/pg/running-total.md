按金额排序并逐行累计时，显式使用 ROWS，且让 order_id 能确定并列行的先后。

```sql
SUM(amount) OVER (ORDER BY amount, order_id
                  ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
```

对 10、10、25 三笔，逐行累计为 10、20、45。只写 ORDER BY amount 的默认帧会把同额行一起计入，得到 20、20、45。
按客户分别累计时，按客户分区并按订单号排序。订单号需在客户内确定唯一顺序。
`SUM(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)`。

窗口放在数据集原生 SQL 中。计算字段助手的普通聚合公式 `SUM([金额])` 按图表粒度取值，不能指定 OVER、排序或窗口帧。

# MongoDB Connector for BI 的分组汇总与明细排序

> 需要每组一行、去重人数、并列排名、累计金额或稳定的明细顺序时读。

用 `GROUP BY amount` 汇总映射后的关系行。金额 10、10、25 按金额分组后，
`COUNT(*)` 为 2、1，`SUM(amount)` 为 20、25。求去重人数可按组使用 `COUNT(DISTINCT customer_id)`。
总体标准差用 STDDEV_POP 或 STD，样本标准差用 STDDEV_SAMP。

若只需按金额展示每笔明细，
可用 `SELECT order_id, amount FROM orders ORDER BY amount DESC, order_id`。
金额相同的行按唯一订单号排序，排序本身不生成名次或累计值。连接器的支持清单列出分组聚合，没有列出 RANK、ROW_NUMBER 或 OVER 窗口。
需要逐行名次或累计时，应在具备窗口能力的后续处理环节基于有序明细计算；需要保留并列名次时以金额决定并列。

以上为原生 SQL。计算字段的行级公式只使用编辑器支持的表达式；完整分组、排序和窗口子句不能写入行级公式。

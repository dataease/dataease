# MongoDB Connector for BI 明细分析与去重结果

> 按组排名、累计金额、并列顺序或去重人数时读。

对映射后的非空客户 ID 去重。对已有分组结果求总体标准差用 STDDEV_POP 或 STD；样本标准差用 STDDEV_SAMP。需要稳定分页时在有序关系行中按唯一键截取。

原生 SQL 表达式：

```sql
COUNT(DISTINCT customer_id)
```

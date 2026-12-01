# GaussDB PREDICT BY 调用已有模型

> 需要用已训练的 GaussDB 模型对关系行预测时读。

前提是目标库已有模型，并且调用方有读取特征列和使用模型的权限。模型名及输入特征顺序应来自实际训练配置。假设已训练模型 demand_model 的特征依次为价格、促销天数，可对每行计算预测结果。

```sql
SELECT item_id, PREDICT BY demand_model (FEATURES price, promotion_days) AS estimate
FROM campaign_items
```

结果类型由模型任务决定。公开查询语法 PREDICT BY 负责选择内部 db4ai_predict_by_* 实现；不要将新增、训练模型的管理语句加入只读查询。

[PREDICT BY](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0662.html)

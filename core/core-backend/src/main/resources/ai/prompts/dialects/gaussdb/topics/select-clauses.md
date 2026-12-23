# GaussDB DISTINCT ON、分组集合、抽样与递归 CTE

> 取每组首行（如每位客户最新一单）、计算分级小计、抽样或展开层级时读。

{{shared:pg/distinct-on}}

{{shared:pg/grouping}}

{{shared:pg/recursive}}

MATERIALIZED 或 NOT MATERIALIZED 约束中间结果的物化策略。需要重用窗口定义可用 WINDOW。使用 TABLESAMPLE 或 REPEATABLE 抽样时记录所用方法、比例及种子。

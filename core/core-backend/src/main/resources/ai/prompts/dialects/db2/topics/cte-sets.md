# 公用表表达式、递归、集合与 VALUES

> 需要按层级展开物料、生成短序列、合并或比较两组明细、按样本推导表列时读。

### WITH 与递归 CTE

先为列定名并选好锚点类型；递归成员用 UNION ALL，引入前一轮结果，设置终止条件。Db2 基本形式只写 WITH。字符路径在锚点 CAST 成能容纳完整结果的宽度。

```sql
WITH levels(n) AS (
  VALUES CAST(1 AS INTEGER)
  UNION ALL
  SELECT n + 1 FROM levels WHERE n < 3
)
SELECT n FROM levels ORDER BY n
```

结果 1、2、3。递归成员的聚合、分组和递归引用位置受限制；可在外层聚合。

### UNION、INTERSECT、EXCEPT、MINUS 与 VALUES

UNION 合并并去重，INTERSECT 取交集，EXCEPT（兼容名称 MINUS）保留左侧独有值；ALL 保留相应重数。如左侧 1、1、2，右侧 1，EXCEPT ALL 返回 1、2。每侧列数相同且对应类型兼容；按最终结果的列名排序。VALUES (1,10),(2,20) 可在 FROM 中用 AS t(id,amount) 定名。

外层 WITH 可以用多个逗号分隔的 CTE。IBM 手册将 CTE 内再嵌套 WITH 列为 11.5 Mod Pack 2 起的 Netezza 兼容增强；需要跨修订级运行时，可在同一个外层 WITH 定义各层。

# Calcite 聚合层级、集合运算与子查询

> 按维度汇总、保留或去除重复行、比较子查询和检查是否存在匹配时读。

WHERE 过滤输入行，GROUP BY 生成分组，HAVING 过滤组。未聚合的投影表达式须由分组键确定。`GROUP BY ()` 在全体输入上构造一组。
`ROLLUP(a,b)` 产生细分组、a 的小计和总计；`CUBE(a,b)` 枚举维度组合；`GROUPING SETS ((a), (b), ())`
精确列出分组层级。用 GROUPING 或 GROUPING_ID 识别汇总补出的 NULL。给聚合单独过滤可写
`SUM(x) FILTER (WHERE x>0)`。

`UNION ALL` 保留所有行；`UNION` 对结果去重；`INTERSECT` 求共同的行；`EXCEPT` 返回只在左侧的行。后两者的 ALL
形式按出现次数相交或相减。各分支按位置对齐列数与可转换的类型，最终的 ORDER BY 作用于组合结果。本配置拒绝 MINUS 别名，差集使用 EXCEPT。

```sql
WITH amounts(id, amount) AS (VALUES (1,10), (1,20), (2,5))
SELECT id, SUM(amount) AS total FROM amounts
GROUP BY id HAVING SUM(amount)>5
```

结果一行 `(1,30)`。`WITH name(col, ...) AS (query)` 为后续表达式命名。本宿主默认解析器拒绝 WITH
RECURSIVE。多个固定中间步骤可用逗号分隔的普通 CTE，后面的 CTE 可引用前面定义的名称。

标量子查询需一列；零行返回 NULL，多行不能作为单值。EXISTS 只检验是否有行。IN、NOT IN、ANY/SOME、ALL 使用 SQL 三值逻辑，
右侧含 NULL 时 NOT IN 可能得到 UNKNOWN；需要判断“没有对应键”时，按关联条件使用 NOT EXISTS。

聚合调用可对单个聚合写 DISTINCT、FILTER (WHERE p)，按 TRUE 的行贡献值。例如
`SELECT SUM(x) FILTER (WHERE x>1) FROM (VALUES(1),(2),(3)) AS t(x)` 得到 5。GROUP
BY DISTINCT 去除重复的分组集。选择有序聚合时用其支持的 WITHIN GROUP (ORDER BY ...)，如 LISTAGG
对字符分组排序拼接。WITHIN DISTINCT (键) 在对应键上去重；本包的 SUM 样本在本地生成执行代码时失败。PERCENTILE_CONT /
DISC 的排序集形式也需可执行的适配器计划。

依据为
[Calcite 1.35.0 Grammar](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#grammar)
和该版本的聚合函数参考。宿主 1.35.40-de，检索日期 2026-12-01。

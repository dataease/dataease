# 分组小计、集合与透视

> 多层汇总、去重并集、集合差交、列转行或行转列时读。

GROUP BY 按键压缩结果。HAVING 筛选聚合后分组。GROUPING SETS 明确列出组合，ROLLUP 从左到右生成层级小计，CUBE 枚举所有组合。GROUPING(key) 及 GROUPING_ID 区分数据本身为 NULL 和汇总占位。空分组 `()` 产生总计。
UNION ALL 保留所有行，UNION 去重。INTERSECT 和 EXCEPT 分别取交集和左侧独有的不同值，比较时把两个 NULL 视为相等。各分支列数相同、按位置类型可转换，列名取第一支。最终 ORDER BY 位于整个集合之后。
PIVOT 按指定列表把行值变成列，先聚合。UNPIVOT 把多列转成值/名称对并跳过原列的 NULL。只将所需分组列送入 PIVOT，防止额外列意外切分。

    SELECT [A], [B]
    FROM (VALUES ('A',3),('A',4),('B',2)) AS s(k,amount)
    PIVOT (SUM(amount) FOR k IN ([A],[B])) AS p

结果为一行 7、2。

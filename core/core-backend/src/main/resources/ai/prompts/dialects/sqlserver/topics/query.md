# 查询块、连接、APPLY 与递归 CTE

> 筛选、不同粒度的连接、相关子查询、外连接保留空行、递归树、FROM 行源，或 DE 预览提示 ORDER BY 无效、输出列缺少名称时读。

SELECT [DISTINCT] 选择表达式，可接 FROM、WHERE、GROUP BY、HAVING、WINDOW、ORDER BY、FOR、OPTION。列别名可用于最终 ORDER BY，同一查询块的 WHERE、GROUP BY 用原表达式。EXISTS 检查至少一行。NOT EXISTS 适合含 NULL 的反连接。标量子查询必须最多一行。VALUES 派生表指定表和列别名。

DE 单源数据集会把这段查询作为派生表预览。给每个计算表达式、聚合和常量输出唯一列名，例如 `SUM(amount) AS total_amount`。只需计算排名或累计值时，把排序写在 `OVER (...)` 里即可。取前 N 行时在同一查询块配合 TOP 和 ORDER BY。SQL Server 2012 起，保留所有行的排序查询可写 `ORDER BY id OFFSET 0 ROWS`。派生表中的排序用于选取行，最终展示顺序由最外层查询或图表排序决定。
INNER、LEFT/RIGHT/FULL OUTER JOIN 指定 ON。外连接保留侧的行需要保留时，把对另一侧的限制放入 ON。CROSS JOIN 是笛卡尔积。CROSS APPLY 为每个左行计算右侧表表达式。OUTER APPLY 在右侧无行时补 NULL。

    SELECT a.id, p.amount
    FROM (VALUES (1),(2)) AS a(id)
    OUTER APPLY (
      SELECT TOP (1) x.amount FROM (VALUES (1,4),(1,9)) AS x(id,amount)
      WHERE x.id = a.id ORDER BY x.amount DESC
    ) AS p

结果为 (1,9) 和 (2,NULL)。WITH 定义的 CTE 只在紧随的一条语句中可见。递归 CTE 用锚点 UNION ALL 递归成员，递归分支必须能终止。外层 OPTION (MAXRECURSION n) 控制次数。例如 `WITH n(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM n WHERE i<3) SELECT TOP (3) i FROM n ORDER BY i` 选出 1、2、3。

FOR BROWSE 是旧式客户端检索行标识与来源信息的选项，数据集结果应显式投影确定的列。

树查询优先用 PostgreSQL 的 WITH RECURSIVE，从种子行开始，用 UNION ALL 沿父子键扩展。递归列类型要稳定，并设置终止条件。同一 WITH 中的多个 CTE 只写一次 RECURSIVE。
例如 `WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM seq WHERE n<3) SELECT n FROM seq ORDER BY n` 依次得到 1、2、3。

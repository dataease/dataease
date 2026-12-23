`left UNION [ALL|DISTINCT] right` 默认去重，ALL 保留重复。各分支列数相同，按位置合并兼容类型，输出列名取第一支。
`SELECT 2 AS n UNION ALL SELECT 2` 得两行 2，改用 UNION 得一行。对整套结果排序、分页时，把 ORDER BY 和 LIMIT 写在最外层。

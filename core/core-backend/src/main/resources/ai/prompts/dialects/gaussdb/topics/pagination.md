# GaussDB 稳定排序、OFFSET 分页与 ROWNUM

> 取第二页、保留前几条的边界并列行或按排序后的记录编号时读。

{{shared:pg/pagination}}

支持 OFFSET 与 FETCH FIRST/NEXT 的 SELECT 也可写 `ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY`。集中式 V2.0-8.x 的 FETCH 语法列出 ONLY。

{{shared:pg/rank-ties}}

{{shared:pg/rownum}}

直接用 `WHERE ROWNUM > 2` 得不到第二页，取第二页使用上面的 OFFSET。

# 稳定分页与每组前 N 行

> 按日期翻页、TOP、OFFSET FETCH、同分并列或分组内取前几条时读。

单次取前 N 行用 `TOP (n)` 配合 ORDER BY。SQL Server 2012 起支持 `ORDER BY ... OFFSET skip ROWS FETCH NEXT take ROWS ONLY`。OFFSET 可以单用。TOP 与 OFFSET/FETCH 分属不同查询块。分数相同也要稳定翻页时在排序尾端添加唯一键。

    SELECT id, SUM(amount) OVER (ORDER BY id ROWS UNBOUNDED PRECEDING) AS total
    FROM (VALUES (1,10), (2,5), (3,20), (4,7)) AS s(id,amount)
    ORDER BY id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY

预期结果为 (3,35)、(4,42)。窗口累计先于分页。按业务分组限制行数时，内层用 ROW_NUMBER() OVER (PARTITION BY ... ORDER BY ...)，外层 WHERE rn <= n。使用 `TOP (2) WITH TIES` 时，所有与第 2 行排序值并列的行都入选。

TOP (n) PERCENT 按比例取行，分数行向上取整。需要固定可重复的次序时给出 ORDER BY。

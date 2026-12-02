# SQL Server 分页与版本条件

> 按日期翻页、TOP、OFFSET FETCH、同分并列或分组内取前几条时读。

服务端版本未知、已知上一页最后一个唯一订单号时，可用键值接续翻页。例如上页结束于 2，以下查询从 3 开始取两行。

    SELECT TOP 2 order_id, amount FROM orders WHERE order_id > 2 ORDER BY order_id

SQL Server 2005 和 2008 支持 ROW_NUMBER() 编号后在外层过滤页码。SQL Server 2012 起支持 `ORDER BY ... OFFSET skip ROWS FETCH NEXT take ROWS ONLY`；此时还可以使用下列带窗口累计的示例。OFFSET 可以单用。TOP 与 OFFSET/FETCH 分属不同查询块。分数相同也要稳定翻页时在排序尾端添加唯一键。

    SELECT id, SUM(amount) OVER (ORDER BY id ROWS UNBOUNDED PRECEDING) AS total
    FROM (VALUES (1,10), (2,5), (3,20), (4,7)) AS s(id,amount)
    ORDER BY id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY

预期结果为 (3,35)、(4,42)。窗口累计先于分页。按业务分组限制行数时，内层用 ROW_NUMBER() OVER (PARTITION BY ... ORDER BY ...)，外层 WHERE rn <= n。使用 `TOP (2) WITH TIES` 时，所有与第 2 行排序值并列的行都入选。

TOP (n) PERCENT 按比例取行，分数行向上取整。需要固定可重复的次序时给出 ORDER BY。

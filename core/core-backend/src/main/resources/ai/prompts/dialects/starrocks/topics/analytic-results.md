# StarRocks 3.5 明细分析与去重结果

> 按组挑最后一单、并列排名、逐笔累计金额或区分排序键时读。

按日期找每组最后一单时，用 ROW_NUMBER 分区并在排序中增加唯一订单号。在外层筛选行号，避免把普通 WHERE 谓词与窗口结果混用；排名使用业务排序键，独立的逐笔累计窗口用唯一键打破并列。

按金额升序分析三笔订单：

```sql
SELECT id,
       RANK() OVER (ORDER BY amt) AS place,
       DENSE_RANK() OVER (ORDER BY amt) AS dense_place,
       SUM(amt) OVER (ORDER BY amt,id
                      ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
           AS running
FROM (SELECT 1 AS id,10 AS amt UNION ALL SELECT 2,10 UNION ALL SELECT 3,25) o
ORDER BY id
```

两笔 10 并列第一，25 的名次为 3、连续名次为 2。每笔的累计为 10、20、45；
只按金额排序且省略帧时，两笔 10 同时计入，结果为 20、20、45。按客户单独计算时，在各窗口中加 PARTITION BY customer_id。
原生窗口写在 SQL 编辑器，计算字段的行级公式不能包含 OVER。

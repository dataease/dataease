订单 1、2、3 的金额依次为 10、10、25。按金额升序排名时只用金额决定并列。逐笔累计另加唯一订单号，并显式指定 ROWS 帧。窗口内的排序决定计算顺序，最终显示顺序由最外层 ORDER BY 指定。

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

三笔的名次为 1、1、3，连续名次为 1、1、2，累计额为 10、20、45。
只按金额排序且省略帧时，默认 RANGE 将相同金额一并纳入，累计额为 20、20、45。
按客户单独计算时，在各窗口中加 PARTITION BY customer_id。要按名次筛选，可以在外层 SELECT 使用 WHERE。以上窗口表达式写在 SQL 编辑器。计算字段的行级公式不能包含 OVER。

按金额并列排名时，只按金额排序。金额 10、10、25 按升序的 RANK 并列后跳号，得到 1、1、3。DENSE_RANK 并列后连续编号，得到 1、1、2。加入唯一键会拆开并列。

ROW_NUMBER 为每行分配序号。每组只选最新一条可在子查询中用 `ROW_NUMBER() OVER (PARTITION BY shop_id ORDER BY sold DESC, order_id DESC)`，用唯一订单号确定同一时间的先后。筛选窗口结果时再套一层 SELECT。例如把序号命名为 rn，在外层用 `WHERE rn=1` 取首行。若时间允许为空且空值应排在最后，给 sold 的排序加 NULLS LAST。

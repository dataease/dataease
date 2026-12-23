# 窗口函数、并列名次与累计额

> 需要每组前几名、并列名次、与上一笔相比、分摊占比、滚动平均或累计额时读。

OVER (PARTITION BY region ORDER BY amount) 对每个区域独立计算。相同排序值在 RANGE 帧中一起纳入。逐行累计用 SUM(amount) OVER (ORDER BY order_date, order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)。窗口结果要在外层查询筛选。

### ROW_NUMBER / ROWNUMBER

`ROW_NUMBER() OVER (...)`。每行唯一序号，从 1 开始；用唯一键打破并列。例如 `ROW_NUMBER() OVER (ORDER BY order_id)`。

### RANK

`RANK() OVER (...)`。并列同名次，下一名跳号，10、10、25 的名次为 1、1、3。例如 `RANK() OVER (ORDER BY amount)`。

### DENSE_RANK / DENSERANK

`DENSE_RANK() OVER (...)`。并列后连续，得到 1、1、2。例如 `DENSE_RANK() OVER (ORDER BY amount)`。

### PERCENT_RANK

`PERCENT_RANK() OVER (...)`。分区中的相对名次；单行分区返回 0。例如 `PERCENT_RANK() OVER (ORDER BY amount)`。

### CUME_DIST

`CUME_DIST() OVER (...)`。当前值及其前序行在分区中的比例。例如 `CUME_DIST() OVER (ORDER BY amount)`。

### NTILE

`NTILE(k) OVER (...)`。分成 k 组，返回从 1 开始的桶号。例如 `NTILE(4) OVER (ORDER BY amount, order_id)`。

### LAG

`LAG(x [, offset [, default_value [, null_treatment]]]) OVER (...)`。取得前一行或向前 offset 行的 x；缺行时返回默认值，缺省 NULL。例如 `LAG(amount,1,0) OVER (ORDER BY order_id)`。

### LEAD

`LEAD(x [, offset [, default_value [, null_treatment]]]) OVER (...)`。取后续行的 x，相邻方向与 LAG 相反。例如 `LEAD(amount) OVER (ORDER BY order_id)`。

### FIRST_VALUE

`FIRST_VALUE(x [, null_treatment]) OVER (...)`。帧首的 x；null_treatment 可为字符串 'IGNORE NULLS'。例如 `FIRST_VALUE(amount) OVER (ORDER BY order_id)`。

### LAST_VALUE

`LAST_VALUE(x [, null_treatment]) OVER (...)`。帧末的 x。取整个分区的末值时显式包含后续行。例如 `LAST_VALUE(amount) OVER (ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING)`。

### NTH_VALUE

`NTH_VALUE(x, n) OVER (...)`。窗口帧中第 n 个值，越界返回 NULL；可选 FROM FIRST/LAST、RESPECT/IGNORE NULLS。例如 `NTH_VALUE(amount,2) OVER (ORDER BY order_id)`。

### RATIO_TO_REPORT

`RATIO_TO_REPORT(x) OVER (...)`。返回 x 除以分区 SUM(x) 的 DECFLOAT(34) 比例。例如 `RATIO_TO_REPORT(amount) OVER (PARTITION BY region)`。

# GaussDB 窗口分析

> 组内排名、累计分布、取上期值、分组占比时读。

### CUME_DIST

- `CUME_DIST()` → DOUBLE PRECISION。计算相对排名或累计分布，按分区分别计算。示例 `CUME_DIST() OVER (PARTITION BY shop_id ORDER BY amount DESC)`。

### DELTA

- `DELTA(numeric)` → numeric。

### DENSE_RANK

- `DENSE_RANK()` → BIGINT。同值并列后紧接下一名。金额为 15、15、9，降序名次为 1、1、2。示例 `DENSE_RANK() OVER (PARTITION BY shop_id ORDER BY amount DESC)`。

### FIRST_VALUE

- `FIRST_VALUE(value any) / FIRST_VALUE(value any IGNORE|RESPECT NULLS) / FIRST_VALUE(value any) IGNORE|RESPECT NULLS` → 同输入类型。按窗口帧内顺序取指定位置的值；顺序相同时需要稳定的次排序键。

### KEEP

- `KEEP( DENSE_RANK { FIRST | LAST } ORDER BY expr)`

### LAG

- `LAG(value any [, offset integer [, default any ]]) / LAG(value any ignore|respect nulls [, offset integer [, default any ]]) / LAG(value any [, offset integer [, default any ]]) ignore|respect nulls` → 同输入类型。向前偏移，越过分区边界取缺省值。 例如 `LAG(amount, 1, 0) OVER (ORDER BY order_id)`。

### LAST_VALUE

- `LAST_VALUE(value any) / LAST_VALUE(value any IGNORE|RESPECT NULLS) / LAST_VALUE(value any) IGNORE|RESPECT NULLS` → 同输入类型。取当前窗口帧的最后一个值。要取整组末值，显式使用 ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING。

### LEAD

- `LEAD(value any [, offset integer [, default any ]]) / LEAD(value any ignore|respect nulls [, offset integer [, default any ]]) / LEAD(value any [, offset integer [, default any ]]) ignore|respect nulls` → 同输入类型。向后偏移，越过分区边界取缺省值。 例如 `LEAD(amount) OVER (ORDER BY order_id)`。

### NTH_VALUE

- `NTH_VALUE(value any, nth integer) / NTH_VALUE(value any, nth integer) IGNORE|RESPECT NULLS` → 同输入类型。按窗口帧内顺序取指定位置的值；顺序相同时需要稳定的次排序键。

### NTILE

- `NTILE(num_buckets integer)` → INTEGER。按窗口顺序将分区内的行分到指定数量的桶中。

### PERCENT_RANK

- `PERCENT_RANK()` → DOUBLE PRECISION。计算相对排名或累计分布，按分区分别计算。示例 `PERCENT_RANK() OVER (PARTITION BY shop_id ORDER BY amount DESC)`。

### RANK

- `RANK()` → BIGINT。同值并列后跳号。金额为 15、15、9，降序名次为 1、1、3。示例 `RANK() OVER (PARTITION BY shop_id ORDER BY amount DESC)`。

### RATIO_TO_REPORT

- `RATIO_TO_REPORT(column_name)` 按行返回占分区总量的比率。 例如 `RATIO_TO_REPORT(amount) OVER (PARTITION BY shop_id)`。

### ROW_NUMBER

- `ROW_NUMBER()` → BIGINT。为每个分区逐行编号。若只留最新一笔，在日期之后再用唯一订单号打破平局。示例 `ROW_NUMBER() OVER (PARTITION BY shop_id ORDER BY amount DESC)`。

[华为云 GaussDB 集中式 V2.0-8.x · 窗口函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2046.html)

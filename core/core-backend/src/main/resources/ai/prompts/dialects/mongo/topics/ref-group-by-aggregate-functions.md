# GROUP BY (Aggregate) Functions · AVG() 至 SUM()

> 在 MongoDB Connector for BI 中计算每组一行的汇总、去重人数、计数、总和或标准差时读。

使用连接器 SQL 的 GROUP BY 处理映射后的行。以下签名用于分组聚合；逐行排名与累计的适用边界见本库的明细排序专题。

### AVG()

`AVG([DISTINCT] amount)` 按组求非空数值的平均值。DISTINCT 使每个不同值只参与一次。

### COUNT()

`COUNT(*)` 计算行数，`COUNT(amount)` 计算有金额的行数。

### COUNT(DISTINCT)

`COUNT(DISTINCT customer_id)` 计算组内不同的非空客户 ID。
合成样例用 UNION ALL 构造金额 10、10、25 和 CAST(NULL AS SIGNED) 四行，
COUNT(*)、COUNT(amount)、COUNT(DISTINCT amount) 分别为 4、3、2。
mongosqld 2.14.28 只接受一个 COUNT(DISTINCT ...) 表达式，多列写法会报参数错误。
需要计数不同组合时，可以先筛除含 NULL 的组合，再分组计数。

```sql
SELECT COUNT(*) AS pair_count
FROM (SELECT a, b FROM orders
      WHERE a IS NOT NULL AND b IS NOT NULL GROUP BY a, b) pairs
```

### GROUP_CONCAT()

`GROUP_CONCAT(amount)` 拼接组内非空值，返回字符串。

### MAX()

`MAX([DISTINCT] amount)` 返回组内最大非空金额。

### MIN()

`MIN([DISTINCT] amount)` 返回组内最小非空金额。

### STD()

`STD(amount)` 返回总体标准差。

### STDDEV()

`STDDEV(amount)` 返回总体标准差。

### STDDEV_POP()

`STDDEV_POP(amount)` 返回总体标准差。

### STDDEV_SAMP()

`STDDEV_SAMP(amount)` 返回样本标准差。

### SUM()

`SUM([DISTINCT] amount)` 按组对非空数值求和。计算字段的聚合公式须经过编辑器校验，数据集的聚合预览占位不能作为逐笔金额。

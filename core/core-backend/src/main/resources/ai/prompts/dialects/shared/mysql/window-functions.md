`function(...) OVER ([PARTITION BY ...] [ORDER BY ...] [ROWS|RANGE ...])` 在 WHERE、GROUP BY、HAVING 之后计算，保留每行。
可用 `WINDOW w AS (...)` 定义命名窗口，再用 `OVER w` 引用。

以下函数都要带 OVER。金额排序示例可替换前例的投影。使用 `OVER w` 时，在最终 ORDER BY 前加 `WINDOW w AS (ORDER BY amt,id)`。

- `ROW_NUMBER() OVER w` 从 1 起逐行编号，给并列值补唯一键才能稳定排序。上例得到 1、2、3。
  `RANK()` 并列后跳号，`DENSE_RANK()` 连续编号。保留并列名次时只用业务值排名。
  `PERCENT_RANK()` 返回 (rank−1)/(行数−1)，单行返回 0。`CUME_DIST()` 返回排在当前行之前或与其并列的行数占分区总行数的比例。
  金额 25、10、10 降序排列，三行的比例依次为 1/3、1、1。
- `NTILE(n) OVER w` 尽量等分为最多 n 桶，返回 1 起的桶号，较大的桶在前。
  `LAG(amt[,n[,fallback]]) OVER w`、`LEAD(amt[,n[,fallback]]) OVER w` 分别返回向前、向后相隔 n 行的值，默认偏移 1。
  越界时使用 fallback，省略则为 NULL。命中的值本身为 NULL 时仍返回 NULL。
  `LAG(amt) OVER w AS previous_amount` 取前一笔金额，依次为 NULL、10、10。指定默认值的 `LAG(amt,1,0) OVER w` 得 0、10、10。
- `FIRST_VALUE(amt)`、`LAST_VALUE(amt)`、`NTH_VALUE(amt,n) OVER w` 返回当前帧内首、末或第 n 项（从 1 起），越界为 NULL。
  只支持 FROM FIRST、RESPECT NULLS。要从末端取值可翻转排序方向。
- ROWS 按物理行定边，RANGE 按排序键的值及并列组定边。`ROWS BETWEEN 2 PRECEDING AND CURRENT ROW` 按行界定近三行。
  `RANGE BETWEEN INTERVAL 7 DAY PRECEDING AND CURRENT ROW` 按单个时间排序键的值界定，
  数字键也可用整数边界。还支持 UNBOUNDED PRECEDING/FOLLOWING、n FOLLOWING 与简写单边界（到 CURRENT ROW）。
  只在合法起止顺序使用。指定 ORDER BY 而省略帧时默认 RANGE 从起点到当前并列组。省略 ORDER BY 默认包含全分区。整组末值需显式
  `ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING`。
- COUNT、SUM、AVG、MIN、MAX 等可作窗口，窗口不支持 DISTINCT 和 GROUPS 帧。按分区去重计数可单独分组。

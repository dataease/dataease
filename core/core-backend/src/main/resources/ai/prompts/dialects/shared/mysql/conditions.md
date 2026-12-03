- 简单 CASE 写作 `CASE value WHEN compare_value THEN result ... [ELSE fallback] END`，按相等匹配。
  例如 `SELECT CASE 1 WHEN 1 THEN 'one' WHEN 2 THEN 'two' ELSE 'more' END` 返回 `one`。
  搜索 CASE 写作 `CASE WHEN condition THEN result ... [ELSE fallback] END`，取首个为真的分支，例如 `CASE WHEN score>=60 THEN 'pass' ELSE 'retry' END`。
  没有匹配时返回 ELSE，省略 ELSE 则返回 NULL。结果类型由候选值共同决定。
- `IF(condition,yes,no)` 在条件为真时返回 yes，为假或 NULL 时返回 no。`IF(1>2,2,3)` 得 3。
- `IFNULL(expr,fallback)` 用默认值替换 SQL NULL。`IFNULL(amount,0)` 将缺失金额补零，原来的 0 和负数保持原值。如 `IFNULL(NULL,7)` 得 7，`IFNULL(1,0)` 得 1。
  先确认业务上是否把“无数据”当作零。
- `NULLIF(x,y)` 在 x 与 y 相等时返回 NULL，否则返回 x。例如 `NULLIF(1,1)` 得 NULL，`NULLIF(1,2)` 得 1。`amount / NULLIF(quantity,0)` 在分母为零时得到 NULL。

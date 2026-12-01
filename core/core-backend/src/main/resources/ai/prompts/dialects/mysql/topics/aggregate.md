# 分组聚合、统计、连接文本与 JSON 汇总

> 统计笔数、去重计数、方差、按序拼接或聚合为 JSON 时读。

聚合返回每组一行，无 GROUP BY 时整体为一组。以下 `x` 可用
`WITH t AS (SELECT 2 x UNION ALL SELECT 4 UNION ALL SELECT NULL)
SELECT ... FROM t`
实验。除注明者外忽略 SQL NULL，多数聚合对空集返回 NULL。

- `COUNT(*)` 计所有行得 3。`COUNT(x)` 计非空得 2。`COUNT(DISTINCT x[,y,...])` 计不含 NULL 的不同元组。
  COUNT(DISTINCT) 形式至少需要一个表达式，如 COUNT(DISTINCT x) 得 2。`SUM([DISTINCT] x)`、
  `AVG([DISTINCT] x)` 得 6 与 3，精确数输入返回 DECIMAL，近似数返回 DOUBLE。按条件计数可用
  `COUNT(CASE WHEN x>2 THEN 1 END)` 得 1。
- `MIN([DISTINCT] x)`、`MAX([DISTINCT] x)` 返回同输入类型的最小、最大非空值，本例为 2、4。文本按比较规则排序。
  `ANY_VALUE(x)` 可在不要求代表行确定时抑制 ONLY_FULL_GROUP_BY 检查，返回任一候选值。它不实现“最大值所在行”。
  `GROUPING(k[,k2,...])` 标记 WITH ROLLUP 生成的小计，多个参数组装整数位掩码。
- `VAR_POP(x)` 或 `VARIANCE(x)` 为总体方差，结果 1。`VAR_SAMP(x)` 为样本方差，结果 2。`STD(x)`、
  `STDDEV(x)`、`STDDEV_POP(x)` 为总体标准差 1，`STDDEV_SAMP(x)` 为样本标准差约 1.414。均返回 DOUBLE，
  样本形式至少两份非空观测才有值。
- `BIT_AND(x)`、`BIT_OR(x)`、`BIT_XOR(x)` 逐位聚合，本例整数结果 0、6、6。空组 AND 返回全 1 的中性值，
  OR/XOR 全 0。二进制串输入有类型、等长且不超过 511 字节的限制。
- `GROUP_CONCAT([DISTINCT] x[,y,...] [ORDER BY expr [ASC|DESC],...] [SEPARATOR 'sep'])`
  拼接非空行，默认逗号。`GROUP_CONCAT(x ORDER BY x DESC SEPARATOR '/')` 得 '4/2'。长度受
  group_concat_max_len 等限制，可被截断。
- `JSON_ARRAYAGG(x)` 产生 JSON 数组（SQL NULL 成为 JSON null）。普通分组的元素顺序未指定。
  `JSON_OBJECTAGG(key,value)` 返回 JSON 对象，键不可为 SQL NULL，重复键最后一个值生效，需控制输入确定性。
  `SELECT JSON_OBJECTAGG(k,v) FROM (SELECT 'qty' k,2 v) d` 得 {"qty":2}。JSON 聚合可自
  8.0.14 作为窗口使用。`ST_Collect([DISTINCT] geom)` 为 8.0.24+ 的空间聚合，返回点/线/面多对象或集合。
- 除GROUP_CONCAT 和 COUNT(DISTINCT ...) 等不适用形式，以上常用数值/位/JSON 聚合可加 `OVER (...)`，
  在窗口模式省略 DISTINCT。`SUM(x) OVER (ORDER BY id ROWS UNBOUNDED PRECEDING)`
  保留明细并给出累计额。聚合函数遇空集与用户画布的聚合预览占位应分别理解。

MySQL 8.0.46 · 2026-12-01。
[aggregate-functions](https://dev.mysql.com/doc/refman/8.0/en/aggregate-functions.html)
[group-by-modifiers](https://dev.mysql.com/doc/refman/8.0/en/group-by-modifiers.html)
[miscellaneous-functions](https://dev.mysql.com/doc/refman/8.0/en/miscellaneous-functions.html)
[spatial-aggregate-functions](https://dev.mysql.com/doc/refman/8.0/en/spatial-aggregate-functions.html)

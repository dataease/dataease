无 GROUP BY 时整体为一组。常用数值聚合忽略 SQL NULL。空集的 COUNT 为 0，SUM、AVG、MIN、MAX 在没有非空值时返回 NULL。
下例用 `WITH t AS (SELECT 2 x UNION ALL SELECT 4 UNION ALL SELECT NULL) SELECT ... FROM t`。

- `COUNT(DISTINCT x[,y,...])` 至少需要一个表达式，本例 `COUNT(*)` 为 3，`COUNT(x)` 和 `COUNT(DISTINCT x)` 都为 2。多列时计不含 NULL 的不同元组。按条件计数用 `COUNT(CASE WHEN x>2 THEN 1 END)` 得 1。
- `SUM([DISTINCT] x)`、`AVG([DISTINCT] x)` 得 6 与 3，精确数输入通常返回 DECIMAL，近似数通常返回 DOUBLE。
  `MIN(x)`、`MAX(x)` 返回最小、最大非空值，本例为 2、4。文本按比较规则排序。
  `ANY_VALUE(x)` 适用于允许任一候选值的场景。需要最大值所在行时用明确排序和排名选行。
- `VAR_POP(x)` 或 `VARIANCE(x)` 为总体方差，结果 1。`VAR_SAMP(x)` 为样本方差，结果 2。`STD(x)`、
  `STDDEV(x)`、`STDDEV_POP(x)` 为总体标准差 1，`STDDEV_SAMP(x)` 为样本标准差约 1.414。均返回近似数，
  样本方差的分母为非空观测数减一，样本形式至少两份非空观测才有值。
- `BIT_AND(x)`、`BIT_OR(x)`、`BIT_XOR(x)` 逐位聚合，本例整数结果 0、6、6。
- `GROUP_CONCAT([DISTINCT] x[,y,...] [ORDER BY expr [ASC|DESC],...] [SEPARATOR 'sep'])`
  拼接非空行，默认逗号。需要固定次序时在函数内显式排序。`GROUP_CONCAT(x ORDER BY x DESC SEPARATOR '/')` 得 '4/2'。长度受
  group_concat_max_len 等限制，可被截断。
- `JSON_ARRAYAGG(x)` 产生 JSON 数组，普通分组的元素顺序未指定。
  `JSON_OBJECTAGG(key,value)` 产生 JSON 对象，键应非空且唯一。`SELECT JSON_OBJECTAGG(k,v) FROM (SELECT 'qty' k,2 v) d` 得 {"qty":2}。
- 若明细表还有唯一键 id，窗口聚合可保留明细行，如 `SUM(x) OVER (ORDER BY id ROWS UNBOUNDED PRECEDING)` 给出按唯一 id 排序的累计值。
  GROUP_CONCAT 和 COUNT(DISTINCT ...) 不能直接加 OVER。数据集明细中的聚合预览占位表示需按图表粒度核对。

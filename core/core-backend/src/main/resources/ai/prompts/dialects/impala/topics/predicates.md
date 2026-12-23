# Impala 运算符、条件表达式与三值逻辑

> 比较空值、计算整除与余数、写 CASE、区间、集合或通配符与正则条件时读。

`+ - * / %` 支持数值四则及余数，`DIV` 取整数商。`& | ^ ~` 对整数按位与、或、异或、取反。`!` 在数字后是阶乘。`INTERVAL 1 MONTH` 可加到日期，或从时间戳中减去 `INTERVAL 2 HOURS`。括号明确运算顺序。

`= != <> < <= > >=` 比较兼容类型。任一方为 NULL 会得到未知。`IS [NOT] NULL` 和 `IS [NOT] TRUE / FALSE / UNKNOWN` 明确测试。`a IS NOT DISTINCT FROM b` 或 `a <=> b` 对两个 NULL 判等，`IS DISTINCT FROM` 判断不相同。`AND / OR / NOT` 组合谓词，WHERE 只保留 TRUE。

`[NOT] BETWEEN lo AND hi` 包含两个端点。`[NOT] IN (v1,v2,...)` 和 `[NOT] EXISTS (query)` 检查候选值或行。`LIKE / ILIKE` 分别区分或忽略大小写，% 匹配任意长度，_ 匹配单个字符。`RLIKE / REGEXP` 使用正则，`IREGEXP` 忽略大小写，均可在前面加 NOT。`CASE code WHEN 1 THEN 'yes' ELSE 'other' END` 测试相等。`CASE WHEN amount IS NULL THEN 'missing' WHEN amount < 0 THEN 'refund' ELSE 'sale' END` 按条件依次选择第一个真分支。省略 ELSE 且无匹配返回 NULL。

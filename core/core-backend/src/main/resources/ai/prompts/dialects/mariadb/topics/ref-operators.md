# Operators · Operator Precedence

> 判断 AND、OR 混用时的运算优先级，或用括号明确过滤次序时读。

### Operator Precedence

AND 比 OR 先计算。用括号明确分组，特别是同时按业务范围和多个条件过滤时。

示例 `SELECT 1 OR 0 AND 0, (1 OR 0) AND 0`，依次返回 1 和 0。

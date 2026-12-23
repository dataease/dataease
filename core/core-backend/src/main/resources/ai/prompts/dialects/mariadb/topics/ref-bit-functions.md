# Bit Functions · & 至 ~

> 用位运算检查标志位、移位或统计二进制中置位数时读。

### &

`&`

该示例返回 `0`。

示例 `SELECT 2&1`

### <<

`value1 << value2`

该示例返回 `4`。

示例 `SELECT 1 << 2`

### >>

`value1 >> value2`

该示例返回 `1`。

示例 `SELECT 4 >> 2`

### BIT_COUNT

`BIT_COUNT(N)`

示例 `SELECT BIT_COUNT(29), BIT_COUNT(b'101010')`

### Parentheses

括号改变表达式计算顺序，例如 (a+b)*c；过滤组合同时含 AND 和 OR 时应显式分组。

### TRUE FALSE

`TRUE FALSE`

示例 `SELECT TRUE, true, FALSE, false`

### ^

`^`

该示例返回 `0`。

示例 `SELECT 1 ^ 1`

### |

`|`

该示例返回 `3`。

示例 `SELECT 2|1`

### ~

`~`

该示例返回 `2`。

示例 `SELECT 3 & ~1`

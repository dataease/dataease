# Bit Functions · & 至 ~

> 在 MariaDB 13.0.2 查 Bit Functions 的参数、写法或返回结果时读。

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

`Parentheses`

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

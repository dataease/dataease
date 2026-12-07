# Logical Operators · ! 至 ||

> 用与、或、非组合过滤条件，判断 NULL 如何参与三值逻辑时读。

### !

`NOT, !`

该示例返回 `0`。

示例 `SELECT NOT 10`

### &&

`AND, &&`

该示例返回 `1`。

示例 `SELECT 1 && 1`

### XOR

`XOR`

该示例返回 `0`。

示例 `SELECT 1 XOR 1`

### ||

`OR` 做逻辑或。默认模式下 `1 || 1` 得 1；启用 PIPES_AS_CONCAT 后 `||` 连接文本。
有未知值时，`NULL OR TRUE` 仍为真，`NULL OR FALSE` 为 NULL。

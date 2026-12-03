# Control Flow Functions · CASE OPERATOR 至 NVL2

> 按条件分档、空值补零、将指定值变成 NULL，或核对 IFNULL 和 NVL 别名时读。

### CASE OPERATOR、IF Function、IFNULL 与 NULLIF

{{shared:mysql/conditions}}

### NVL

NVL(expr, fallback) 是 IFNULL 的别名，原值非空时保留，例如 NVL(NULL, 7) 返回 7。

### NVL2

`NVL2(expr1,expr2,expr3)`

该示例返回 `2`。

示例 `SELECT NVL2(NULL,1,2)`

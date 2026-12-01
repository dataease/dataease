# GaussDB 条件表达式函数

> 空值替代、条件分支、取首个非空值时读。

### coalesce

- `coalesce(expr1, expr2, ..., exprn)` 从左到右取第一个非 NULL 值。 例如 `COALESCE(discount, 0)`。

### decode

- `decode(base_expr, compare1, value1, Compare2,value2, ... default)` 按给定候选值逐项匹配，命中后输出对应值。

### EMPTY_BLOB

- `EMPTY_BLOB()` → BLOB。

### EMPTY_CLOB

- `EMPTY_CLOB()` → CLOB。关联设置 a_format_dev_version, a_format_version。

### greatest

- `greatest(expr1 [, ...])` 关联设置 a_format_dev_version, a_format_version。比较参数取得最大或最小值，入参先解析到兼容类型。

### if

- `if(expr1, expr2, expr3)` 含 B 兼容限定条件。按条件选择两个分支之一。

### ifnull

- `ifnull(expr1, expr2)` 含 B 兼容限定条件。第一项为空时取替代值，核对兼容模式和两项的公共类型。

### isnull

- `isnull(expr)` → Boolean。

### least

- `least(expr1 [, ...])` 关联设置 a_format_dev_version, a_format_version。比较参数取得最大或最小值，入参先解析到兼容类型。

### lnnvl

- `lnnvl(condition)` → Boolean。关联设置 a_format_dev_version, a_format_version。判断给定条件是否为假或未知。

### nullif

- `nullif(expr1, expr2)` 相等时返回 NULL。 例如 `sales / NULLIF(units, 0)` 处理零分母。

### nvl

- `nvl( expr1, expr2 )` 第一项为空时取替代值，核对兼容模式和两项的公共类型。

### nvl2

- `nvl2( expr1, expr2，expr3 )` 关联设置 a_format_dev_version, a_format_version。第一项非空取第二项，否则取第三项。 例如 `NVL2(paid_at, '已付', '待付')`。

[华为云 GaussDB 集中式 V2.0-8.x · 条件表达式函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2050.html)

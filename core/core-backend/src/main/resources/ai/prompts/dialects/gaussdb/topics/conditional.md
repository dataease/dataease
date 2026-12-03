# GaussDB 条件表达式函数

> 空值补零、混合空值求最大最小值，或核对 COALESCE、NULLIF、NVL、IFNULL 的模式和结果类型时读。

DataEase 直连默认优先 PostgreSQL 写法，已知或未知实例模式均从 COALESCE、NULLIF、CASE 起草。
若 PostgreSQL 写法及其等价表达式都无法满足要求，再按已确认的实例模式尝试专用语法。
例如用 `CAST(sales AS numeric) / NULLIF(units, 0)` 计算比率，3 除以 2 得 1.5，零分母得 SQL NULL。
处理空字符串还要核对当前实例如何解释空串。计算字段只使用编辑器列出的函数并绑定数据集字段。

### coalesce

- `coalesce(expr1, expr2, ..., exprn)` 从左到右取第一个非 NULL 值。 例如 `COALESCE(discount, 0)`。

### decode

- `decode(base_expr, compare1, value1, Compare2,value2, ... default)` 按给定候选值逐项匹配，命中后输出对应值。

### EMPTY_BLOB

- `EMPTY_BLOB()` → BLOB。

### EMPTY_CLOB

- `EMPTY_CLOB()` → CLOB。要求 a_format_version=10c 且 a_format_dev_version=s1。

### greatest

- `greatest(expr1 [, ...])` 取最大值。
  a_format_version=10c 且 a_format_dev_version=s1 时，任一参数为 NULL 就返回 NULL。
  该组合下首参为数值时其余参数转 numeric，否则按首参类型比较。其他设置需核对实例，再选择混合空值的处理方式。

### if

- `if(expr1, expr2, expr3)` 仅 B 兼容模式可用。按条件选分支，B 5.7/s1 的结果类型推导与默认设置可能不同。

### ifnull

- `ifnull(expr1, expr2)` 仅 B 兼容模式可用。第一项为空时取第二项；默认设置与 NVL 同型，B 5.7/s1 有独立的结果类型推导规则。

### isnull

- `isnull(expr)` → Boolean，判断单个表达式是否为 SQL NULL。通用查询优先写 expr IS NULL。

### least

- `least(expr1 [, ...])` 取最小值。
  a_format_version=10c 且 a_format_dev_version=s1 时，任一参数为 NULL 就返回 NULL。
  该组合下首参为数值时其余参数转 numeric，否则按首参类型比较。其他设置需核对实例，再选择混合空值的处理方式。

### lnnvl

- `lnnvl(condition)` → Boolean。
  要求 a_format_version=10c 且 a_format_dev_version=s2。
  简单条件为假或未知时返回真，不接受 AND、OR、BETWEEN 复合条件。

### nullif

- `nullif(expr1, expr2)` 相等时返回 NULL。 例如 `sales / NULLIF(units, 0)` 处理零分母。

### nvl

- `nvl( expr1, expr2 )` 第一项为空时取第二项。类型不同时，第二项须能隐式转为第一项的类型，否则报错。

### nvl2

- `nvl2( expr1, expr2，expr3 )` 要求 a_format_version=10c
  且 a_format_dev_version=s1。第一项非空取第二项，否则取第三项。 例如 `NVL2(paid_at, '已付', '待付')`。

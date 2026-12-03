# GaussDB 模式匹配

> 按前缀、字面下划线、通配符或正则筛选行时读。

DataEase 直连优先用 PostgreSQL 写法。LIKE 与 SIMILAR TO 匹配整个字符串；POSIX `~` 可匹配子串。
比如 `sku LIKE 'DE!_%' ESCAPE '!'` 匹配以 DE 加字面下划线开头的编码；
输入为 NULL 时，LIKE 返回未知，WHERE 会过滤该行。

- REGEXP、RLIKE 是有 B 兼容条件的模式专用写法。当前 PostgreSQL 写法失败时先尝试其他等价的 PostgreSQL 表达式，只有仍无法满足需求且已确认模式与版本支持时才选专用语法。

### LIKE

- `LIKE`

### POSIX正则表达式

- `POSIX正则表达式`

### SIMILAR

- `SIMILAR TO`

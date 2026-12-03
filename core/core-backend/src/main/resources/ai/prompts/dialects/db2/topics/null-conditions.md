# 空值、条件映射和多列极值

> 需要填充缺失值、避免除零、区分 NULL 与零、按条件选择值或比较同一行的多列时读。

### COALESCE / NVL / VALUE

`COALESCE(a, b [, ...])`。取最先出现的非 NULL 参数；全为空则为 NULL。结果类型由各参数共同决定。例如 `COALESCE(discount,0)`。

### IFNULL / ISNULL

`IFNULL(a, b)`。a 为 NULL 时返回 b，否则取 a；ISNULL 是双参数函数。例如 `IFNULL(discount,0)`。

### NULLIF

`NULLIF(a, b)`。两值相等时返回 NULL；常用于保护分母。例如 `revenue / NULLIF(quantity,0)`。

### NVL2

`NVL2(test, when_present, when_null)`。按 test 是否为 NULL 选择两个结果之一。例如 `NVL2(discount,1,0)`。

### DECODE

`DECODE(x, search, result [, search, result ...] [, default])`。按依次匹配的值映射结果，比较时两个 NULL 视为相等。例如 `DECODE(status,'A',1,0)`。

### GREATEST / MAX

`GREATEST(x, y [, ...])`。取同一行多个表达式的最大值。任一参数为 NULL 时结果为 NULL；单参数 MAX 是跨行聚合。例如 `GREATEST(a,b)`。

### LEAST / MIN

`LEAST(x, y [, ...])`。取同一行多个表达式的最小值；含 NULL 的比较返回 NULL。例如 `LEAST(a,b)`。

例如在样本 `VALUES (CAST(NULL AS INTEGER),5)` 的 a、b 上，COALESCE(a,b) 为 5，GREATEST(a,b) 为 NULL。按业务口径将缺失金额计为零时，先把具体参数写成 COALESCE(a,0)。

# conditional · CASE 至 NVL

> 在 Elasticsearch SQL 8.17 查 conditional 的参数、写法或返回结果时读。

### CASE

`CASE WHEN condition THEN result [WHEN ...] [ELSE default_result] END`

返回 one of the *result* expressions if the corresponding _WHEN *condition_* evaluates to true or。

示例 `SELECT CASE WHEN 1 > 2 THEN 'elastic'`

### COALESCE

`COALESCE( expression, expression, ...)`

返回 one of the expressions or null。

示例 `SELECT COALESCE(null, 'elastic', 'search') AS "coalesce"`

### GREATEST

`GREATEST( expression, expression, ...)`

返回 one of the expressions or null。

示例 `SELECT GREATEST(null, 1, 2) AS "greatest"`

### IFNULL

`IFNULL( expression, expression)`

返回 2nd expression if 1st expression is null, otherwise 1st expression.。

示例 `SELECT IFNULL('elastic', null) AS "ifnull"`

### IIF

`IIF( expression, expression, [expression])`

返回 2nd expression if 1st expression (condition) evaluates to true. If it evaluates to false。

示例 `SELECT IIF(1 < 2, 'TRUE', 'FALSE') AS result1, IIF(1 > 2, 'TRUE', 'FALSE') AS result2`

### ISNULL

`ISNULL( expression, expression)`

返回 2nd expression if 1st expression is null, otherwise 1st expression.。

示例 `SELECT ISNULL('elastic', null) AS "isnull"`

### LEAST

`LEAST( expression, expression, ...)`

返回 one of the expressions or null。

示例 `SELECT LEAST(null, 2, 1) AS "least"`

### NULLIF

`NULLIF( expression, expression)`

返回 null if the 2 expressions are equal, otherwise the 1st expression.。

示例 `SELECT NULLIF('elastic', 'search') AS "nullif"`

### NVL

`NVL( expression, expression)`

返回 2nd expression if 1st expression is null, otherwise 1st expression.。

示例 `SELECT NVL('elastic', null) AS "nvl"`

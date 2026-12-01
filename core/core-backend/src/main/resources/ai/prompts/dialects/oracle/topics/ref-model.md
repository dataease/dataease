# MODEL · CV 至 PREVIOUS

> 在 Oracle Database 19c 查 MODEL 的参数、写法或返回结果时读。

### CV

`CV([ dimension_column ])`

### ITERATION_NUMBER

`ITERATION_NUMBER`

返回 INTEGER。

### PRESENTNNV

`PRESENTNNV(cell_reference, expr1, expr2)`

示例 `SELECT country, prod, year, s FROM sales_view_ref MODEL PARTITION BY (country) DIMENSION BY (prod, year) MEASURES (sale s) IGNORE NAV UNIQUE DIMENSION RULES UPSERT SEQUENTIAL ORDER ( s['Mouse Pad', 2002] = PRESENTNNV(s['Mouse Pad', 2002], s['Mouse Pad', 2002], 10) ) ORDER BY country, prod, year`

### PRESENTV

`PRESENTV(cell_reference, expr1, expr2)`

示例 `SELECT country, prod, year, s FROM sales_view_ref MODEL PARTITION BY (country) DIMENSION BY (prod, year) MEASURES (sale s) IGNORE NAV UNIQUE DIMENSION RULES UPSERT SEQUENTIAL ORDER ( s['Mouse Pad', 2001] = PRESENTV(s['Mouse Pad', 2000], s['Mouse Pad', 2000], 0) ) ORDER BY country, prod, year`

### PREVIOUS

`PREVIOUS(cell_reference)`

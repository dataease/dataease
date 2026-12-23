# Window · SUM window 至 VAR_SAMP and VAR_POP

> 在 Amazon Redshift 查 Window 的参数、写法或返回结果时读。

### SUM window

`SUM ( [ ALL ] expression ) OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list frame_clause ] )`

示例 `SELECT salesid, dateid, sellerid, qty, sum(qty) over (order by dateid, salesid rows unbounded preceding) as sum from winsales order by 2,1`

### VAR_SAMP and VAR_POP

`VAR_SAMP | VARIANCE | VAR_POP ( [ ALL ] expression ) OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list frame_clause ] )`

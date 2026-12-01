# Window · AVG window 至 STDDEV_SAMP and STDDEV_POP

> 在 Amazon Redshift 查 Window 的参数、写法或返回结果时读。

### AVG window

`AVG ( [ALL ] expression ) OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list frame_clause ] )`

示例 `SELECT salesid, dateid, sellerid, qty, avg(qty) over (order by dateid, salesid rows unbounded preceding) as avg from winsales order by 2,1`

### COUNT window

`COUNT ( * | [ ALL ] expression ) OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list frame_clause ] )`

示例 `SELECT salesid, qty, count(*) over (order by salesid rows unbounded preceding) as count from winsales order by salesid`

### CUME_DIST window

`CUME_DIST () OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

示例 `SELECT sellerid, qty, cume_dist() over (partition by sellerid order by qty) from winsales`

### DENSE_RANK window

`DENSE_RANK() OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list ] )`

返回 BIGINT。

示例 `SELECT salesid, qty, DENSE_RANK() OVER(ORDER BY qty DESC) AS d_rnk, RANK() OVER(ORDER BY qty DESC) AS rnk FROM winsales ORDER BY 2,1`

### FIRST_VALUE window

`FIRST_VALUE( expression )[ IGNORE NULLS | RESPECT NULLS ] OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list frame_clause ] )`

示例 `SELECT venuestate, venueseats, venuename, first_value(venuename) over(partition by venuestate order by venueseats desc rows between unbounded preceding and unbounded following) from (select * from venue where venueseats >0) order by venuestate`

### LAG window

`LAG ( value_expr [, offset ]) [ IGNORE NULLS | RESPECT NULLS ] OVER ( [ PARTITION BY window_partition ] ORDER BY window_ordering )`

示例 `SELECT buyerid, saletime, qtysold, lag(qtysold,1) over (order by buyerid, saletime) as prev_qtysold from sales where buyerid = 3 order by buyerid, saletime`

### LAST_VALUE window

`LAST_VALUE( expression )[ IGNORE NULLS | RESPECT NULLS ] OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list frame_clause ] )`

示例 `SELECT venuestate, venueseats, venuename, last_value(venuename) over(partition by venuestate order by venueseats desc rows between unbounded preceding and unbounded following) from (select * from venue where venueseats >0) order by venuestate`

### LEAD window

`LEAD ( value_expr [, offset ]) [ IGNORE NULLS | RESPECT NULLS ] OVER ( [ PARTITION BY window_partition ] ORDER BY window_ordering )`

示例 `SELECT eventid, commission, saletime, LEAD(commission, 1) over ( ORDER BY saletime ) AS next_comm FROM sales WHERE saletime BETWEEN '2008-01-09 00:00:00' AND '2008-01-10 12:59:59' LIMIT 10`

### LISTAGG window

`LISTAGG( [DISTINCT] expression [, ' delimiter ' ] ) [ WITHIN GROUP (ORDER BY order_list ) ] OVER ( [PARTITION BY partition_expression] )`

示例 `SELECT listagg(sellerid) within group (order by sellerid) over() from winsales`

### MAX window

`MAX ( [ ALL ] expression ) OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list frame_clause ] )`

示例 `SELECT salesid, qty, max(qty) over (order by salesid rows unbounded preceding) as max from winsales order by salesid`

### MEDIAN window

`MEDIAN ( median_expression ) OVER ( [ PARTITION BY partition_expression ] )`

示例 `SELECT salesid, sum(pricepaid), median(sum(pricepaid)) over() from sales where salesid < 10 group by salesid`

### MIN window

`MIN ( [ ALL ] expression ) OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list frame_clause ] )`

示例 `SELECT salesid, qty, min(qty) over (order by salesid rows unbounded preceding) from winsales order by salesid`

### NTH_VALUE window

`NTH_VALUE ( expr , offset ) [ IGNORE NULLS | RESPECT NULLS ] OVER ( [ PARTITION BY window_partition ] [ ORDER BY window_ordering frame_clause ] )`

### NTILE window

`NTILE ( expr ) OVER ( [ PARTITION BY expression_list ] [ ORDER BY order_list ] )`

返回 BIGINT。

示例 `SELECT eventname, caldate, pricepaid, ntile(4) over(order by pricepaid desc) from sales, event, date where sales.eventid=event.eventid and event.dateid=date.dateid and eventname='Hamlet' and caldate='2008-08-26' order by 4`

### PERCENTILE_CONT window

`PERCENTILE_CONT ( percentile ) WITHIN GROUP (ORDER BY expr ) OVER ( [ PARTITION BY expr_list ] )`

示例 `SELECT salesid, sum(pricepaid), percentile_cont(0.6) within group (order by sum(pricepaid) desc) over() from sales where salesid < 10 group by salesid`

### PERCENTILE_DISC window

`PERCENTILE_DISC ( percentile ) WITHIN GROUP (ORDER BY expr ) OVER ( [ PARTITION BY expr_list ] )`

示例 `SELECT sellerid, qty, PERCENTILE_DISC(0.5) WITHIN GROUP (ORDER BY qty) OVER() AS MEDIAN FROM winsales`

### PERCENT_RANK window

`PERCENT_RANK () OVER ( [ PARTITION BY partition_expression ] [ ORDER BY order_list ] )`

示例 `SELECT sellerid, qty, percent_rank() over (partition by sellerid order by qty) from winsales`

### RANK window

`RANK () OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list ] )`

返回 INTEGER。

示例 `SELECT salesid, qty, rank() over (order by qty) as rnk from winsales order by 2,1`

### RATIO_TO_REPORT window

`RATIO_TO_REPORT ( ratio_expression ) OVER ( [ PARTITION BY partition_expression ] )`

示例 `SELECT sellerid, qty, ratio_to_report(qty) over() from winsales order by sellerid`

### ROW_NUMBER window

`ROW_NUMBER() OVER( [ PARTITION BY expr_list ] [ ORDER BY order_list ] )`

返回 BIGINT。

示例 `SELECT salesid, sellerid, qty, ROW_NUMBER() OVER( ORDER BY qty ASC) AS row FROM winsales ORDER BY 4,1`

### STDDEV_SAMP and STDDEV_POP

`STDDEV_SAMP | STDDEV | STDDEV_POP ( [ ALL ] expression ) OVER ( [ PARTITION BY expr_list ] [ ORDER BY order_list frame_clause ] )`

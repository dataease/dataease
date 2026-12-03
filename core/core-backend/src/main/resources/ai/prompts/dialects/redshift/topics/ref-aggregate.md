# Aggregate · ANY_VALUE 至 VAR_SAMP and VAR_POP functions

> 在 Amazon Redshift 查 Aggregate 的参数、写法或返回结果时读。

### ANY_VALUE

`ANY_VALUE( [ DISTINCT | ALL ] expression )`

示例 `SELECT any_value(dateid) as dateid, eventname from event where eventname ='Eagles' group by eventname`

### APPROXIMATE PERCENTILE_DISC

`APPROXIMATE PERCENTILE_DISC ( percentile ) WITHIN GROUP (ORDER BY expr )`

示例 `SELECT top 10 date.caldate, count(totalprice), sum(totalprice), approximate percentile_disc(0.5) within group (order by totalprice) from listing join date on listing.dateid = date.dateid group by date.caldate order by 3 desc`

### AVG

`AVG ( [ DISTINCT | ALL ] expression )`

示例 `SELECT avg(qtysold)from sales`

### COUNT

`COUNT(*) | COUNT([DISTINCT | ALL] expression) | APPROXIMATE COUNT(DISTINCT expression)`

返回 BIGINT。

COUNT(*) 计算行数，COUNT(expr) 跳过 NULL，APPROXIMATE COUNT(DISTINCT expr) 以估计换取较小的去重开销。

示例 `SELECT count(*) from users where state='FL'`

### LISTAGG

`LISTAGG( [DISTINCT] aggregate_expression [, ' delimiter ' ] ) [ WITHIN GROUP (ORDER BY order_list ) ]`

示例 `SELECT LISTAGG(sellerid, ',') WITHIN GROUP (ORDER BY dateid, sellerid) AS sellers FROM sales`

### MAX

`MAX ( [ DISTINCT | ALL ] expression )`

示例 `SELECT max(pricepaid) from sales`

### MEDIAN

`MEDIAN( median_expression )`

同一条查询中混用 MEDIAN、PERCENTILE_CONT、LISTAGG 等排序聚合时须满足一致的排序要求。MEDIAN(expr) 隐含按 expr 排序。

示例 `SELECT salesid, PERCENTILE_CONT(0.6) WITHIN GROUP (ORDER BY pricepaid), MEDIAN(pricepaid) FROM sales GROUP BY salesid`

### MIN

`MIN ( [ DISTINCT | ALL ] expression )`

示例 `SELECT min(pricepaid) from sales`

### PERCENTILE_CONT

`PERCENTILE_CONT( percentile ) WITHIN GROUP(ORDER BY expr )`

同一条查询中混用 MEDIAN、PERCENTILE_CONT、LISTAGG 等排序聚合时须满足一致的排序要求。MEDIAN(expr) 隐含按 expr 排序。

示例 `SELECT salesid, PERCENTILE_CONT(0.6) WITHIN GROUP (ORDER BY pricepaid), MEDIAN(pricepaid) FROM sales GROUP BY salesid`

### STDDEV_SAMP and STDDEV_POP functions

`STDDEV_SAMP | STDDEV ( [ DISTINCT | ALL ] expression ) STDDEV_POP ( [ DISTINCT | ALL ] expression )`

示例 `SELECT avg(venueseats), cast(stddev_samp(venueseats) as dec(14,2)) stddevsamp, cast(stddev_pop(venueseats) as dec(14,2)) stddevpop from venue`

### SUM

`SUM ( [ DISTINCT | ALL ] expression )`

示例 `SELECT sum(commission) from sales`

### VAR_SAMP and VAR_POP functions

`VAR_SAMP | VARIANCE ( [ DISTINCT | ALL ] expression ) VAR_POP ( [ DISTINCT | ALL ] expression )`

示例 `SELECT avg(numtickets), round(var_samp(numtickets)) varsamp, round(var_pop(numtickets)) varpop from listing`

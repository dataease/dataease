# Redshift 查询子句 · Aggregation extensions 至 WITH clause

> 在 Amazon Redshift 查 Redshift 查询子句 的参数、写法或返回结果时读。

### Aggregation extensions

`GROUP BY { ROLLUP|CUBE|GROUPING SETS}( expr1 [, ...]), { ROLLUP|CUBE|GROUPING SETS}( expr1 [, ...])[, ...]`

`GROUP BY GROUPING SETS( { ROLLUP|CUBE|GROUPING SETS}( expr [, ...])[, ...])`

示例 `SELECT ... [GROUPING( expr )...] ... GROUP BY ... { CUBE | ROLLUP| GROUPING SETS} ( expr ) ...`

### EXCLUDE column_list

`EXCLUDE column_list`

示例 `SELECT * EXCLUDE col1, col2 FROM tablea;`

### FROM clause

`FROM table_reference [, ...]`

`[ AS ] alias [ ( column_alias [, ...] ) ]`

`sales join listing on sales.listid=listing.listid and sales.eventid=listing.eventid`

示例 `select * from sales s, listing l where s.listid=l.listid`

### GROUP BY clause

示例 `SELECT col1, col2 sum(col3) FROM testtable GROUP BY ALL`

### HAVING clause

`[ HAVING condition ]`

`having sum(pricepaid) >10000`

### PIVOT and UNPIVOT examples

示例 `SELECT * FROM (SELECT partname, price FROM part) PIVOT ( AVG(price) FOR partname IN ('prop', 'rudder', 'wing') );`

### QUALIFY clause

`QUALIFY condition`

### SELECT list

`avg(datediff(day, listtime, saletime))`

`avg(datediff(day, listtime, saletime)) as avgwait`

示例 `SELECT [ TOP number ] [ ALL | DISTINCT ] * | expression [ AS column_alias ] [, ...]`

### UNION, INTERSECT, and EXCEPT

`(select * from t1 union select * from t2) intersect (select * from t3) order by c1;`

示例 `select * from t1 union select * from t2 except select * from t3 order by c1;`

### WHERE clause

`[ WHERE condition ]`

`sales.listid=listing.listid sales.listid<>listing.listid`

`catgroup like 'S%' venueseats between 20000 and 50000 eventname in('Jersey Boys','Spamalot') year=2008 length(catdesc)>25 date_part(month, caldate)=6`

### WITH clause

`[ WITH [RECURSIVE] common_table_expression [, common_table_expression , ...] ]`

`CTE_table_name [ ( column_name [, ...] ) ] AS ( query )`

`CTE_table_name ( column_name [, ...] ) AS ( recursive_query )`

示例 `with w1 as (select * from w2), w2 as (select * from w1) select * from sales; ERROR: relation "w2" does not exist`

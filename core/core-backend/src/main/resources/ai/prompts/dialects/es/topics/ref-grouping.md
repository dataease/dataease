# grouping · HISTOGRAM

> 在 Elasticsearch SQL 8.17 查 grouping 的参数、写法或返回结果时读。

### HISTOGRAM

`HISTOGRAM( numeric_exp, numeric_interval) HISTOGRAM( date_exp, date_time_interval)`

返回 non-empty buckets or groups of the given expression divided according to the given interval。

示例 `SELECT HISTOGRAM(salary, 5000) AS h FROM emp GROUP BY h`

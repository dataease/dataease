# 分析函数 · CLUSTER_DETAILS 至 FIRST_VALUE

> 在 Oracle Database 19c 查 分析函数 的参数、写法或返回结果时读。

### CLUSTER_DETAILS

`CLUSTER_DETAILS ( [ schema . ] model [ , cluster_id [ , topN ] ] [ DESC | ASC | ABS ] mining_attribute_clause )`

`CLUSTER_DETAILS ( INTO n [ , cluster_id [ , topN ] ] [ DESC | ASC | ABS ] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT S.cluster_id, probability prob, CLUSTER_DETAILS(em_sh_clus_sample, S.cluster_id, 5 USING T.*) det FROM (SELECT v.*, CLUSTER_SET(em_sh_clus_sample, NULL, 0.2 USING *) pset FROM mining_data_apply_v v WHERE cust_id = 100955) T, TABLE(T.pset) S ORDER BY 2 DESC`

### CLUSTER_DISTANCE

`CLUSTER_DISTANCE ( [ schema . ] model [ , cluster_id ] mining_attribute_clause )`

`CLUSTER_DISTANCE ( INTO n [, cluster_id] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT cust_id FROM ( SELECT cust_id, rank() over (order by CLUSTER_DISTANCE(km_sh_clus_sample USING *) desc) rnk FROM mining_data_apply_v) WHERE rnk <= 11 ORDER BY rnk`

### CLUSTER_ID

`CLUSTER_ID ( [ schema . ] model mining_attribute_clause )`

`CLUSTER_ID ( INTO n mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT CLUSTER_ID(km_sh_clus_sample USING *) AS clus, COUNT(*) AS cnt FROM mining_data_apply_v GROUP BY CLUSTER_ID(km_sh_clus_sample USING *) ORDER BY cnt DESC`

### CLUSTER_PROBABILITY

`CLUSTER_PROBABILITY ( [ schema . ] model [, cluster_id ] mining_attribute_clause )`

`CLUSTER_PROBABILITY ( INTO n [, cluster_id] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

### CLUSTER_SET

`CLUSTER_SET ( [ schema . ] model [ , topN [ , cutoff ] ] mining_attribute_clause )`

`CLUSTER_SET ( INTO n [, topN [, cutoff]] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT S.cluster_id, probability prob, CLUSTER_DETAILS(em_sh_clus_sample, S.cluster_id, 5 USING T.*) det FROM (SELECT v.*, CLUSTER_SET(em_sh_clus_sample, NULL, 0.2 USING *) pset FROM mining_data_apply_v v WHERE cust_id = 100955) T, TABLE(T.pset) S ORDER BY 2 DESC`

### FEATURE_DETAILS

`FEATURE_DETAILS ( [ schema . ] model [ , feature_id [ , topN ] ] [ DESC | ASC | ABS ] mining_attribute_clause )`

`FEATURE_DETAILS ( INTO n [ , feature_id [ , topN ] ] [ DESC | ASC | ABS ] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT S.feature_id fid, value val, FEATURE_DETAILS(nmf_sh_sample, S.feature_id, 5 using T.*) det FROM (SELECT v.*, FEATURE_SET(nmf_sh_sample, 3 USING *) fset FROM mining_data_apply_v v WHERE cust_id = 100002) T, TABLE(T.fset) S ORDER BY 2 DESC`

### FEATURE_ID

`FEATURE_ID( [ schema . ] model mining_attribute_clause )`

`FEATURE_ID ( INTO n mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT FEATURE_ID(nmf_sh_sample USING *) AS feat, COUNT(*) AS cnt FROM nmf_sh_sample_apply_prepared GROUP BY FEATURE_ID(nmf_sh_sample USING *) ORDER BY cnt DESC, feat DESC`

### FEATURE_SET

`FEATURE_SET ( [ schema . ] model [, topN [, cutoff ] ] mining_attribute_clause )`

`FEATURE_SET ( INTO n [, topN [, cutoff ] ] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

### FEATURE_VALUE

`FEATURE_VALUE ( [ schema . ] model [, feature_id ] mining_attribute_clause )`

`FEATURE_VALUE ( INTO n [ , feature_id ] mining_attribute_clause ) OVER ( mining_analytic_clause )`

`USING { * | { [ schema . ] table . * | expr [ [ AS ]alias ] } [, { [ schema . ] table . * | expr [ [ AS ] alias ] } ]... }`

`[ query_partition_clause ] [ order_by_clause ]`

示例 `SELECT * FROM (SELECT cust_id, FEATURE_VALUE(nmf_sh_sample, 3 USING *) match_quality FROM nmf_sh_sample_apply_prepared ORDER BY match_quality DESC) WHERE ROWNUM < 11`

### FIRST_VALUE

`FIRST_VALUE { (expr) [ {RESPECT | IGNORE} NULLS ] | (expr [ {RESPECT | IGNORE} NULLS ]) } OVER (analytic_clause)`

示例 `SELECT employee_id, last_name, salary, hire_date, FIRST_VALUE(last_name) OVER (ORDER BY salary ASC ROWS UNBOUNDED PRECEDING) AS fv FROM (SELECT * FROM employees WHERE department_id = 90 ORDER BY hire_date)`

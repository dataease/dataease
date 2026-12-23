# Oracle SELECT · return_rows_clause 至 with_clause

> 在 Oracle Database 19c 查 Oracle SELECT 的参数、写法或返回结果时读。

### return_rows_clause

`RETURN { UPDATED | ALL } ROWS`

### rollup_cube_clause

`{ ROLLUP | CUBE } (grouping_expression_list)`

### row_limiting_clause

Oracle 12c 起支持此子句。旧版分页的完整示例见 pagination。

`[ OFFSET offset { ROW | ROWS } ] [ FETCH { FIRST | NEXT } [ { rowcount | percent PERCENT } ] { ROW | ROWS } { ONLY | WITH TIES } ]`

### row_pattern

`[ row_pattern | ] row_pattern_term Note: The vertical bar is part of the syntax rather than BNF notation.`

### row_pattern_aggregate_func

`[ RUNNING | FINAL ] aggregate_function`

### row_pattern_classifier_func

`CLASSIFIER()`

### row_pattern_clause

`MATCH_RECOGNIZE ( [ row_pattern_partition_by ] [ row_pattern_order_by ] [ row_pattern_measures ] [ row_pattern_rows_per_match ] [ row_pattern_skip_to ] PATTERN (row_pattern) [ row_pattern_subset_clause ] DEFINE row_pattern_definition_list )`

### row_pattern_definition

`variable_name AS condition`

### row_pattern_definition_list

`row_pattern_definition [, row_pattern_definition ]...`

### row_pattern_factor

`row_pattern_primary [ row_pattern_quantifier ]`

### row_pattern_match_num_func

`MATCH_NUMBER()`

### row_pattern_measure_column

`expr AS c_alias`

### row_pattern_measures

`MEASURES row_pattern_measure_column [, row_pattern_measure_column ]...`

### row_pattern_nav_compound

`{ PREV | NEXT } ( [ RUNNING | FINAL ] { FIRST | LAST } ( expr [, offset ] ) [, offset] )`

### row_pattern_nav_logical

`[ RUNNING | FINAL ] { FIRST | LAST } ( expr [, offset ] )`

### row_pattern_nav_physical

`{ PREV | NEXT } ( expr [, offset ] )`

### row_pattern_navigation_func

`row_pattern_nav_logical | row_pattern_nav_physical | row_pattern_nav_compound`

### row_pattern_order_by

`ORDER BY column [, column ]...`

### row_pattern_partition_by

`PARTITION BY column [, column ]...`

### row_pattern_permute

`PERMUTE ( row_pattern [, row_pattern ]...)`

### row_pattern_primary

`variable_name | $ | ^ | ( [ row_pattern ] ) | {- row_pattern -} | row_pattern_permute Note: The curly brackets are part of the syntax rather than BNF notation.`

### row_pattern_quantifier

`* [ ? ] | + [ ? ] | ? [ ? ] | { [ unsigned_integer ] , [ unsigned_integer ] } [ ? ] | { unsigned_integer } Note: The curly brackets are part of the syntax rather than BNF notation.`

### row_pattern_rec_func

`row_pattern_classifier_func | row_pattern_match_num_func | row_pattern_navigation_func | row_pattern_aggregate_func`

### row_pattern_rows_per_match

`ONE ROW PER MATCH | ALL ROWS PER MATCH`

### row_pattern_skip_to

`AFTER MATCH { SKIP TO NEXT ROW | SKIP PAST LAST ROW | SKIP TO FIRST variable_name | SKIP TO LAST variable_name | SKIP TO variable_name }`

### row_pattern_subset_clause

`SUBSET row_pattern_subset_item [, row_pattern_subset_item ]...`

### row_pattern_subset_item

`variable_name = ( variable_name [, variable_name ] )`

### row_pattern_term

`[ row_pattern_term ] row_pattern_factor`

### sample_clause

`SAMPLE [ BLOCK ] (sample_percent) [ SEED (seed_value) ]`

### search_clause

`{ SEARCH { DEPTH FIRST BY c_alias [, c_alias]... [ ASC | DESC ] [ NULLS FIRST | NULLS LAST ] | BREADTH FIRST BY c_alias [, c_alias]... [ ASC | DESC ] [ NULLS FIRST | NULLS LAST ] } SET ordering_column }`

### select

`subquery [ for_update_clause ] ;`

### select_list

`{ * | { query_name.* | [ schema. ] { table | view | materialized view } .* | t_alias.* | expr [ [ AS ] c_alias ] } [, { query_name.* | [ schema. ] { table | view | materialized view } .* | t_alias.* | expr [ [ AS ] c_alias ] } ]... }`

### shards_clause

`SHARDS( [schema.] { table | view } )`

### single_column_for_loop

`FOR dimension_column { IN ( { literal [, literal ]... | subquery } ) | [ LIKE pattern ] FROM literal TO literal { INCREMENT | DECREMENT } literal }`

### subav_clause

`USING { [schema.]base_av_name [hierarchies_clause] [filter_clauses] [add_calcs_clause] }`

### subav_factoring_clause

`subav_name ANALYTIC VIEW AS (subav_clause)`

### subquery

`{ query_block | subquery { UNION [ALL] | INTERSECT | MINUS } subquery [ { UNION [ALL] | INTERSECT | MINUS } subquery ]... | ( subquery ) } [ order_by_clause ] [ row_limiting_clause ]`

### subquery_factoring_clause

`query_name ([c_alias [, c_alias]...]) AS (subquery) [search_clause] [cycle_clause]`

### subquery_restriction_clause

`WITH { READ ONLY | CHECK OPTION } [ CONSTRAINT constraint ]`

### table_collection_expression

`TABLE (collection_expression) [ (+) ]`

### table_reference

`{ { { ONLY (query_table_expression) | query_table_expression } [ flashback_query_clause ] [ pivot_clause | unpivot_clause | row_pattern_clause ] } | containers_clause | shards_clause } [ t_alias ]`

### unpivot_clause

`UNPIVOT [ {INCLUDE | EXCLUDE} NULLS ] ( { column | ( column [, column]... ) } pivot_for_clause unpivot_in_clause )`

### unpivot_in_clause

`IN ( { column | ( column [, column]... ) } [ AS { literal | ( literal [, literal]... ) } ] [, { column | ( column [, column]... ) } [ AS {literal | ( literal [, literal]... ) } ] ]... )`

### where_clause

`WHERE condition`

### with_clause

`WITH [ plsql_declarations ] [ subquery_factoring_clause | subav_factoring_clause ] [, { subquery_factoring_clause | subav_factoring_clause } ]`

# Oracle SELECT · add_calcs_clause 至 reference_model

> 在 Oracle Database 19c 查 Oracle SELECT 的参数、写法或返回结果时读。

### add_calcs_clause

`ADD MEASURES (calc_meas_clause [, calc_meas_clause]â¦)`

### calc_meas_clause

`AS ( expression )`

### cell_assignment

`measure_column [ { { condition | expr | single_column_for_loop } [, { condition | expr | single_column_for_loop } ]... | multi_column_for_loop } ] Note: The outer square brackets are part of the syntax. In this case, they do not indicate optionality.`

### cell_reference_options

`[ { IGNORE | KEEP } NAV ] [ UNIQUE { DIMENSION | SINGLE REFERENCE } ]`

### containers_clause

`CONTAINERS( [schema.] { table | view } )`

### cross_outer_apply_clause

`{ CROSS | OUTER } APPLY { table_reference | collection_expression }`

### cycle_clause

`{CYCLE c_alias [, c_alias]... SET cycle_mark_c_alias TO cycle_value DEFAULT no_cycle_value }`

### expression_list

`{ expr [, expr ]... | ( [expr [, expr ]] ...) }`

### filter_clause

`hier_id TO predicate`

### filter_clauses

`FILTER FACT (filter_clause [, filter_clause]â¦)`

### flashback_query_clause

`{ VERSIONS BETWEEN { SCN | TIMESTAMP } { expr | MINVALUE } AND { expr | MAXVALUE } | VERSIONS PERIOD FOR valid_time_column BETWEEN { expr | MINVALUE } AND { expr | MAXVALUE } | AS OF { SCN | TIMESTAMP } expr | AS OF PERIOD FOR valid_time_column expr }`

### group_by_clause

`GROUP BY { expr | rollup_cube_clause | grouping_sets_clause } [, { expr | rollup_cube_clause | grouping_sets_clause } ]... [ HAVING condition ]`

### grouping_expression_list

`expression_list [, expression_list ]...`

### grouping_sets_clause

`GROUPING SETS ({ rollup_cube_clause | grouping_expression_list })`

### hierarchical_query_clause

`{ CONNECT BY [ NOCYCLE ] condition [ START WITH condition ] | START WITH condition CONNECT BY [ NOCYCLE ] condition }`

### hierarchies_clause

`HIERARCHIES ( [ hier_id [, hier_id]... ] )`

### inline_analytic_view

`ANALYTIC VIEW (sub_av_clause) [[AS] inline_av_alias]`

### inline_external_table

`EXTERNAL '(' '(' column_definition ',' ')' inline_external_table_properties ')'`

### inline_external_table_properties

`TYPE [ access_driver_type ] external_table_data_props [ REJECT LIMIT { integer | UNLIMITED }`

### inner_cross_join_clause

`{ [ INNER ] JOIN table_reference { ON condition | USING (column [, column ]...) } | { CROSS | NATURAL [ INNER ] } JOIN table_reference }`

### join_clause

`table_reference { inner_cross_join_clause | outer_join_clause | cross_outer_apply_clause }...`

### main_model

`[ MAIN main_model_name ] model_column_clauses [ cell_reference_options ] model_rules_clause`

### model_clause

`MODEL [ cell_reference_options ] [ return_rows_clause ] [ reference_model ]... main_model`

### model_column_clauses

`[ PARTITION BY (expr [ c_alias ] [, expr [c_alias] ]...) ] DIMENSION BY (expr [c_alias] [, expr [c_alias] ]...) MEASURES (expr [c_alias] [, expr [c_alias] ]...)`

### model_iterate_clause

`ITERATE ( number ) [ UNTIL ( condition ) ]`

### model_rules_clause

`[ RULES [ { UPDATE | UPSERT [ ALL ] } ] [ { AUTOMATIC | SEQUENTIAL } ORDER ] [ model_iterate_clause ] ] ( [ { UPDATE | UPSERT [ ALL ] } ] cell_assignment [ order_by_clause ] = expr [, [ { UPDATE | UPSERT [ ALL ] } ] cell_assignment [ order_by_clause ] = expr ]... )`

### modified_external_table

`EXTERNAL MODIFY modify_external_table_properties`

### modify_external_table_properties

`DEFAULT DIRECTORY directory [ LOCATION '(' directory ':' ''' location_specifier ''' ')' ] [ ACCESS PARAMETERS [ BADFILE filename ] [ LOGFILE filename ] [ DISCARDFILE filename ] ] [ REJECT LIMIT { integer | UNLIMITED ]`

### multi_column_for_loop

`FOR (dimension_column [, dimension_column ]...) IN ( { (literal [, literal ]...) [ (literal [, literal ]...) ]... | subquery } )`

### order_by_clause

`ORDER [ SIBLINGS ] BY { expr | position | c_alias } [ ASC | DESC ] [ NULLS FIRST | NULLS LAST ] [, { expr | position | c_alias } [ ASC | DESC ] [ NULLS FIRST | NULLS LAST ] ]...`

### outer_join_clause

`[ query_partition_clause ] [ NATURAL ] outer_join_type JOIN table_reference [ query_partition_clause ] [ ON condition | USING ( column [, column ]...) ]`

### outer_join_type

`{ FULL | LEFT | RIGHT } [ OUTER ]`

### partition_extension_clause

`{ PARTITION (partition) | PARTITION FOR (partition_key_value [, partition_key_value]...) | SUBPARTITION (subpartition) | SUBPARTITION FOR (subpartition_key_value [, subpartition_key_value]...) }`

### pivot_clause

`PIVOT [ XML ] ( aggregate_function ( expr ) [[AS] alias ] [, aggregate_function ( expr ) [[AS] alias ] ]... pivot_for_clause pivot_in_clause )`

### pivot_for_clause

`FOR { column | ( column [, column]... ) }`

### pivot_in_clause

`IN ( { { { expr | ( expr [, expr]... ) } [ [ AS] alias] }... | subquery | ANY [, ANY]... } )`

### query_block

`[ with_clause ] SELECT [ hint ] [ { { DISTINCT | UNIQUE } | ALL } ] select_list FROM { table_reference | join_clause | ( join_clause ) | inline_analytic_view } [ , { table_reference | join_clause | (join_clause) | inline_analytic_view} ] ... [ where_clause ] [ hierarchical_query_clause ] [ group_by_clause ] [ model_clause ]`

### query_partition_clause

`PARTITION BY { expr[, expr ]... | ( expr[, expr ]... ) }`

### query_table_expression

`{ query_name | [ schema. ] { table [ partition_extension_clause | @ dblink ] | { view | materialized view } [ @ dblink ] | analytic_view [ hierarchies_clause ] ) ] | hierarchy } [sample_clause] | [ LATERAL ] (subquery [ subquery_restriction_clause ]) | table_collection_expression }`

### reference_model

`REFERENCE reference_model_name ON (subquery) model_column_clauses [ cell_reference_options ]`

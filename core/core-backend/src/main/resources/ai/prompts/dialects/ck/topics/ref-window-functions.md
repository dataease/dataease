# window-functions · cume_dist 至 row_number

> 在 ClickHouse 查 window-functions 的参数、写法或返回结果时读。

### cume_dist

`cume_dist () OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column] [RANGE BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING]] | [window_name]) FROM table_name WINDOW window_name as ([PARTITION BY grouping_column] [ORDER BY sorting_column] RANGE BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING)`

* 当前行的相对排名。返回类型为 Float64，取值范围为 [0, 1]。Float64。

### dense_rank

* 分区内当前行的序号值，且排名连续无间断。UInt64。

### first_value

`first_value (column_name) [[RESPECT NULLS] | [IGNORE NULLS]] OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column] [ROWS or RANGE expression_to_bound_rows_withing_the_group]] | [window_name]) FROM table_name WINDOW window_name as ([PARTITION BY grouping_column] [ORDER BY sorting_column])`

* 在其有序窗口帧内计算得到的第一个值。

### lag

`lag(x[, offset[, default]]) OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column]] | [window_name]) FROM table_name WINDOW window_name as ([[PARTITION BY grouping_column] [ORDER BY sorting_column])`

* 在有序窗口中，位于当前行之前指定物理偏移量处那一行所计算出的值。

### lagInFrame

`lagInFrame(x[, offset[, default]]) OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column] [ROWS or RANGE expression_to_bound_rows_withing_the_group]] | [window_name]) FROM table_name WINDOW window_name as ([[PARTITION BY grouping_column] [ORDER BY sorting_column])`

* 在有序窗口帧中，相对于当前行具有指定物理偏移量的那一行上所计算得到的值。

### last_value

`last_value (column_name) [[RESPECT NULLS] | [IGNORE NULLS]] OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column] [ROWS or RANGE expression_to_bound_rows_withing_the_group]] | [window_name]) FROM table_name WINDOW window_name as ([[PARTITION BY grouping_column] [ORDER BY sorting_column])`

* 在其有序窗口帧中计算得到的最后一个值。

### lead

`lead(x[, offset[, default]]) OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column]] | [window_name]) FROM table_name WINDOW window_name as ([[PARTITION BY grouping_column] [ORDER BY sorting_column])`

* 在有序窗口帧中，位于当前行之后 offset 行对应行所计算得到的值。

### leadInFrame

`leadInFrame(x[, offset[, default]]) OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column] [ROWS or RANGE expression_to_bound_rows_withing_the_group]] | [window_name]) FROM table_name WINDOW window_name as ([[PARTITION BY grouping_column] [ORDER BY sorting_column])`

* 在有序窗口帧中，位于当前行之后 offset 行的那一行上所计算得到的值。

### nth_value

`nth_value (x, offset) OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column] [ROWS or RANGE expression_to_bound_rows_withing_the_group]] | [window_name]) FROM table_name WINDOW window_name as ([[PARTITION BY grouping_column] [ORDER BY sorting_column])`

* 在其有序窗口帧中，相对于第 n 行 (offset) 得到的首个非 NULL 值。

示例 `SELECT player, salary, nth_value(player,3) OVER(ORDER BY salary DESC) AS third_highest_salary FROM salaries`

### rank

`rank () OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column] [ROWS or RANGE expression_to_bound_rows_withing_the_group]] | [window_name]) FROM table_name WINDOW window_name as ([[PARTITION BY grouping_column] [ORDER BY sorting_column])`

* 当前分区内当前行的序号，允许存在缺口。UInt64。

### row_number

`row_number (column_name) OVER ([[PARTITION BY grouping_column] [ORDER BY sorting_column] [ROWS or RANGE expression_to_bound_rows_withing_the_group]] | [window_name]) FROM table_name WINDOW window_name as ([[PARTITION BY grouping_column] [ORDER BY sorting_column])`

* 分区内当前行的编号。UInt64。

# Array · ARRAY 至 SUBARRAY

> 在 Amazon Redshift 查 Array 的参数、写法或返回结果时读。

### ARRAY

`ARRAY( [ expr1 ] [, expr2 [, ... ]] )`

返回 SUPER。

示例 `SELECT ARRAY(1,50,null,100)`

### ARRAYS_OVERLAP

`ARRAYS_OVERLAP( array1 , array2 )`

返回 BOOLEAN。

示例 `SELECT ARRAYS_OVERLAP(ARRAY('blue', 'green'), ARRAY('red', 'green'))`

### ARRAY_CONCAT

`ARRAY_CONCAT( array1 , array2 )`

返回 SUPER。

示例 `SELECT ARRAY_CONCAT(ARRAY(10001,10002),ARRAY(10003,10004))`

### ARRAY_CONTAINS

`ARRAY_CONTAINS( array , value [, null_match ] )`

返回 BOOLEAN。

示例 `SELECT ARRAY_CONTAINS(ARRAY('red', 'green'), 'red')`

### ARRAY_DISTINCT

`ARRAY_DISTINCT( array )`

返回 SUPER。

示例 `SELECT ARRAY_DISTINCT(ARRAY(1, 1, 'a', 'a', NULL, NULL))`

### ARRAY_EXCEPT

`ARRAY_EXCEPT( array1 , array2 [, distinct ] )`

返回 SUPER。

示例 `SELECT ARRAY_EXCEPT(ARRAY('a','b','c'), ARRAY('b','c','d'))`

### ARRAY_FLATTEN

`ARRAY_FLATTEN( array )`

返回 SUPER。

示例 `SELECT ARRAY_FLATTEN(ARRAY(ARRAY(1,2,3,4),ARRAY(5,6,7,8),ARRAY(9,10)))`

### ARRAY_INTERSECTION

`ARRAY_INTERSECTION( array1 , array2 [, distinct ] )`

返回 SUPER。

示例 `SELECT ARRAY_INTERSECTION(ARRAY('a','b','c'), ARRAY('b','c','d'))`

### ARRAY_POSITION

`ARRAY_POSITION( array , value [, null_match ] )`

示例 `SELECT ARRAY_POSITION(ARRAY('red', 'green'), 'red')`

### ARRAY_POSITIONS

`ARRAY_POSITIONS( array , value [, null_match ] )`

返回 SUPER。

示例 `SELECT ARRAY_POSITIONS(ARRAY('red', 'green', 'red'), 'red')`

### ARRAY_SORT

`ARRAY_SORT( array [, sort_ascending [, nulls_first ]] )`

返回 SUPER。

示例 `SELECT ARRAY_SORT(ARRAY('b', 'a', 0, NULL, 1, false))`

### ARRAY_UNION

`ARRAY_UNION( array1 , array2 )`

返回 SUPER。

示例 `SELECT ARRAY_UNION(ARRAY('a','b','b'), ARRAY('b','c','c'))`

### GET_ARRAY_LENGTH

`GET_ARRAY_LENGTH( super_expr )`

示例 `SELECT GET_ARRAY_LENGTH(ARRAY(1,2,3,4,5,6,7,8,9,10))`

### SPLIT_TO_ARRAY

`SPLIT_TO_ARRAY( string , delimiter )`

返回 SUPER。

示例 `SELECT SPLIT_TO_ARRAY('12|345|6789', '|')`

### SUBARRAY

`SUBARRAY( super_expr , start_position , length )`

返回 SUPER。

示例 `SELECT SUBARRAY(ARRAY('a', 'b', 'c', 'd', 'e', 'f'), 2, 3)`

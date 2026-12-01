# 数组、索引和 UNNEST

> 需要处理已声明的数组参数、找到首末索引、将数组展开成行或判断数组容量时读。

以下 a 表示可见的数组类型变量或参数；普通数组与关联数组的索引规则不同。宿主只暴露普通表列时，先确认实际输入类型。

### ARRAY_FIRST

`ARRAY_FIRST(a)`。返回最小索引；空数组返回 NULL。例如 `ARRAY_FIRST(a)`。

### ARRAY_LAST

`ARRAY_LAST(a)`。返回最大索引；空数组返回 NULL。例如 `ARRAY_LAST(a)`。

### ARRAY_NEXT

`ARRAY_NEXT(a, i)`。返回严格大于 i 的下一个索引；不存在时为 NULL。例如 `ARRAY_NEXT(a,i)`。

### ARRAY_PRIOR

`ARRAY_PRIOR(a, i)`。返回严格小于 i 的上一个索引；不存在时为 NULL。例如 `ARRAY_PRIOR(a,i)`。

### CARDINALITY

`CARDINALITY(a)`。返回元素个数；非空的空数组为 0。例如 `CARDINALITY(a)`。

### MAX_CARDINALITY

`MAX_CARDINALITY(a)`。返回普通数组声明的最大容量，BIGINT；关联数组返回 NULL。例如 `MAX_CARDINALITY(a)`。

### ARRAY_DELETE

`ARRAY_DELETE(a [, i [, j]])`。关联数组可删除单个索引或一段索引并返回新数组；普通数组只能清空，不可指定非空索引。例如 `ARRAY_DELETE(a,i,j)`。

### TRIM_ARRAY / ARRAY_TRIM

`TRIM_ARRAY(a, n)`。从普通数组末尾去掉 n 项；只允许在支持数组的赋值语句右侧使用，普通 SELECT 使用此形式会报错。例如 `TRIM_ARRAY(a,2)`。

### UNNEST

`FROM UNNEST(a) WITH ORDINALITY AS u(value, pos)`。将普通数组转换为关系行，可返回从 1 开始的序号；展开多个普通数组按最长者输出，较短者以 NULL 补齐。例如 `SELECT u.value,u.pos FROM UNNEST(a) WITH ORDINALITY AS u(value,pos)`。

# types · 构造组合值 至 路径

> 按 KingbaseES V8 手册查范围包含与开闭端点、组合值和二维点、线段或路径的类型写法时读。

### 构造组合值

`'( val1 , val2 , ... )'`

`'("fuzzy dice",42,1.99)'`

`'("fuzzy dice",42,)'`

### 点

`( x , y ) x , y`

### 线

`{ A, B, C }`

`[ ( x1 , y1 ) , ( x2 , y2 ) ] ( ( x1 , y1 ) , ( x2 , y2 ) ) ( x1 , y1 ) , ( x2 , y2 ) x1 , y1 , x2 , y2`

### 线段

`[ ( x1 , y1 ) , ( x2 , y2 ) ] ( ( x1 , y1 ) , ( x2 , y2 ) ) ( x1 , y1 ) , ( x2 , y2 ) x1 , y1 , x2 , y2`

### 组合类型输入和输出语法

`'( 42)'`

### 美元引用的字符串常量

`$$Dianne's horse$$ $SomeTag$Dianne's horse$SomeTag$`

`$function$ BEGIN RETURN ($1 ~ $q$[\t\r\n\v\\]$q$); END; $function$`

### 范围输入/输出

`int4range(2,5) @> 5` 为假，`int4range(2,5,'[]') @> 5` 为真。
相等的两个端点在默认左闭右开构造下得到空范围；上界传 SQL NULL 则表示无上界。

`(lower-bound,upper-bound) (lower-bound,upper-bound] [lower-bound,upper-bound) [lower-bound,upper-bound] empty`

### 访问组合类型

示例 `SELECT (item).name FROM on_hand WHERE (item).price > 9.99`

### 货币类型

`MONEY`

示例 `SELECT '12.34'::float8::numeric::money; SELECT '52093.89'::money::numeric::float8;`

### 路径

`[ ( x1 , y1 ) , ... , ( xn , yn ) ] ( ( x1 , y1 ) , ... , ( xn , yn ) ) ( x1 , y1 ) , ... , ( xn , yn ) ( x1 , y1 , ... , xn , yn ) x1 , y1 , ... , xn , yn`

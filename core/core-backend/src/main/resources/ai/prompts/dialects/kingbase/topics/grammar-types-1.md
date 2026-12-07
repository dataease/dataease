# types · BFILE类型 至 方框

> 在 KingbaseES V8 查 types 的参数、写法或返回结果时读。

### BFILE类型

`BFILE`

### BIGINT数据类型

`BIGINT`

### DOUBLE PRECISION 类型

`DOUBLE PRECISION` 表示 8 字节双精度近似数。

### BIGSERIAL类型

`BIGSERIAL` 定义由序列提供默认值的自增 bigint 列。

### BINARY_DOUBLE类型

Oracle 模式可用 D 后缀表示 64 位双精度字面量，手册示例返回 float8。

### BINARY_FLOAT类型

`REAL`

### BINARY类型

`binary[(n)]`

### BIT VARYING类型

`BIT VARYING(n)`

### BIT类型

`BIT[(n)]`

### BIT类型（MySQL模式）

`BIT[(n)]`

### BLOB 类型

`BLOB`

### BYTEA 类型

`BYTEA`

### CLOB类型

`CLOB`

### DATE数据类型

`DATE`

### DECIMAL 数据类型

`DECIMAL(precision, scale)`

### FIXED 数据类型（MySQL 模式）

`FIXED [(precision, scale)]`

### FLOAT 类型

`FLOAT 或 FLOAT(p)`

### INTEGER数据类型

`INTEGER`

### INTERVAL数据类型

`interval[(fp)]`

`interval[(fp)] 'expr'`

`interval opt_field`

### JSONB包含和存在

示例 `SELECT doc->'site_name' FROM websites WHERE doc @> '{"tags":[{"term":"paris"}, {"term":"food"}]}';`

### JSONB索引

`{ "guid": "9c36adc1-7fb5-4d5b-83b4-90356a46061a", "name": "Angela Barton", "is_active": true, "company": "Magnafone", "address": "178 Howard Place, Gulf, Washington, 702", "registered": "2009-11-07T08:53:22 +08:00", "latitude": 19.793713, "longitude": 86.513373, "tags": [ "enim", "aliquip", "qui" ] }`

`对象 > 数组 > 布尔 > 数字 > 字符串 > 空值 带有 n 对的对象 > 带有 n - 1 对的对象 带有 n 个元素的数组 > 带有 n - 1 个元素的数组`

`key-1, value-1, key-2 ...`

示例 `SELECT jdoc->'guid', jdoc->'name' FROM api WHERE jdoc @@ '$.tags[*] == "qui"';`

### LONG RAW 类型

`LONG RAW`

### LONGTEXT 数据类型（MySQL模式）

`LONGTEXT`

### MEDIUMINT/MIDDLEINT/INT3

`MEDIUMINT/MIDDLEINT/INT3`

### MEDIUMTEXT类型（MySQL模式）

`MEDIUMTEXT`

### NCLOB类型

`NCLOB`

### NUMERIC 数据类型

`NUMERIC(precision, scale)`

### RAW 类型

`RAW [(n)]`

### REAL类型

`REAL`

### SERIAL类型

`SERIAL`

### SIGNED/UNSIGNED数据类型

`unsigned signed [ unsigned] { int|int4|integer } [ unsigned] { int8|bigint } { tinyint|int1|smallint|int3|mediumint|middleint } signed { int|int4|integer } [ signed|unsigned ] { int8|bigint } [ signed|unsigned ]`

### SMALLINT数据类型

`SMALLINT`

### SMALLSERIAL类型

`SMALLSERIAL`

### TEXT类型

`TEXT`

### TINYINT数据类型

`TINYINT`

### TINYTEXT类型（MySQL模式）

`TINYTEXT`

### UUID类型

`a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11`

`A0EEBC99-9C0B-4EF8-BB6D-6BB9BD380A11 {a0eebc99-9c0b-4ef8-bb6d-6bb9bd380a11} a0eebc999c0b4ef8bb6d6bb9bd380a11 a0ee-bc99-9c0b-4ef8-bb6d-6bb9-bd38-0a11 {a0eebc99-9c0b4ef8-bb6d6bb9-bd380a11}`

### VARBINARY类型

`varbinary(n)`

### YEAR类型

`year`

### character varying[(n [char | byte])] 数据类型

`character varying[(n [char | byte])]`

`varchar[(n [char | byte])] varchar2[(n [char | byte])] nvarchar2[(n [char | byte])] nvarchar[(n [char |byte])]`

### character[(n [char | byte])]数据类型

`character[(n [char | byte])]`

### interval输入

`[@] quantity unit [quantity unit...] [direction]`

`P quantity unit [ quantity unit ...] [ T [ quantity unit ...]]`

`P [ years-months-days ] [ T hours:minutes:seconds ]`

### time [ (p) ] with time zone类型

`time [ (p) ] with time zone`

### time [ (p) ] without time zone类型

`time [ (p) ] without time zone`

### timestamp[ (p)] [ without time zone ]类型

`timestamp[ (p)] [ without time zone ]`

### timestamp[ (p)] with local time zone类型

`timestamp[ (p)] with local time zone`

### timestamp[ (p)] with time zone类型

`timestamp[ (p)] with time zone`

### time类型

`time`

### 其他类型的常量

`type 'string' 'string'::type CAST ( 'string' AS type )`

`typename ( 'string' )`

### 创建XML值

`XMLPARSE ( { DOCUMENT | CONTENT } value)`

`XMLPARSE (DOCUMENT '<?xml version="1.0"?><book><title>Manual</title><chapter>...</chapter></book>') XMLPARSE (CONTENT 'abc<foo>bar</foo><bar>foo</bar>')`

`xml '<foo>bar</foo>' '<foo>bar</foo>'::xml`

### 圆

`< ( x , y ) , r > ( ( x , y ) , r ) ( x , y ) , r x , y , r`

### 在数组中搜索

示例 `SELECT * FROM sal_emp WHERE pay_by_quarter[1] = 10000 OR pay_by_quarter[2] = 10000 OR pay_by_quarter[3] = 10000 OR pay_by_quarter[4] = 10000;`

### 在查询中使用组合类型

示例 `SELECT c FROM inventory_item c;`

### 多边形

`( ( x1 , y1 ) , ... , ( xn , yn ) ) ( x1 , y1 ) , ... , ( xn , yn ) ( x1 , y1 , ... , xn , yn ) x1 , y1 , ... , xn , yn`

### 字符串常量

示例 `SELECT 'foo' 'bar';`

### 对象标识符类型

示例 `SELECT * FROM sys_attribute WHERE attrelid = 'mytable'::regclass;`

### 对远程数据库中对象的引用

示例 `SELECT * FROM departments@mydblink ;`

### 布尔类型

`BOOLEAN`

### 带有Unicode转义的字符串常量

`U&'d\0061t\+000061'`

`U&'\0441\043B\043E\043D'`

`U&'d!0061t!+000061' UESCAPE '!'`

### 引用其他 Schema 中的对象

`schema.object`

### 引用对象类型的属性和方法

示例 `SELECT c.cust_address.postal_code FROM customers c`

### 数字常量

`digits digits.[digits][e[+-]digits] [digits].digits[e[+-]digits] digitse[+-]digits`

`42 3.5 4. .001 5e2 1.925e-3`

### 数据库对象命名规则

`last_name horse hr.hire_date "EVEN THIS & THAT!" a_very_long_and_valid_name`

### 数据库对象引用方式

`[ schema. ] object [ .part ]`

### 数组值输入

`'{ val1 delim val2 delim ... }'`

### 数组类型的定义

`pay_by_quarter integer ARRAY[4],`

`pay_by_quarter integer ARRAY,`

### 方框

`( ( x1 , y1 ) , ( x2 , y2 ) ) ( x1 , y1 ) , ( x2 , y2 ) x1 , y1 , x2 , y2`

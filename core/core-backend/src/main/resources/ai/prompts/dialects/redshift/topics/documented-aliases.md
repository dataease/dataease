# Amazon Redshift 长度、摘要、空间函数与官方别名

> 按旧函数名、空间函数 2D 别名、字符长度或 DLOG1 查写法时读。

### FUNC_SHA1

`FUNC_SHA1('abc')`

SHA1 的别名。返回输入的 SHA-1 摘要。

### SHA

`SHA('abc')`

SHA1 的别名。返回输入的 SHA-1 摘要。

### DLOG1

`DLOG1(2.0)`

LN 的别名。返回自然对数，输入须为正。

### ST_Force3D

`ST_Force3D(shape)`

ST_Force3DZ 的别名。返回带 Z 坐标的几何值。

### ST_Length2D

`ST_Length2D(shape)`

ST_Length 的别名。按支持的空间型别计算长度，单位取决于空间类型和坐标系。

### ST_Perimeter2D

`ST_Perimeter2D(shape)`

ST_Perimeter 的别名。返回周长，须核对空间型别和单位。

### BTTEXT_PATTERN_CMP

`BTTEXT_PATTERN_CMP('ab','ac')`

BPCHARCMP 的别名。按底层比较规则返回负数、零或正数。

### REPLICATE

`REPLICATE('ab',2)`

REPEAT 的别名。按次数重复输入字符串，返回文本。

### CHAR_LENGTH

`CHAR_LENGTH('Ab')`

LEN 的别名。返回字符数。定长 CHAR 的尾部空格和 VARCHAR 的处理有差别。

### CHARACTER_LENGTH

`CHARACTER_LENGTH('Ab')`

LEN 的别名。返回字符数。定长 CHAR 的尾部空格和 VARCHAR 的处理有差别。

### LENGTH

`LENGTH('Ab')`

LEN 的别名。返回字符数。定长 CHAR 的尾部空格和 VARCHAR 的处理有差别。

### TEXTLEN

`TEXTLEN('Ab')`

LEN 的别名。返回字符数。定长 CHAR 的尾部空格和 VARCHAR 的处理有差别。

### USER

`SELECT USER`

与 CURRENT_USER 同义，返回当前数据库用户名。

# SYSIBM 与 SYSFUN 的同名函数

> 已有 SQL 限定 SYSFUN、大小写结果依语言区域不同，或需要核对同名函数的参数个数和类型时读。

### LOWER

`LOWER(s,'tr_TR')`。依语言区域处理小写转换。

### LCASE

`LCASE(s,'tr_TR')`。依语言区域处理小写转换。

### UPPER

`UPPER(s,'tr_TR')`。依语言区域处理大写转换。

### UCASE

`UCASE(s,'tr_TR')`。依语言区域处理大写转换。

### SYSFUN.LCASE

`SYSFUN.LCASE(s)`。转换单字节 A-Z；带变音符号的字符不会按 Unicode 语言区域方式转换。

### LTRIM

`SYSFUN.LTRIM(s)`。单参数，只剥离前导空格。

### RTRIM

`SYSFUN.RTRIM(s)`。单参数，只剥离尾部空格。

### MOD

`SYSFUN.MOD(7,3)`。对两个整数求余数，给定示例为 1。

### REPEAT

`SYSFUN.REPEAT('ab',2)`。返回重复后的字符串，旧重载对字符串长度有限制。

### REPLACE

`SYSFUN.REPLACE('aba','a','x')`。三参数字符串替换，源值长度受旧重载限制。

### RAND

`SYSFUN.RAND(3)`。以种子生成双精度伪随机数，函数字段勿作永久唯一键。

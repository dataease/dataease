# GaussDB 数组、向量、XML 与专门类型

> 需要确认数组、向量、XML 与专门类型的写法、别名或转换结果时读。

### 伪类型

伪类型出现在函数契约中。例如 anyarray 的元素与由同一签名推导出的 anyelement 对应。内部回调类型由数据库使用。

`any`、`anyelement`、`anyarray`、`anynonarray`、`anyenum`、`anyrange`、`cstring`、`internal`、`language_handler`、`fdw_handler`、`record`、`trigger`、`void`、`opaque`。

示例表达式 `array_append(ARRAY[3,6],9)`。

### XML类型

XML 解析须声明 DOCUMENT 或 CONTENT。使用 XPath 时可按需绑定命名空间。

`XML`。

示例表达式 `XMLPARSE(DOCUMENT '<sales/>')`。

### XMLTYPE类型

XMLTYPE 使用专有函数和对应兼容设置，先识别现有列类型。

`XMLTYPE`。

### 账本数据库使用的数据类型

HASH16、HASH32 属于账本字段，解释值需要具备账本功能和对应关系的读取权限。

`HASH16`、`HASH32`。

### SET类型

SET 的成员由建表时声明的值域决定。比较前区分成员串、成员顺序与普通文本。

`SET`。

### aclitem类型

ACLITEM 表示单项访问控制信息。依当前用户的权限通过系统目录读取。

`ACLITEM`。

### 数组类型

可用 ARRAY 构造器产生数组。有效下界和长度由具体数组决定。

`ARRAY`。

示例表达式 `ARRAY[5,7,9]`。

### 向量数据类型

向量有 FLOATVECTOR 与 BOOLVECTOR 两种。向量元素不能为 NULL，浮点元素还排除 NaN 和无穷值。

`FLOATVECTOR`、`BOOLVECTOR`。

### 向量化引擎支持的数据类型

向量化执行支持的数据类型依具体类型、宽度及执行计划而定。普通 SELECT 可用某个类型与本条查询能否走向量化路径需要分别核对。

[伪类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0347.html) · [XML类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0349.html) · [XMLTYPE类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0350.html) · [账本数据库使用的数据类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0351.html) · [SET类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0352.html) · [aclitem类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0353.html) · [数组类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1665.html) · [向量数据类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1666.html) · [向量化引擎支持的数据类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1667.html)

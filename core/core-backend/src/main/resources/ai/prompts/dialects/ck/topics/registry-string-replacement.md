# 注册表 String Replacement · REGEXP_REPLACE 至 replace

> 在 ClickHouse 26.11 查 注册表 String Replacement 的参数、写法或返回结果时读。

### REGEXP_REPLACE

`REGEXP_REPLACE(haystack, pattern, replacement)`

等价名称 replaceRegexpAll。起始版本 1.1.0。参数类型 haystack String；pattern const String；replacement const String。返回 String。

### replace

`replace(haystack, pattern, replacement)`

等价名称 replaceAll。起始版本 1.1.0。参数类型 haystack String；pattern const String；replacement const String。返回 String。

示例 `SELECT replaceAll('Hello, Hello world', 'Hello', 'Hi') AS res`

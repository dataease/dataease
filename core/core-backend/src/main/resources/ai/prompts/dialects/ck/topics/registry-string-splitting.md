# 注册表 String Splitting · array_to_string 至 splitByAlpha

> 在 ClickHouse 26.11 查 注册表 String Splitting 的参数、写法或返回结果时读。

### array_to_string

`array_to_string(arr[, separator])`

等价名称 arrayStringConcat。起始版本 1.1.0。参数类型 arr Array(T)；separator const String。返回 String。

### extractAllGroups

`extractAllGroups(s, regexp)`

等价名称 extractAllGroupsVertical。起始版本 20.5.0。参数类型 s String / FixedString；regexp const String / const FixedString。返回 Array(Array(String))。

### naiveBayesNgrams

`naiveBayesNgrams(text, n, mode[, start_token, end_token])`

起始版本 26.7.0。参数类型 text String；n const UInt；mode const String；start_token const String；end_token const String。返回 Array(String)。

示例 `SELECT naiveBayesNgrams('the cat sat', 2, 'token')`

### splitByAlpha

`splitByAlpha(s[, max_substrings])`

等价名称 alphaTokens。起始版本 1.1.0。参数类型 s String；max_substrings Int64。返回 Array(String)。

示例 `SELECT alphaTokens('abca1abc')`

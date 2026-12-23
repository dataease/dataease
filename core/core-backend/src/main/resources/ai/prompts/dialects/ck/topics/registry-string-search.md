# 注册表 String Search · REGEXP_LIKE 至 similarTo

> 在 ClickHouse 26.11 查 注册表 String Search 的参数、写法或返回结果时读。

### REGEXP_LIKE

`REGEXP_LIKE(haystack, pattern)`

等价名称 match。起始版本 1.1.0。参数类型 haystack String；pattern String。返回 UInt8。

示例 `SELECT match('Hello World', 'Hello.*')`

### REGEXP_MATCHES

`REGEXP_MATCHES(haystack, pattern)`

等价名称 match。起始版本 1.1.0。参数类型 haystack String；pattern String。返回 UInt8。

示例 `SELECT match('Hello World', 'Hello.*')`

### hasAllToken

`hasAllToken(input, needles[, tokenizer])`

等价名称 hasAllTokens。起始版本 25.10.0。参数类型 input String / FixedString / Nullable(String) / Nullable(FixedString) / Array(String) / Array(FixedString) / Array(Nullable(String)) / Array(Nullable(FixedString))；needles String / Array(String)；tokenizer const String。返回 UInt8。

### hasAnyToken

`hasAnyToken(input, needles[, tokenizer])`

等价名称 hasAnyTokens。起始版本 25.10.0。参数类型 input String / FixedString / Nullable(String) / Nullable(FixedString) / Array(String) / Array(FixedString) / Array(Nullable(String)) / Array(Nullable(FixedString))；needles String / Array(String)；tokenizer const String。返回 UInt8。

### instr

`instr(haystack, needle[, start_pos])`

等价名称 positionCaseInsensitive。起始版本 1.1.0。参数类型 haystack String / Enum；needle String；start_pos UInt*。返回 UInt64。

示例 `SELECT positionCaseInsensitive('Hello, world!', 'hello')`

### like

`like(haystack, pattern[, escape_character]) -- haystack LIKE pattern [ESCAPE 'escape_character']`

起始版本 1.1.0。参数类型 haystack String / FixedString；pattern String；escape_character String。返回 UInt8。

示例 `SELECT like('ClickHouse', '%House')`

### matchCaseInsensitive

`matchCaseInsensitive(haystack, pattern) -- haystack ~* pattern`

起始版本 26.8.0。参数类型 haystack String；pattern String。返回 UInt8。

示例 `SELECT matchCaseInsensitive('Hello World', 'hello.*'), 'Hello World' ~* 'HELLO.*'`

### matchPhrase

`matchPhrase(input, phrase[, tokenizer])`

等价名称 hasPhrase。起始版本 26.4.0。参数类型 input String / FixedString / Nullable(String) / Nullable(FixedString) / Array(String) / Array(FixedString) / Array(Nullable(String)) / Array(Nullable(FixedString))；phrase const String / const Array(String)；tokenizer const String。返回 UInt8。

示例 `SELECT hasPhrase('the quick brown fox jumps', 'quick brown')`

### notMatch

`notMatch(haystack, pattern) -- haystack !~ pattern`

起始版本 26.8.0。参数类型 haystack String；pattern String。返回 UInt8。

示例 `SELECT notMatch('Hello World', 'Hello.*'), 'Hello World' !~ 'goodbye.*'`

### notMatchCaseInsensitive

`notMatchCaseInsensitive(haystack, pattern) -- haystack !~* pattern`

起始版本 26.8.0。参数类型 haystack String；pattern String。返回 UInt8。

示例 `SELECT notMatchCaseInsensitive('Hello World', 'hello.*'), 'Hello World' !~* 'GOODBYE.*'`

### notSimilarTo

`notSimilarTo(haystack, pattern[, escape_character]) -- haystack NOT SIMILAR TO pattern [ESCAPE 'escape_character']`

起始版本 26.10.0。参数类型 haystack String / FixedString；pattern String；escape_character String。返回 UInt8。

示例 `SELECT notSimilarTo('ClickHouse', 'Cl_ck[0-9]ouse')`

### similarTo

`similarTo(haystack, pattern[, escape_character]) -- haystack SIMILAR TO pattern [ESCAPE 'escape_character']`

起始版本 26.10.0。参数类型 haystack String / FixedString；pattern String；escape_character String。返回 UInt8。

示例 `SELECT similarTo('ClickHouse', 'Cl_ck[hH]ouse')`

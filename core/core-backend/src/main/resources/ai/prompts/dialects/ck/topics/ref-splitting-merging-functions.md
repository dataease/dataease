# splitting-merging-functions · alphaTokens 至 tokensForLikePattern

> 在 ClickHouse 查 splitting-merging-functions 的参数、写法或返回结果时读。

### alphaTokens

`alphaTokens(s[, max_substrings])`

适用于 1.1.0 起。别名 splitByAlpha。返回由 s 中选出的子字符串组成的数组。Array(String)

示例 `SELECT alphaTokens('abca1abc')`

### arrayStringConcat

`arrayStringConcat(arr[, separator])`

别名 array_to_string。返回拼接后的字符串。String

示例 `SELECT arrayStringConcat(['12/05/2021', '12:50:00'], ' ') AS DateString`

### extractAllGroupsVertical

`extractAllGroupsVertical(s, regexp)`

适用于 20.5.0 起。别名 extractAllGroups。返回一个数组的数组，其中每个内层数组包含一次匹配中捕获到的分组。每次匹配会生成一个数组，其元素对应正则表达式中的捕获分组 (分组 1、分组 2 等) 。如果未找到任何匹配，则返回空数组。Array(Array(String))

示例 `SELECT extractAllGroupsVertical(s, '< ([\\w\\-]+): ([^\\r\\n]+)')`

### ngrams

`ngrams(s, N)`

返回一个由 n-gram 组成的数组。Array(String)

示例 `SELECT ngrams('ClickHouse', 3)`

### reverseBySeparator

`reverseBySeparator(string[, separator])`

适用于 26.2.0 起。返回一个字符串，其子串按原始字符串从右到左的顺序排列，并使用相同的分隔符连接。String

示例 `SELECT reverseBySeparator('www.google.com')`

### splitByChar

`splitByChar(separator, s[, max_substrings])`

适用于 1.1.0 起。返回一个由所得子字符串组成的数组。Array(String)

示例 `SELECT splitByChar(',', '1,2,3,abcde')`

### splitByNonAlpha

`splitByNonAlpha(s[, max_substrings])`

适用于 21.9.0 起。返回一个由从 s 中选取的子字符串组成的数组。Array(String)

示例 `SELECT splitByNonAlpha('user@domain.com')`

### splitByRegexp

`splitByRegexp(regexp, s[, max_substrings])`

适用于 21.6.0 起。返回由 s 中选定子字符串组成的数组。Array(String)

示例 `SELECT splitByRegexp('\\d+', 'a12bc23de345f')`

### splitByString

`splitByString(separator, s[, max_substrings])`

适用于 1.1.0 起。返回由 s 中选定子字符串组成的数组。Array(String)

示例 `SELECT splitByString(', ', '1, 2 3, 4,5, abcde')`

### splitByWhitespace

`splitByWhitespace(s[, max_substrings])`

适用于 21.9.0 起。返回由 s 中选取的子字符串组成的数组。Array(String)

示例 `SELECT splitByWhitespace(' 1! a, b. ')`

### tokens

`tokens(value) -- 'splitByNonAlpha' tokenizer tokens(value, 'splitByNonAlpha') tokens(value, 'splitByString'[, separators]) tokens(value, 'asciiCJK') tokens(value, 'ngrams'[, n]) tokens(value, 'sparseGrams'[, min_length, max_length[, min_cutoff_length]]) tokens(value, 'array')`

适用于 21.11.0 起。返回由输入字符串生成的 标记 数组。Array

示例 `SELECT tokens('abc def', 'ngrams', 3) AS tokens`

### tokensForLikePattern

`tokensForLikePattern(value[, tokenizer[, tokenizer_specific_arguments...]])`

适用于 26.3.0 起。返回由输入字符串生成的 标记 数组。Array

示例 `SELECT tokensForLikePattern('%test1,test2,test3%') AS tokens`

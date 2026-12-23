# string-search-functions · countMatches 至 locate

> 在 ClickHouse 查 string-search-functions 的参数、写法或返回结果时读。

### countMatches

`countMatches(haystack, pattern)`

适用于 21.1.0 起。返回匹配的数量。UInt64

示例 `SELECT countMatches('hello 123 world 456 test', '[0-9]+')`

### countMatchesCaseInsensitive

`countMatchesCaseInsensitive(haystack, pattern)`

适用于 21.1.0 起。返回匹配到的次数。UInt64

示例 `SELECT countMatchesCaseInsensitive('Hello HELLO world', 'hello')`

### countSubstrings

`countSubstrings(haystack, needle[, start_pos])`

出现的次数。UInt64

示例 `SELECT countSubstrings('aaaa', 'aa')`

### countSubstringsCaseInsensitive

`countSubstringsCaseInsensitive(haystack, needle[, start_pos])`

返回 needle 在 haystack 中出现的次数。UInt64

示例 `SELECT countSubstringsCaseInsensitive('AAAA', 'aa')`

### countSubstringsCaseInsensitiveUTF8

`countSubstringsCaseInsensitiveUTF8(haystack, needle[, start_pos])`

适用于 21.1.0 起。返回 needle 在 haystack 中出现的次数。UInt64

示例 `SELECT countSubstringsCaseInsensitiveUTF8('ложка, кошка, картошка', 'КА')`

### extract

`extract(haystack, pattern)`

适用于 1.1.0 起。返回提取出的片段，类型为字符串。String

示例 `SELECT extract('test@clickhouse.com', '.*@(.*)$')`

### extractAll

`extractAll(haystack, pattern)`

适用于 1.1.0 起。返回提取出的片段数组。Array(String)

示例 `SELECT extractAll('hello 123 world 456', '[0-9]+')`

### extractAllGroupsHorizontal

`extractAllGroupsHorizontal(s, regexp)`

适用于 20.5.0 起。返回一个数组的数组，其中每个内部数组包含某个捕获组在所有匹配结果中的所有捕获内容。第一个内部数组包含第 1 个捕获组的所有捕获内容，第二个内部数组包含第 2 个捕获组的所有捕获内容，依此类推。如果未找到匹配，则返回空数组。Array(Array(String))

示例 `SELECT extractAllGroupsHorizontal(s, '< ([\\w\\-]+): ([^\\r\\n]+)')`

### extractGroups

`extractGroups(s, regexp)`

适用于 20.5.0 起。如果正则表达式匹配，则返回一个数组，其中包含首次匹配中捕获的各组 (从 1 到 N，其中 N 是 regexp 中捕获组的数量) 。如果没有匹配，则返回空数组。Array(String)

示例 `SELECT extractGroups(s, '< ([\\w\\-]+): ([^\\r\\n]+)')`

### hasAllTokens

`hasAllTokens(input, needles)`

适用于 25.10.0 起。别名 hasAllToken。如果所有 needle 都匹配则返回 1，否则返回 0。UInt8

示例 `SELECT count() FROM table WHERE hasAllTokens(msg, 'a\\d()')`

### hasAnyTokens

`hasAnyTokens(input, needles)`

适用于 25.10.0 起。别名 hasAnyToken。如果存在至少一个匹配项,则返回 1,否则返回 0。UInt8

示例 `SELECT count() FROM table WHERE hasAnyTokens(msg, 'a\\d()')`

### hasPhrase

`hasPhrase(input, phrase[, tokenizer])`

适用于 26.4.0 起。别名 matchPhrase。如果找到该短语对应的连续标记序列，则返回 1；否则返回 0。UInt8

示例 `SELECT hasPhrase('the quick brown fox jumps', 'quick brown')`

### hasSubsequence

`hasSubsequence(haystack, needle)`

适用于 23.7.0 起。如果 needle 是 haystack 的子序列，则返回 1，否则返回 0。UInt8

示例 `SELECT hasSubsequence('Hello World', 'HlWrd')`

### hasSubsequenceCaseInsensitive

`hasSubsequenceCaseInsensitive(haystack, needle)`

如果 needle 是 haystack 的子序列，则返回 1，否则返回 0。UInt8

示例 `SELECT hasSubsequenceCaseInsensitive('garbage', 'ARG')`

### hasSubsequenceCaseInsensitiveUTF8

`hasSubsequenceCaseInsensitiveUTF8(haystack, needle)`

如果 needle 是 haystack 的子序列，则返回 1，否则返回 0。UInt8

示例 `SELECT hasSubsequenceCaseInsensitiveUTF8('ClickHouse - столбцовая система управления базами данных', 'СИСТЕМА')`

### hasSubsequenceUTF8

`hasSubsequenceUTF8(haystack, needle)`

适用于 23.7.0 起。如果 needle 是 haystack 的子序列，则返回 1，否则返回 0。UInt8

示例 `SELECT hasSubsequenceUTF8('картошка', 'кошка')`

### hasToken

`hasToken(haystack, token)`

适用于 20.1.0 起。如果找到 token，则返回 1，否则返回 0。UInt8

示例 `SELECT hasToken('clickhouse test', 'test')`

### hasTokenCaseInsensitive

`hasTokenCaseInsensitive(haystack, needle)`

适用于 20.1.0 起。**示例**

### hasTokenCaseInsensitiveOrNull

`hasTokenCaseInsensitiveOrNull(haystack, needle)`

适用于 23.1.0 起。**示例**

### hasTokenOrNull

`hasTokenOrNull(haystack, token)`

适用于 20.1.0 起。如果找到 token 则返回 1，否则返回 0；如果 token 格式不合法则返回 null。Nullable(UInt8)

示例 `SELECT hasTokenOrNull('apple banana cherry', 'ban ana')`

### highlight

`highlight(haystack, needles[, open_tag, close_tag])`

适用于 26.4.0 起。返回将匹配词用指定标签包裹后的输入文本。String

示例 `SELECT highlight('The quick brown fox', ['quick', 'fox'])`

### ilike

`ilike(haystack, pattern[, escape_character]) -- haystack ILIKE pattern [ESCAPE 'escape_character']`

如果字符串匹配 LIKE 模式 (不区分大小写) ，则返回 1，否则返回 0。UInt8

示例 `SELECT ilike('ClickHouse', '%house%')`

### locate

`locate(needle, haystack[, start_pos])`

适用于 18.16.0 起。如果找到子字符串，则返回起始位置 (以字节为单位，从 1 开始计数) ；如果未找到子字符串，则返回 0。UInt64

示例 `SELECT locate('ca', 'abcabc')`

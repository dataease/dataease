# nlp-functions · detectCharset 至 stem

> 在 ClickHouse 查 nlp-functions 的参数、写法或返回结果时读。

### detectCharset

`detectCharset(s)`

返回一个字符串，包含检测到的字符集编码。String

示例 `SELECT detectCharset('Ich bleibe für ein paar Tage.')`

### detectLanguage

`detectLanguage(s)`

适用于 22.2.0 起。返回检测到的语言对应的 2 字母 ISO 代码。其他可能的返回值：un = 未知，无法检测到任何语言；other = 检测到的语言没有 2 字母代码。String

示例 `SELECT detectLanguage('Je pense que je ne parviendrai jamais à parler français comme un natif. Where there\'s a will, there\'s a way.')`

### detectLanguageMixed

`detectLanguageMixed(s)`

返回一个 Map，其键为 2 个字母的 ISO 语言代码，对应的值为在该语言中检测到的文本所占百分比 Map(String, Float32)

示例 `SELECT detectLanguageMixed('二兎を追う者は一兎をも得ず二兎を追う者は一兎をも得ず A vaincre sans peril, on triomphe sans gloire.')`

### detectLanguageUnknown

`detectLanguageUnknown('s')`

返回检测到的语言的 2 个字母的 ISO 代码。其他可能的结果：un = 未知，无法检测出任何语言；other = 检测到的语言没有对应的 2 字母代码。String

示例 `SELECT detectLanguageUnknown('Ich bleibe für ein paar Tage.')`

### detectTonality

`detectTonality(s)`

适用于 22.2.0 起。返回文本中各单词的平均情感值。Float32

### lemmatize

`lemmatize(lang, word)`

适用于 21.9.0 起。返回该单词的词形还原形式 String

示例 `SELECT lemmatize('en', 'wolves')`

### nlp-functions

`synonyms(ext_name, word)`

适用于 21.9.0 起。返回给定单词的同义词数组。Array(String)

示例 `SELECT synonyms('list', 'important')`

### stem

`stem(word, language)`

适用于 21.9.0 起。单词的词干形式 (String) ，或由词干形式组成的数组 (Array(String)) 。String 或 Array(String)

示例 `SELECT stem('blessing', 'en') AS res`

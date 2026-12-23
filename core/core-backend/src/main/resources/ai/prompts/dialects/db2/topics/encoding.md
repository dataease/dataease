# Unicode、字符编码与排序键

> 需要按 Unicode 码点生成字符、全角与半角转换、生成语言排序键或处理转义串时读。

### ASCII

`ASCII(s)`。返回首字符的 ASCII 数值。例如 `ASCII('A')`。

### CHR

`CHR(n)`。返回对应 ASCII 数值的字符。例如 `CHR(65)`。

### NCHR / UNICHR

`NCHR(codepoint)`。在 Unicode 数据库由 UTF-32 码点生成字符。例如 `NCHR(65)`。

### ASCII_STR / ASCIISTR

`ASCII_STR(s)`。将非 ASCII 字符编码为反斜线与 UTF-16 十六进制序列。例如 `ASCII_STR('é')`。

### UNICODE_STR / UNISTR

`UNICODE_STR(s)`。将字符串中的 Unicode 转义解码为字符。例如 `UNICODE_STR('A')`。

### TO_MULTI_BYTE

`TO_MULTI_BYTE(s)`。把有全角对应形式的单字节字符转换为全角字符。例如 `TO_MULTI_BYTE('ABC')`。

### TO_SINGLE_BYTE

`TO_SINGLE_BYTE(s)`。把有半角对应形式的多字节字符转换为半角。例如 `TO_SINGLE_BYTE('ＡＢＣ')`。

### COLLATION_KEY

`COLLATION_KEY(s, collation [, length])`。返回 VARBINARY 排序键。同一排序规则生成的键才可比较。例如 `COLLATION_KEY(label,'CLDR181_LFR')`。

### COLLATION_KEY_BIT

`COLLATION_KEY_BIT(s, collation [, length])`。返回 VARCHAR FOR BIT DATA 表示的排序键。例如 `COLLATION_KEY_BIT(label,'CLDR181_LFR')`。

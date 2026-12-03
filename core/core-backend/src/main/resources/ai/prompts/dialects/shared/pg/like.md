LIKE 匹配整个字符串。`%` 匹配零个或多个字符，`_` 匹配单个字符。用 ESCAPE 指定转义符，`sku LIKE 'DE!_%' ESCAPE '!'` 匹配以 DE 加字面下划线开头的编码。输入为 SQL NULL 时结果为未知，WHERE 会滤掉这一行。

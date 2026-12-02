# GaussDB 目标字符集编码

> 把文本转成指定字符集的字节串时读。

例如 `convert_to_nocase('AB','GBK')` 返回 GBK 编码的 bytea，取十六进制表示可看到 4142。

- `convert_to_nocase(text, text)` → bytea。

# GaussDB 目标字符集编码

> 把文本转成指定字符集的字节串时读。

例如 `convert_to_nocase('AB','GBK')` 返回 GBK 编码的 bytea，取十六进制表示可看到 4142。

- `convert_to_nocase(text, text)` → bytea。

[华为云 GaussDB 集中式 V2.0-8.x · 编码类型转换](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2021.html)

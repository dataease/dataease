bytea 表示字节串。用 decode 把十六进制文本转为字节，例如 `octet_length(decode('03ac','hex'))` 得到 2 个字节。
截取后用 encode 转回展示文本，例如 `encode(substring(decode('001122','hex') from 2 for 1),'hex')` 得到 11。

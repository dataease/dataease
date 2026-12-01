# GaussDB 二进制字符串

> 取 HEX、字节或位，编码二进制值时读。

例如 `get_byte(decode('0f1e','hex'),1)` 从起点 0 计数，读到第二个字节，十进制值为 30。

### btrim

- `btrim(string bytea,bytes bytea)` → bytea。

### get_bit

- `get_bit(string, offset)` → int。

### get_byte

- `get_byte(string, offset)` → int。

### rawcmp

- `rawcmp(raw, raw)` → integer。

### raweq

- `raweq(raw, raw)` → boolean。

### rawge

- `rawge(raw, raw)` → boolean。

### rawgt

- `rawgt(raw, raw)` → boolean。

### rawle

- `rawle(raw, raw)` → boolean。

### rawlike

- `rawlike(raw, raw)` → boolean。

### rawlt

- `rawlt(raw, raw)` → boolean。

### rawne

- `rawne(raw, raw)` → boolean。

### rawnlike

- `rawnlike(raw, raw)` → boolean。

### rawout

- `rawout(bytea)` → cstring。

### rawsend

- `rawsend(raw)` → bytea。

### rawtohex

- `rawtohex(text)` → text。

### set_bit

- `set_bit(string,offset, newvalue)` → bytea。

### set_byte

- `set_byte(string,offset, newvalue)` → bytea。

[华为云 GaussDB 集中式 V2.0-8.x · 二进制字符串函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2011.html)

# pgcrypto · 摘要、随机字节和加密值转换

> 目标库启用了 pgcrypto，需要摘要、随机字节和加密值转换时读。

需要在本数据库启用 pgcrypto 1.3，并可解析扩展所在模式。需要提供该模块的 OpenSSL 构建，具体算法受库与服务配置影响。digest 返回 bytea，展示用 encode。涉及密钥的实参仅来自已授权的数据流，勿把真实机密嵌入查询文本。

例如 `SELECT octet_length(digest('Q2','sha256'))`。结果为32。

## armor

为二进制 PGP 值添加或移除 ASCII armor，或读取其中的名称/值头字段。

- `armor(bytea) → text`
- `armor(bytea, text[], text[]) → text`

例如 `SELECT armor(decode('21a1','hex'))`。

## crypt

按盐指定的密码散列算法处理输入，或产生带算法标识的盐。

- `crypt(text, text) → text`

例如 `SELECT crypt('Q2'::text,'Q2'::text)`。

## dearmor

为二进制 PGP 值添加或移除 ASCII armor，或读取其中的名称/值头字段。

- `dearmor(text) → bytea`

例如 `SELECT dearmor(armor(decode('01ab','hex')))`。

## decrypt

按名称指定对称算法处理 bytea。带 iv 的形式显式指定初始化向量。

- `decrypt(bytea, bytea, text) → bytea`

## decrypt_iv

按名称指定对称算法处理 bytea。带 iv 的形式显式指定初始化向量。

- `decrypt_iv(bytea, bytea, bytea, text) → bytea`

## digest

分别产生无密钥摘要或带密钥消息认证码，算法由文本参数指定，结果为 bytea。

- `digest(bytea, text) → bytea`
- `digest(text, text) → bytea`

例如 `SELECT digest('Q2','sha256')`。

## encrypt

按名称指定对称算法处理 bytea。带 iv 的形式显式指定初始化向量。

- `encrypt(bytea, bytea, text) → bytea`

## encrypt_iv

按名称指定对称算法处理 bytea。带 iv 的形式显式指定初始化向量。

- `encrypt_iv(bytea, bytea, bytea, text) → bytea`

## gen_random_bytes

生成随机字节或随机 v4 UUID。后者在当前版本也有核心实现。

- `gen_random_bytes(integer) → bytea`

例如 `SELECT gen_random_bytes(2)`。

## gen_random_uuid

生成随机字节或随机 v4 UUID。后者在当前版本也有核心实现。

- `gen_random_uuid() → uuid`

例如 `SELECT gen_random_uuid()`。

## gen_salt

按盐指定的密码散列算法处理输入，或产生带算法标识的盐。

- `gen_salt(text) → text`
- `gen_salt(text, integer) → text`

例如 `SELECT gen_salt('bf',4)`。

## hmac

分别产生无密钥摘要或带密钥消息认证码，算法由文本参数指定，结果为 bytea。

- `hmac(bytea, bytea, text) → bytea`
- `hmac(text, text, text) → bytea`

例如 `SELECT hmac('Q2','sample','sha256')`。

## pgp_armor_headers

为二进制 PGP 值添加或移除 ASCII armor，或读取其中的名称/值头字段。

- `pgp_armor_headers(text, OUT key text, OUT value text) → SETOF record`

例如 `SELECT pgp_armor_headers(armor(decode('01ab','hex'),ARRAY['Note'],ARRAY['sample']))`。

## pgp_key_id

使用公开密钥 PGP 格式处理值，或检查密钥/消息中的 key ID。

- `pgp_key_id(bytea) → text`

## pgp_pub_decrypt

使用公开密钥 PGP 格式处理值，或检查密钥/消息中的 key ID。

- `pgp_pub_decrypt(bytea, bytea) → text`
- `pgp_pub_decrypt(bytea, bytea, text) → text`
- `pgp_pub_decrypt(bytea, bytea, text, text) → text`

## pgp_pub_decrypt_bytea

使用公开密钥 PGP 格式处理值，或检查密钥/消息中的 key ID。

- `pgp_pub_decrypt_bytea(bytea, bytea) → bytea`
- `pgp_pub_decrypt_bytea(bytea, bytea, text) → bytea`
- `pgp_pub_decrypt_bytea(bytea, bytea, text, text) → bytea`

## pgp_pub_encrypt

使用公开密钥 PGP 格式处理值，或检查密钥/消息中的 key ID。

- `pgp_pub_encrypt(text, bytea) → bytea`
- `pgp_pub_encrypt(text, bytea, text) → bytea`

## pgp_pub_encrypt_bytea

使用公开密钥 PGP 格式处理值，或检查密钥/消息中的 key ID。

- `pgp_pub_encrypt_bytea(bytea, bytea) → bytea`
- `pgp_pub_encrypt_bytea(bytea, bytea, text) → bytea`

## pgp_sym_decrypt

使用对称 PGP 格式处理文本或 bytea。解密参数必须与已有密文匹配。

- `pgp_sym_decrypt(bytea, text) → text`
- `pgp_sym_decrypt(bytea, text, text) → text`

## pgp_sym_decrypt_bytea

使用对称 PGP 格式处理文本或 bytea。解密参数必须与已有密文匹配。

- `pgp_sym_decrypt_bytea(bytea, text) → bytea`
- `pgp_sym_decrypt_bytea(bytea, text, text) → bytea`

## pgp_sym_encrypt

使用对称 PGP 格式处理文本或 bytea。解密参数必须与已有密文匹配。

- `pgp_sym_encrypt(text, text) → bytea`
- `pgp_sym_encrypt(text, text, text) → bytea`

## pgp_sym_encrypt_bytea

使用对称 PGP 格式处理文本或 bytea。解密参数必须与已有密文匹配。

- `pgp_sym_encrypt_bytea(bytea, text) → bytea`
- `pgp_sym_encrypt_bytea(bytea, text, text) → bytea`

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgcrypto.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pgcrypto)

# pgcrypto · 摘要、随机字节和加密值转换

> 目标库启用了 pgcrypto，需要摘要、随机字节和加密值转换时读。

需要在本数据库启用 pgcrypto 1.3，并可解析扩展所在模式。需要提供该模块的 OpenSSL 构建，具体算法受库与服务配置影响。digest 返回 bytea，展示用 encode。涉及密钥的实参仅来自已授权的数据流，勿把真实机密嵌入查询文本。


示例中的 fixture 是演示字符串。公钥示例的 $1 绑定已授权的二进制 PGP 公钥，$2、$3 在解密时分别绑定配对私钥和私钥口令。ASCII armor 格式先用 dearmor 转为 bytea。

## armor

把 bytea 编为带边界行和校验信息的 ASCII 文本。

- `armor(bytea) → text`
- `armor(bytea, text[], text[]) → text`

例如 `SELECT armor(decode('01ab','hex')) LIKE '%BEGIN PGP MESSAGE%'`，得到 `true`。三参形式的两个数组按位置配对为头名和头值。

## crypt

使用给定盐计算口令散列。

- `crypt(text, text) → text`

例如 `WITH h AS (SELECT crypt('demo',gen_salt('bf')) AS v) SELECT crypt('demo',v)=v FROM h`，得到 `true`。验证时将已有散列作第二参数，重新使用其中的盐和算法。

## dearmor

解析 ASCII armor，返回原始二进制内容。

- `dearmor(text) → bytea`

例如 `SELECT encode(dearmor(armor(decode('01ab','hex'))),'hex')`，得到 `01ab`。

## decrypt

用与加密时相同的二进制密钥、算法和填充解密。

- `decrypt(bytea, bytea, text) → bytea`

例如 `WITH k AS (SELECT gen_random_bytes(32) AS key) SELECT decrypt(encrypt('demo'::bytea,key,'aes'),key,'aes')='demo'::bytea FROM k`，得到 `true`。

## decrypt_iv

第三参数为加密时使用的 IV，第四参数指定算法。

- `decrypt_iv(bytea, bytea, bytea, text) → bytea`

例如 `WITH k AS (SELECT gen_random_bytes(32) AS key, gen_random_bytes(16) AS iv) SELECT decrypt_iv(encrypt_iv('demo'::bytea,key,iv,'aes-cbc'),key,iv,'aes-cbc')='demo'::bytea FROM k`，得到 `true`。

## digest

按算法名计算摘要，返回 bytea。

- `digest(bytea, text) → bytea`
- `digest(text, text) → bytea`

例如 `SELECT octet_length(digest('demo'::text,'sha256')), octet_length(digest(decode('0001','hex'),'sha256'))`。(32,32)，输入可以是文本或原始字节。

## encrypt

按密钥和算法加密 bytea。原始加密函数默认使用零 IV，且不验证消息完整性。

- `encrypt(bytea, bytea, text) → bytea`

例如 `SELECT octet_length(encrypt('demo'::bytea,gen_random_bytes(32),'aes'))`，得到 `16`，短明文填充至一个 AES 分组。

## encrypt_iv

依次传明文、密钥、显式 IV 和算法。AES-CBC 的 IV 是 16 字节。

- `encrypt_iv(bytea, bytea, bytea, text) → bytea`

例如 `SELECT octet_length(encrypt_iv('demo'::bytea,gen_random_bytes(32),gen_random_bytes(16),'aes-cbc'))`，得到 `16`，密文字节随密钥及 IV 变化。

## gen_random_bytes

返回指定数量的随机字节，一次可生成 1 至 1024 字节。

- `gen_random_bytes(integer) → bytea`

例如 `SELECT octet_length(gen_random_bytes(12))`，得到 `12`。

## gen_random_uuid

生成随机 v4 UUID，当前版本也内置同名函数。示例假设扩展安装在 public，其他模式替换为实际扩展模式。

- `gen_random_uuid() → uuid`

例如 `SELECT substr(public.gen_random_uuid()::text,15,1)`，得到 `4`。

## gen_salt

生成适用于 crypt 的盐。bf 算法的轮数参数是成本的以 2 为底的对数。

- `gen_salt(text) → text`
- `gen_salt(text, integer) → text`

例如 `SELECT left(gen_salt('bf',8),7)`，得到 `$2a$08$`。省略第二参数使用算法默认轮数。

## hmac

以消息、密钥与算法名计算消息认证码。

- `hmac(bytea, bytea, text) → bytea`
- `hmac(text, text, text) → bytea`

例如 `SELECT octet_length(hmac('demo','fixture','sha256')), octet_length(hmac(decode('ff','hex'),decode('01','hex'),'sha256'))`。(32,32)，前一组是文本，后一组是 bytea。

## pgp_armor_headers

将 armor 的头字段展开为键值行。

- `pgp_armor_headers(text, OUT key text, OUT value text) → SETOF record`

例如 `SELECT key,value FROM pgp_armor_headers(armor('a'::bytea,ARRAY['Note'],ARRAY['sample']))`。一行 (Note,sample)。

## pgp_key_id

读取二进制 PGP 密钥或消息中的密钥标识。

- `pgp_key_id(bytea) → text`

例如 `SELECT pgp_key_id(pgp_sym_encrypt('demo','fixture'))`，得到 `SYMKEY`。公钥消息通常返回接收者密钥 ID，已隐藏 ID 时为 ANYKEY。

## pgp_pub_decrypt

公钥示例中的 $1 是二进制公钥，$2 是二进制私钥。受保护的私钥还需传第三参数口令。第四参数为解密选项。

- `pgp_pub_decrypt(bytea, bytea) → text`
- `pgp_pub_decrypt(bytea, bytea, text) → text`
- `pgp_pub_decrypt(bytea, bytea, text, text) → text`

例如 `SELECT pgp_pub_decrypt(pgp_pub_encrypt('demo',$1::bytea),$2::bytea,$3::text)`。绑定与公钥配对的私钥及其解锁口令时为 demo。

## pgp_pub_decrypt_bytea

二进制消息解密后返回 bytea。第二参数是配对私钥，可继续传入口令和选项。

- `pgp_pub_decrypt_bytea(bytea, bytea) → bytea`
- `pgp_pub_decrypt_bytea(bytea, bytea, text) → bytea`
- `pgp_pub_decrypt_bytea(bytea, bytea, text, text) → bytea`

例如 `SELECT encode(pgp_pub_decrypt_bytea(pgp_pub_encrypt_bytea(decode('00ff','hex'),$1::bytea),$2::bytea,$3::text),'hex')`，得到 `00ff`，完整保留零字节。

## pgp_pub_encrypt

以接收者的二进制公钥加密文本。可选第三参数指定加密选项。

- `pgp_pub_encrypt(text, bytea) → bytea`
- `pgp_pub_encrypt(text, bytea, text) → bytea`

例如 `SELECT pgp_key_id(pgp_pub_encrypt('demo',$1::bytea,'cipher-algo=aes256')) = pgp_key_id($1::bytea)`。具有单个加密子密钥且未隐藏 ID 的公钥返回 true。

## pgp_pub_encrypt_bytea

对 bytea 原样加密，可含零字节。第二参数是接收者公钥。

- `pgp_pub_encrypt_bytea(bytea, bytea) → bytea`
- `pgp_pub_encrypt_bytea(bytea, bytea, text) → bytea`

例如 `SELECT octet_length(pgp_pub_encrypt_bytea(decode('00ff','hex'),$1::bytea,'cipher-algo=aes256'))>2`，得到 `true`。即使明文相同，消息字节也可能不同。

## pgp_sym_decrypt

传密文和原口令可取回文本。可选第三参数是解密选项。

- `pgp_sym_decrypt(bytea, text) → text`
- `pgp_sym_decrypt(bytea, text, text) → text`

例如 `SELECT pgp_sym_decrypt(pgp_sym_encrypt('demo','fixture'),'fixture')`，得到 `demo`。

## pgp_sym_decrypt_bytea

传密文、原口令和可选解密选项，返回原始字节。

- `pgp_sym_decrypt_bytea(bytea, text) → bytea`
- `pgp_sym_decrypt_bytea(bytea, text, text) → bytea`

例如 `SELECT encode(pgp_sym_decrypt_bytea(pgp_sym_encrypt_bytea(decode('00ff','hex'),'fixture'),'fixture'),'hex')`，得到 `00ff`。

## pgp_sym_encrypt

传文本、口令和可选加密选项，返回二进制 PGP 消息。

- `pgp_sym_encrypt(text, text) → bytea`
- `pgp_sym_encrypt(text, text, text) → bytea`

例如 `SELECT pgp_key_id(pgp_sym_encrypt('demo','fixture','cipher-algo=aes256'))`，得到 `SYMKEY`。

## pgp_sym_encrypt_bytea

对二进制原文使用口令进行 PGP 加密，第三参数可指定算法。

- `pgp_sym_encrypt_bytea(bytea, text) → bytea`
- `pgp_sym_encrypt_bytea(bytea, text, text) → bytea`

例如 `SELECT pgp_key_id(pgp_sym_encrypt_bytea(decode('00ff','hex'),'fixture','cipher-algo=aes256'))`，得到 `SYMKEY`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/pgcrypto.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/pgcrypto)

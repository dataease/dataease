# sslinfo · TLS 会话属性

> 目标库启用了 sslinfo，需要TLS 会话属性时读。

需要在本数据库启用 sslinfo 1.2，并可解析扩展所在模式。仅适合支持 SSL 的服务器构建。没有 TLS 或客户端证书时，相应字段可能为 NULL。

例如 `SELECT ssl_is_used()`。结果为当前连接是否使用 TLS。

## ssl_cipher

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_cipher() → text`

例如 `SELECT ssl_cipher()`。TLS 连接返回协商的密码套件，非 TLS 返回 SQL NULL。

## ssl_client_cert_present

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_client_cert_present() → boolean`

例如 `SELECT ssl_client_cert_present()`。当前连接提供客户端证书时为 true，未提供时为 false。

## ssl_client_dn

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_client_dn() → text`

例如 `SELECT ssl_client_dn()`。有客户端证书时返回主题 DN，否则为 SQL NULL。

## ssl_client_dn_field

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_client_dn_field(text) → text`

例如 `SELECT ssl_client_dn_field('CN')`。返回客户端证书主体的通用名，无客户端证书或无此字段时为 NULL。

## ssl_client_serial

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_client_serial() → numeric`

例如 `SELECT ssl_client_serial()`。有客户端证书时返回序列号，否则为 SQL NULL。

## ssl_extension_info

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_extension_info(OUT name text, OUT value text, OUT critical boolean) → SETOF record`

例如 `SELECT ssl_extension_info() LIMIT 1`。客户端证书每个扩展占一行，无证书时返回零行。

## ssl_is_used

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_is_used() → boolean`

例如 `SELECT ssl_is_used()`。TLS 连接为 true，其他连接为 false。

## ssl_issuer_dn

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_issuer_dn() → text`

例如 `SELECT ssl_issuer_dn()`。有客户端证书时返回签发者 DN，否则为 SQL NULL。

## ssl_issuer_field

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_issuer_field(text) → text`

例如 `SELECT ssl_issuer_field('CN')`。返回客户端证书签发者的通用名，无客户端证书或无此字段时为 NULL。

## ssl_version

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_version() → text`

例如 `SELECT ssl_version()`。TLS 连接返回协商版本，非 TLS 返回 SQL NULL。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/sslinfo.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/sslinfo)

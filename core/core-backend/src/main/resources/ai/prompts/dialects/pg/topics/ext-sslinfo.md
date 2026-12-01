# sslinfo · TLS 会话属性

> 目标库启用了 sslinfo，需要TLS 会话属性时读。

需要在本数据库启用 sslinfo 1.2，并可解析扩展所在模式。仅适合支持 SSL 的服务器构建。没有 TLS 或客户端证书时，相应字段可能为 NULL。

例如 `SELECT ssl_is_used()`。结果为当前连接是否使用 TLS。

## ssl_cipher

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_cipher() → text`

例如 `SELECT ssl_cipher()`。

## ssl_client_cert_present

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_client_cert_present() → boolean`

例如 `SELECT ssl_client_cert_present()`。

## ssl_client_dn

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_client_dn() → text`

例如 `SELECT ssl_client_dn()`。

## ssl_client_dn_field

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_client_dn_field(text) → text`

例如 `SELECT ssl_client_dn_field('Q2'::text)`。

## ssl_client_serial

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_client_serial() → numeric`

例如 `SELECT ssl_client_serial()`。

## ssl_extension_info

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_extension_info(OUT name text, OUT value text, OUT critical boolean) → SETOF record`

例如 `SELECT ssl_extension_info() LIMIT 1`。

## ssl_is_used

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_is_used() → boolean`

例如 `SELECT ssl_is_used()`。

## ssl_issuer_dn

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_issuer_dn() → text`

例如 `SELECT ssl_issuer_dn()`。

## ssl_issuer_field

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_issuer_field(text) → text`

例如 `SELECT ssl_issuer_field('Q2'::text)`。

## ssl_version

读取当前 TLS 算法、版本、证书存在性、主体、序列号、扩展或签发者属性。

- `ssl_version() → text`

例如 `SELECT ssl_version()`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/sslinfo.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/sslinfo)

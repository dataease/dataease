# 摘要、加密、压缩及签名结果

> 对授权业务列计算哈希、验证签名或处理已配置的加密字段时读。

```sql
SELECT DATALENGTH(HASHBYTES('SHA2_256', N'订单')) AS bytes
```

返回 32。加解密依赖已配置并可访问的密钥、证书、加密上下文。只在已授权数据范围解释函数。解密结果为二进制时需按原始类型转换。

## CRYPT_GEN_RANDOM

`CRYPT_GEN_RANDOM ( length [ , seed ] )`

生成指定字节数的二进制随机值。 返回类型 varbinary(8000)。 示例 `CRYPT_GEN_RANDOM(8)`。

## DecryptByAsymKey

`DecryptByAsymKey (Asym_Key_ID , { 'ciphertext' | @ciphertext } [ , 'Asym_Key_Password' ] )`

用已授权的对应密钥、证书或口令解释密文。返回明文二进制，失败或上下文缺失可得 NULL。 返回类型 varbinary。

## DecryptByCert

`DecryptByCert ( certificate_ID , { 'ciphertext' | @ciphertext } [ , { 'cert_password' | @cert_password } ] )`

用已授权的对应密钥、证书或口令解释密文。返回明文二进制，失败或上下文缺失可得 NULL。 返回类型 varbinary。

## DECRYPTBYKEY

`DECRYPTBYKEY ( { 'ciphertext' | @ciphertext } [ , add_authenticator , { authenticator | @authenticator } ] )`

用已授权的对应密钥、证书或口令解释密文。返回明文二进制，失败或上下文缺失可得 NULL。 返回类型 varbinary。

## DECRYPTBYKEYAUTOASYMKEY

`DECRYPTBYKEYAUTOASYMKEY ( akey_ID , akey_password , { 'ciphertext' | @ciphertext } [ , { add_authenticator | @add_authenticator } [ , { authenticator | @authenticator } ] ] )`

用已授权的对应密钥、证书或口令解释密文。返回明文二进制，失败或上下文缺失可得 NULL。 返回类型 varbinary。

## DECRYPTBYKEYAUTOCERT

`DECRYPTBYKEYAUTOCERT ( cert_ID , cert_password , { 'ciphertext' | @ciphertext } [ , { add_authenticator | @add_authenticator } [ , { authenticator | @authenticator } ] ] )`

用已授权的对应密钥、证书或口令解释密文。返回明文二进制，失败或上下文缺失可得 NULL。 返回类型 varbinary。

## DecryptByPassPhrase

`DecryptByPassPhrase ( { 'passphrase' | @passphrase } , { 'ciphertext' | @ciphertext } [ , { add_authenticator | @add_authenticator } , { authenticator | @authenticator } ] )`

用已授权的对应密钥、证书或口令解释密文。返回明文二进制，失败或上下文缺失可得 NULL。 返回类型 varbinary。

## EncryptByAsymKey

`EncryptByAsymKey ( Asym_Key_ID , { 'plaintext' | @plaintext } )`

使用给定密钥、证书或口令对输入值加密，返回二进制密文。 返回类型 varbinary。

## EncryptByCert

`EncryptByCert ( certificate_ID , { 'cleartext' | @cleartext } )`

使用给定密钥、证书或口令对输入值加密，返回二进制密文。 返回类型 varbinary。

## EncryptByKey

`EncryptByKey ( key_GUID , { 'cleartext' | @cleartext } [, { add_authenticator | @add_authenticator } , { authenticator | @authenticator } ] )`

使用给定密钥、证书或口令对输入值加密，返回二进制密文。 返回类型 varbinary。

## EncryptByPassPhrase

`EncryptByPassPhrase ( { 'passphrase' | @passphrase } , { 'cleartext' | @cleartext } [ , { add_authenticator | @add_authenticator } , { authenticator | @authenticator } ] )`

使用给定密钥、证书或口令对输入值加密，返回二进制密文。 返回类型 varbinary。

## HASHBYTES

`HASHBYTES ( '<algorithm>', { @input | 'input' } ) <algorithm>::= MD2 | MD4 | MD5 | SHA | SHA1 | SHA2_256 | SHA2_512`

对二进制或文本计算指定算法的二进制摘要。SHA2_256、SHA2_512 分别输出 32、64 字节。 返回类型 varbinary。 示例 `HASHBYTES('SHA2_256', N'order-12')`。

## SignByAsymKey

`SignByAsymKey( Asym_Key_ID , @plaintext [ , 'password' ] )`

使用现有非对称密钥或证书计算签名或验证给定值的签名。 返回类型 varbinary。

## SignByCert

`SignByCert ( certificate_ID , @cleartext [ , 'password' ] )`

使用现有非对称密钥或证书计算签名或验证给定值的签名。 返回类型 varbinary。

## VerifySignedByAsymKey

`VerifySignedByAsymKey( Asym_Key_ID , clear_text , signature )`

使用现有非对称密钥或证书计算签名或验证给定值的签名。 返回类型 int。

## VerifySignedByCert

`VerifySignedByCert( Cert_ID , signed_data , signature )`

使用现有非对称密钥或证书计算签名或验证给定值的签名。 返回类型 int。

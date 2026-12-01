# 数值、位运算与二进制变换 · ROUND 至 HASH

> 四舍五入、取符号、求摘要或加解密时读。ROUND、SECURE_RAND、SIGN、ENCRYPT、DECRYPT、HASH。

## ROUND

`ROUND(numeric [, digitsInt])`

按小数位数四舍五入，零位取整，负位取到十位或更高位。计算字段可用 ROUND([金额], 0)。

示例 `ROUND(25.51,0)`。本例返回 `NUMERIC`，`26`。

## SECURE_RAND

`SECURE_RAND(int)`

生成指定字节数的随机二进制串。

示例 `SECURE_RAND(3)`。本例返回 `BINARY VARYING`，3 个随机字节。

## SIGN

`SIGN( { numeric | interval } )`

负数返回 −1，零返回 0，正数返回 1。也接受区间。

示例 `SIGN(-4)`。本例返回 `INTEGER`，`-1`。

## ENCRYPT

`ENCRYPT(algorithmString, keyBytes, dataBytes)`

按指定算法和密钥将二进制值加密，结果包含填充。

示例 `ENCRYPT('AES',X'0102',X'0405')`。本例返回 `BINARY VARYING`，`X'5EDB8D22D53ED194B7E4B209902F0133'`。

## DECRYPT

`DECRYPT(algorithmString, keyBytes, dataBytes)`

用相同算法和密钥还原密文块，原数据长度需由调用方维护。

示例 `DECRYPT('AES',X'0102',ENCRYPT('AES',X'0102',X'0405'))`。本例返回 `BINARY VARYING`，`X'04050000000000000000000000000000'`。

## HASH

`HASH(algorithmString, expression [, iterationInt])`

为表达式求摘要，可指定迭代次数。结果为原始字节。

示例 `HASH('SHA-256','a')`。本例返回 `BINARY VARYING`，`X'CA978112CA1BBDCAFAC231B39A23DC4DA786EFF8147C4E72B9807785AFEE48BB'`。

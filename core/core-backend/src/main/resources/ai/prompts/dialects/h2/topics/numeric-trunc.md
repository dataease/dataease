# 数值、位运算与二进制变换 · TRUNC 至 ROUNDMAGIC

> 截断数值或压缩解压字节时读。TRUNC、COMPRESS、EXPAND、ZERO、ROUNDMAGIC。

## TRUNC

`{ TRUNC | TRUNCATE } ( { {numeric [, digitsInt] } | { timestamp | timestampWithTimeZone | date | timestampString } } )`

丢弃精度以外的数位，向零截断。日期时间重载将日内时间截到午夜。

示例 `TRUNC(8.973,2)`。本例返回 `NUMERIC`，`8.97`。

## COMPRESS

`COMPRESS(dataBytes [, algorithmString])`

使用指定或默认算法压缩二进制串，带有供 EXPAND 识别的头部。

示例 `COMPRESS(X'AA010203')`。本例返回 `BINARY VARYING`，`X'0004AA010203'`。

## EXPAND

`EXPAND(bytes)`

解压 COMPRESS 生成的二进制值。

示例 `EXPAND(COMPRESS(X'AA010203'))`。本例返回 `BINARY VARYING`，`X'AA010203'`。

## ZERO

`ZERO()`

返回整数零。

示例 `ZERO()`。本例返回 `INTEGER`，`0`。

## ROUNDMAGIC

`ROUNDMAGIC(number)`

消除小量二进制浮点舍入噪声，输出近似值。

示例 `ROUNDMAGIC(3.0000000000000004)`。本例返回 `DOUBLE PRECISION`，`3.0`。

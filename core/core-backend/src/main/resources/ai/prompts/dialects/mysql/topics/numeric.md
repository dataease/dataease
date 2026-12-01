# 取整、幂、对数、三角与进制

> 计算金额舍入、角度、对数、随机数、进制或校验和时读。

下列数值调用可放在 SELECT 后。精确数与浮点数的结果类型和舍入可能不同。金额先 CAST 为 DECIMAL。超出数学定义域通常为 NULL，溢出可以报错。

- `ABS(x)` 绝对值，`SIGN(x)` 返回 −1/0/1。如 −3 得 3 和 −1。`CEIL(x)`、`CEILING(x)` 向上取整，
  `FLOOR(x)` 向下取整，−1.2 分别得 −1、−2。
- `ROUND(x[,d])` 按 d 位小数舍入，省略为 0。精确数半值向远离零方向舍入，近似数依赖平台库。`TRUNCATE(x,d)` 向零截断，
  同样支持负 d。`ROUND(17.65,1)` 得 17.7，`TRUNCATE(17.65,1)` 得 17.6。`MOD(n,m)`
  是带被除数符号的余数，如 MOD(-7,3) 得 −1。
- `POW(x,y)`、`POWER(x,y)` 求幂，`SQRT(x)` 平方根，`EXP(x)` 为 e 的 x 次方。用 `POWER(3,2)`、
  `SQRT(9)` 得 9 和 3。`LN(x)`、`LOG(x)` 为自然对数。`LOG(base,x)` 自选底，`LOG2(x)`、
  `LOG10(x)` 以 2、10 为底。`LOG(2,8)` 得 3。底须为正且不等于 1，真数为正。
- `PI()` 返回近似圆周率，`RADIANS(deg)` 转为弧度，`DEGREES(rad)` 转为角度。`COS(x)`、`SIN(x)`、
  `TAN(x)`、`COT(x)` 接收弧度并返回数值，如 COS(0)=1、SIN(0)=0。`ACOS(x)`、`ASIN(x)` 接收 [−1,1]
  内实数，以弧度返回反函数。`ATAN(x)` 求反正切，`ATAN(y,x)` 与 `ATAN2(y,x)` 综合两坐标象限，
  `DEGREES(ATAN2(1,0))` 约 90。
- `RAND([integer_seed])` 返回 [0,1) 近似数。种子常量可复现序列，行次序影响分配。随机抽样示例
  `WHERE RAND() < 0.05`。`CRC32(s)` 对字节串给出 32 位无符号校验值，用于检测变化。
  `CONV(n,from_base,to_base)` 将整数或数字串转成目标进制文本，基数绝对值 2 到 36，负目标基数表示有符号换算。
  `CONV('1F',16,10)` 返回文本 '31'。

MySQL 8.0.46 · 2026-12-01。
[mathematical-functions](https://dev.mysql.com/doc/refman/8.0/en/mathematical-functions.html)
[arithmetic-functions](https://dev.mysql.com/doc/refman/8.0/en/arithmetic-functions.html)
[precision-math-rounding](https://dev.mysql.com/doc/refman/8.0/en/precision-math-rounding.html)

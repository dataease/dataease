# 取整、幂、对数、三角与进制

> 计算金额舍入、角度、对数、随机数、进制或校验和时读。

近似数的 ROUND 使用平台数学库。Linux 上的 MySQL 8.0.46 对精确数 `ROUND(2.5)` 得 3，对近似数 `ROUND(25E-1)` 得 2。

{{shared:mysql/numeric}}

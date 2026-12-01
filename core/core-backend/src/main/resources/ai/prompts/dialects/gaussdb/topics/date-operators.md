# GaussDB 日期、时刻和时间间隔运算

> 按天偏移、求两个时刻之差、对时间间隔乘除时读。

操作数类型决定结果。两个时间戳相减得到间隔，对时间戳加间隔仍得到时间戳。DATE 与天数或另一个 DATE 运算时要结合兼容模式核对类型。

例如 `TIMESTAMP '2025-03-02 07:00' - TIMESTAMP '2025-03-01 06:00'` 相差 25 小时。`INTERVAL '2 hours' / 2::double precision` 得 1 小时。

手册列出的组合包括 `date + integer`、`date + interval`、`date + time`、`interval + interval`、`timestamp + interval`、`time + interval`、`date - date`、`date - integer`、`date - interval`、`time - time`、`time - interval`、`timestamp - interval`、`interval - interval`、`timestamp - timestamp`、`integer * interval`、`double precision * interval`、`interval / double precision`。

[时间日期操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2015.html)

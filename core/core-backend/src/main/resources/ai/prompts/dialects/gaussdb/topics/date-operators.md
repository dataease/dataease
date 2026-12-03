# GaussDB 日期、时刻和时间间隔运算

> 做时间相减、按天偏移日期或对时间间隔乘除时读。

{{shared:pg/interval}}

DATE 与天数或另一个 DATE 运算时要结合兼容模式核对类型。

手册列出的组合包括 `date + integer`、`date + interval`、`date + time`、`interval + interval`、`timestamp + interval`、`time + interval`、`date - date`、`date - integer`、`date - interval`、`time - time`、`time - interval`、`timestamp - interval`、`interval - interval`、`timestamp - timestamp`、`integer * interval`、`double precision * interval`、`interval / double precision`。

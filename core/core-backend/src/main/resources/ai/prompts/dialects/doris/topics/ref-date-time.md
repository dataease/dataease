# date time · DATE | Date Time 至 TIME

> 在 Apache Doris 3.x 查询 date time 的参数、写法或返回值时读。

### DATE | Date Time

DATE类型 日期类型，目前的取值范围是['0000-01-01', '9999-12-31'], 默认的打印形式是'yyyy-MM-dd'

### DATETIME

`DATETIME([precision])`

存储日期和时分秒，可指定 0 至 6 位小数秒。

### TIME

TIME 类型 时间类型，可以作为查询结果出现，暂时不支持建表存储。表示范围为 `[-838:59:59, 838:59:59]`。 当前 Doris 中，TIME 作为计算结果的正确性是有保证的（如 `timediff` 等函数），但不推荐手动 CAST 产生 TIME 类型。 TIME 类型不会在常量折叠中进行计算。

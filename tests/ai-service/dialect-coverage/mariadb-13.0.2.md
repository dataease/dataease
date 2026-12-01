# MariaDB 13.0.2 直连参考

DataEase 单源类型为 `mariadb`。SQL 编辑器和计算字段助手共用独立的 MariaDB 目录。MySQL 8.0 手册中的函数不能直接作为本引擎的能力清单。运行时使用原生查询语法，计算字段应用仍经过现有字段绑定、表达式和预览校验。

[逐项对照](mariadb.tsv)记录 2026-12-01 从实际发行版的 `mysql.help_topic`、`information_schema.SQL_FUNCTIONS`、13.0.2 原生构造器及厂商函数索引取得的条目。每行包含条目、专题 ID 或适用边界、具体来源，同名条目可能出现在多个来源。HELP 的类型与同名函数按各自章节登记，版本扩展和别名另列。引擎管理、写入、锁、文件和改变连接状态的操作不用于生成分析查询。

| 实库样例 | MariaDB 13.0.2 返回 |
| --- | --- |
| 两个年份的一月与一个十一月，按 `DATE_FORMAT(order_date,'%Y-%m')` 汇总 | 2024-01 为 10，2025-01 为 25，2025-11 为 7 |
| `SUM(amount) OVER (ORDER BY id ROWS UNBOUNDED PRECEDING)`，按唯一 ID 取第二页 | 订单 3、4 的累计额分别为 35、42 |
| 对四行分别调用 `MONTH(order_date)` | 1、1、1、11 |
| 提取 JSON 标量、缺失路径及 `ABS(-7)` | 杭州、NULL、7 |
| 两个二维向量的欧氏距离、格式化 1024 字节、字符长度及空值回退 | 1、1.00 KiB、1、12 |

使用临时 MariaDB 13.0.2 实例在默认 SQL 模式（含 STRICT_TRANS_TABLES）、系统时区执行上述合成样本。可选组件、Oracle 模式和各服务器配置的适用性见对应条目。

[MariaDB Functions & Operators](https://mariadb.com/docs/server/reference/sql-functions/function-and-operator-reference) · [MariaDB 13.0.2 函数注册表](https://github.com/MariaDB/server/blob/mariadb-13.0.2/sql/item_create.cc)

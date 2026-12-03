# 桌面 MySQL 兼容模式的只读差异

> 移植 MySQL 写法，遇到 0x、CHAR 补空格、布尔比较、JSON 键值对、分页或时区差异时读。

桌面 H2 2.2.220 执行 H2 查询。MySQL 模式提供有限的兼容行为。查函数时以当前 H2 目录的签名为准。

- `SELECT 0x2A` 得到一个字节的 VARBINARY。整数 42 可写十进制。CHAR(5) 中的短文本在此模式无尾部补空格，`CHAR_LENGTH(CAST('ab' AS CHAR(5)))` 得到 2。YEAR 类型映射到 SMALLINT。
- `SELECT 1=TRUE` 得到 TRUE。表达式使用显式布尔条件能保留清晰的空值语义。H2 的 GREATEST/LEAST 忽略 NULL，例如 `GREATEST(5,NULL)` 得到 5。
- `JSON_OBJECT('item',4)` 接受逗号分隔的键与值，得到 `{"item":4}`。标准写法 `JSON_OBJECT(KEY 'item' VALUE 4)` 也可使用。
- GROUP BY 1 可指向首个投影项。使用 OFFSET/FETCH 或 `ORDER BY id LIMIT 2 OFFSET 2` 取第 3、4 行，排序键应稳定且唯一。WITH TIES 需按业务排序键保留并列。
- `CURRENT_TIMESTAMP` 保留偏移，LOCALTIMESTAMP 是本地日期时间。UNIX_TIMESTAMP 和 FROM_UNIXTIME 见兼容模式函数。若需要毫秒精度或支持 2038 年之后的时刻，可用 DATEADD 配合显式 UTC 起点。
- 原生 GEOMETRY 支持 WKT/WKB 值、比较包围盒及 ENVELOPE 聚合。客户端按 JTS 对象读写时还需要兼容的 JTS 依赖。依扩展注册的其他空间函数按现场元数据核验。

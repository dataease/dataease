# MySQL 组的字符长度、编码与文本检索

2026-12-03 核对。表中是直连产品在 SQL 编辑器和计算字段抽屉实际使用的专题 ID。检索列提供可直接输入目录的词；同一行的词分别检索。下列 21 项均不依赖年月模板。跨源画布使用 DE Calcite 的目录。

| 产品 | 专题 ID | 检索词 | 选用结论与依据 |
| --- | --- | --- | --- |
| MySQL | `string-length` | 字符长度、字符数、CHARACTER_LENGTH、OCTET_LENGTH | 继续选用共享正文，补充业务词。两对字符与字节函数别名、位数及 NULL 传播与 TiDB 一致。 |
| MySQL | `binary-xml` | XPath | 独立。含 XPath、8.0.30 起的 AES 密钥派生参数和 zlib 条件。 |
| MySQL | `text-encoding` | Base64 | 独立。排序权重的 flags、8.0.23 起的弃用条件与 TiDB 不同。 |
| MySQL | `text-search` | 全文检索 | 独立。正则使用 ICU，全文排名取决于 FULLTEXT 索引及分词器。 |
| MySQL | `text-transform` | 拼接文本 | 独立。与 TiDB 部分签名相同；TiDB 正文另有 TRANSLATE。 |
| TiDB | `string-length` | 字符长度、字符数、CHARACTER_LENGTH、OCTET_LENGTH | 继续选用共享正文，检索条件随之修订。8.5.8 资料与 8.5.3 实测覆盖共享示例。 |
| TiDB | `hashes-compression` | UNCOMPRESSED_LENGTH | 独立。包括 SM3、AES 的 IV 参数以及已注册但未实现的兼容名称。 |
| TiDB | `pattern-search` | ILIKE | 独立。区分 ILIKE、RE2、自建 8.5 和云端全文检索的条件。 |
| TiDB | `text-encoding` | Base64 | 独立。WEIGHT_STRING 只列该版本确认的参数，使用实例排序规则。 |
| TiDB | `text-transform` | TRANSLATE | 独立。TRANSLATE 支持逐字符替换和删除，MySQL 对照篇未提供这个函数。 |
| MariaDB | `ref-encryption-functions` | 加密解密、AES_DECRYPT | 修订后独立。列出 11.2 起 AES 的 IV 与模式参数，区分默认 DECODE 与 Oracle 模式的条件比较，注明 ENCRYPT 的系统依赖。 |
| MariaDB | `ref-string-functions-1` | 字符长度、CHARACTER_LENGTH | 修订后独立。默认模式的 LENGTH 计字节，Oracle 模式计字符。两种模式均可用 OCTET_LENGTH 取字节数。 |
| MariaDB | `ref-string-functions-2` | 截取子串、SUBSTR | 修订后独立。补全 SUBSTR 与 SUBSTRING 的签名关系，保留 TO_CHAR、TRIM_ORACLE 等产品内容。 |
| StarRocks | `ref-binary-functions` | 二进制编码、to_binary | 补检索条件，独立。`to_binary`、`from_binary` 在 VARBINARY 与 Hex、Base64、UTF-8 文本间转换。 |
| StarRocks | `ref-crytographic-functions` | 加密解密、AES_DECRYPT | 补检索条件，保留原 ID。3.5 基线的 AES、MD5SUM_NUMERIC 以及 Base64 的二进制与文本返回类型需单列。 |
| StarRocks | `ref-hash-functions` | 哈希值、xx_hash3_128 | 补检索条件，独立。三个哈希函数分别返回 INT、LARGEINT 或 BIGINT。 |
| StarRocks | `ref-like-predicate-functions` | 模式匹配、regexp_extract_all | 补检索条件，独立。正则提取可返回字符串或数组，单值提取无匹配返回空串。 |
| StarRocks | `ref-string-functions-1` | 字符长度、character_length | 补检索条件，独立。CHAR_LENGTH 按 UTF-8 字符计数，LENGTH 按字节计数；本篇还含 ngram_search。 |
| StarRocks | `ref-string-functions-2` | 截取子串、str_to_map | 补检索条件，独立。含返回 MAP 的拆分函数、URL 提取及子串。 |
| StarRocks | `ref-string-type` | 字符串类型、VARBINARY | 补检索条件，独立。存储长度以字节为单位，BINARY 是 VARBINARY 的别名。 |
| MongoDB Connector for BI | `ref-string-functions` | 字符长度、CHARACTER_LENGTH | 修订后独立。BSON 字符串使用 UTF-8，只按 mongosqld 的 SQL 清单及字段映射选用函数。该清单列出 LENGTH 与两个字符计数名，未列共享篇的 BIT_LENGTH、OCTET_LENGTH。 |

## 版本与复核

- MySQL 8.0.46、TiDB 8.5.8 资料支持共享篇全部五个单参数函数。MySQL 8.0.46、TiDB 8.5.3 既有实库结果均为 utf8mb4 下“订单”2 个字符、6 个字节，“月”24 位，五个函数输入 NULL 均返回 NULL。两库已知及未知版本都使用该篇。其余同名篇按各自产品的签名、版本和部署差异保留。[MySQL 逐项依据](mysql-8.0.46.md) · [TiDB 逐项依据](tidb-8.5.8.md)
- MariaDB 13.0.2、utf8mb4 实测。`CHAR_LENGTH('订单'), CHARACTER_LENGTH('订单'), LENGTH('订单'), LENGTHB('订单'), OCTET_LENGTH('订单'), BIT_LENGTH('月')` 在默认模式为 2、2、6、6、6、24，在 Oracle 模式为 2、2、2、6、6、24。两种模式的六个 NULL 入参均返回 NULL。实测另覆盖四参数 AES 往返、两种模式的 DECODE 与 SUBSTR。[长度与模式](https://mariadb.com/docs/server/reference/sql-functions/string-functions/octet_length) · [AES_DECRYPT 版本](https://mariadb.com/docs/server/reference/sql-functions/secondary-functions/encryption-hashing-and-compression-functions/aes_decrypt) · [DECODE 模式](https://mariadb.com/docs/server/reference/sql-functions/secondary-functions/encryption-hashing-and-compression-functions/decode) · [ENCRYPT 的运行条件](https://mariadb.com/docs/server/reference/sql-functions/secondary-functions/encryption-hashing-and-compression-functions/encrypt)
- StarRocks 采用 3.5 固定手册的七篇；MongoDB 采用 Connector for BI 2.2 所列 SQL 能力。两个产品本次核对专题检索和全文读取。部署中查询 mongosqld 的版本需看连接器产品标识，协议兼容号和后端 MongoDB Server 版本各有含义。[StarRocks 3.5 资料与版本](starrocks-3.5.md) · [MongoDB BI 清单和实测环境](mongo-guide.md) · [BSON 字符串编码](https://www.mongodb.com/docs/manual/reference/bson-types/#string)

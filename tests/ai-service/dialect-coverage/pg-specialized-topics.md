# PostgreSQL、GaussDB 与 KingbaseES 的 JSON/XML、集合和专用类型

本表核对 PostgreSQL 43 篇、GaussDB 22 篇和 KingbaseES 5 篇。各篇保留本地正文。虽然三者都可用 PostgreSQL 写法处理嵌套属性、范围端点或二维点，整篇还包括不同的重载、版本条件及扩展。没有专题依赖年月模板。

例如，PostgreSQL 17.12、KingbaseES V009R001C010 的 PG 与 SQL Server 模式、openGauss 5.0.0 A 模式都能用 `jsonb_extract_path_text(j,'items','0')` 取得文本 blue，但 PostgreSQL 17 的运算符页还包括 JSONPath 匹配，GaussDB 运算符页覆盖厂商列出的输入类型，KingbaseES 同篇又包含行集与 XML 函数。PG 的范围页含 multirange，GaussDB 的范围页仅收录该产品有独立依据的单范围重载。共享任一现有整篇都会改变其他产品已经核对的范围。

单源时，两个编辑器在 KingbaseES 和 GaussDB 上默认尝试 PostgreSQL 表达式。若当前写法失败，先找表达相同结果的其他 PostgreSQL 函数。需要模式专用能力时，再核实实例模式、版本和重载。计算字段不能直接绑定 XPath 数组或 JSON 对象行集，要在数据集 SQL 中先生成可绑定的标量列。

## PostgreSQL 17.12

核心类型、运算符与扩展逐项依据可按 ID 查阅，其中扩展须在目标数据库启用并可由搜索路径解析。[17.12 逐项索引](pg-17.12.tsv) · [官方分类与扩展来源](pg-17.12.md) · [SQL/JSON](https://www.postgresql.org/docs/17/functions-json.html) · [UUID](https://www.postgresql.org/docs/17/functions-uuid.html) · [球面坐标和单位](https://www.postgresql.org/docs/17/earthdistance.html)

| 专题 ID | 检索示例 | 结论 | 整篇归属与核对依据 |
| --- | --- | --- | --- |
| `containment` | 包含运算符 | 修订、独立 | 按两端 SQL 类型分派包含与匹配，涵盖数组、JSONB、全文和可选扩展。 |
| `ext-btree-gist` | 标量 GiST | 独立保留 | btree_gist 1.7 的同类型标量距离，各重载返回数值或 interval。 |
| `ext-cube` | 多维点 | 独立保留 | cube 1.5 按多维盒计算欧氏、曼哈顿与切比雪夫距离。 |
| `ext-earthdistance` | 球面距离 | 修订、独立 | earthdistance 1.2 依赖 cube；立方体接口按纬、经输入，默认米，point 接口按经、纬输入，返回英里。 |
| `ext-hstore-1` | akeys | 独立保留 | hstore 1.8 的文本键值可带 NULL；exist 与 defined 区分键存在和非空值。 |
| `ext-hstore-2` | 文本键值对 | 独立保留 | hstore 的包含及拼接重载；两侧为 hstore，与 JSONB 的路径运算分开。 |
| `ext-intarray` | 整数集合 | 独立保留 | intarray 1.5 要求 integer[] 无 NULL，排序后 uniq 才能消除不相邻的重复值。 |
| `ext-isn-1` | is_valid | 独立保留 | isn 1.2 的 ISBN、ISSN、UPC 等验证、转换与校验位规则。 |
| `ext-isn-2` | 出版物编号 | 独立保留 | isn 多种编号各有自己的比较重载；从键值排序不能推断编号有效性。 |
| `ext-lo` | 大对象 | 独立保留 | lo 1.1 的 lo_oid 只取引用 OID，读取对象另需权限。 |
| `ext-ltree-1` | 层级路径 | 独立保留 | ltree 1.3 有路径、lquery、ltxtquery 及多种数组重载。 |
| `ext-ltree-2` | 层级路径 | 独立保留 | ltree 的路径拼接和模式匹配包含专用 lquery 类型。 |
| `ext-seg` | 有效位 | 独立保留 | seg 1.4 用端点、有效位表示近似测量，与内置范围构造不同。 |
| `ext-uuid-ossp` | 命名空间 | 独立保留 | uuid-ossp 1.1 提供 v1/v3/v4/v5 等生成器和名称空间；核心 UUID 函数另列。 |
| `ext-xml2` | xpath_number | 独立保留 | xml2 1.1 的旧 XPath/XSLT API 另有构建条件；查询映射要求固定授权来源。 |
| `operators-array` | 数组包含 | 修订、独立 | PG 的数组包含不计重复次数，拼接采用 anycompatible 系列重载。 |
| `operators-binarystring` | 字节串 | 独立保留 | bytea 拼接、LIKE 与字节比较。GaussDB 二进制页按截取和字符编码组织。 |
| `operators-bitstring` | 按位异或 | 修订、独立 | bit/varbit 的逻辑运算、比较与移位。GaussDB 位串表侧重七类按位运算。 |
| `operators-geometry-1` | 平面距离 | 修订、独立 | 点、线段和矩形按操作数组合计算交点、距离或交集；避免按球面单位理解。 |
| `operators-geometry-2` | 几何上相同 | 独立保留 | 同形、方位与包含按二维类型选择布尔重载。 |
| `operators-json` | 缺键 | 修订、独立 | 缺键、JSON null 和文本结果要分别判断；路径符号在宿主报错时改用 PostgreSQL 路径函数。 |
| `operators-net` | 网段包含 | 修订、独立 | inet、macaddr 和 macaddr8 各有重载；严格子网与相等前缀的结果不同。 |
| `operators-range` | 范围包含 | 修订、独立 | 包含与相邻接受 range/multirange 组合，多个不连续区间可保留为多范围。 |
| `ref-array-1` | 数组下标 | 修订、独立 | 真实下界可为 0；空数组的维度长度是 NULL，元素总数是 0。 |
| `ref-array-2` | unnest | 独立保留 | unnest 在 FROM 中可并列展开多个数组，短数组补 NULL。 |
| `ref-binarystring-1` | get_byte | 独立保留 | 按字节定位、编码/解码及 SHA-2 二进制结果，不使用字符位置。 |
| `ref-binarystring-2` | sha512 | 独立保留 | sha384/sha512、substring/to_hex 与 bytea 拼接；摘要与普通文本类型不同。 |
| `ref-bitstring` | bit_count | 独立保留 | bit(n) 的位编号与 bytea 的 get_bit 不同；移位后保持位宽。 |
| `ref-cast-3` | XML 文档 | 修订、独立 | 显式区分 XML 文档和内容片段；裸文本 Q2 可以作为内容，不能作为完整文档。 |
| `ref-comparisons` | ANY | 独立保留 | ANY/ALL 与多列行比较受 SQL 三值逻辑影响。 |
| `ref-enum` | enum_range | 独立保留 | enum_first/last/range 按数据库中该枚举的声明顺序取值。 |
| `ref-geometry-1` | area | 独立保留 | 内置二维几何函数以输入对象决定中心、面积、长度或半径。 |
| `ref-geometry-2` | width | 独立保留 | width 与几何谓词按对象重载；专稿含多种方向和相交谓词。 |
| `ref-json-1` | json_populate_record | 修订、独立 | JSON_EXISTS 等 SQL/JSON 查询表达式须核对版本。另含集合转换和记录映射。 |
| `ref-json-2` | json_value | 修订、独立 | PG 17 JSON_VALUE 可显式指定 ON EMPTY；键存在且值为 JSON null 时返回 SQL NULL。 |
| `ref-json-3` | jsonb_path_query_first | 独立保留 | jsonb 路径函数分别返回 JSONB、文本或集合，并含 JSONPath 查询重载。 |
| `ref-json-4` | jsonb_set | 独立保留 | 时区敏感的 JSONPath 变体与 jsonb_set、typeof 等签名共页。 |
| `ref-json-5` | jsonpath | 修订、独立 | 将 SQL 的 IS JSON 条件与路径内部的方法区别；keyvalue() 每个成员产出一个对象。 |
| `ref-net` | masklen | 独立保留 | inet/cidr 的 host、掩码、广播和网络函数，另有 macaddr8 输入。 |
| `ref-range` | 无界 | 独立保留 | PG 17 同页含无界、空范围与多范围操作，连续性约束影响并集和差集。 |
| `ref-uuid` | uuid_extract_version | 修订、独立 | 17.12 的 UUID 提取时间只对 v1 有值，即使 v7 编有时间也返回 NULL。 |
| `ref-xml-1` | xml_is_well_formed | 独立保留 | 依赖 libxml；文档/游标映射的结果、授权及推进游标的限制需分别保留。 |
| `ref-xml-2` | XMLTABLE | 独立保留 | XPath 1.0 函数返回 XML 数组或布尔，XMLTABLE 在 FROM 中产生关系行。 |

## GaussDB 集中式 V2.0-8.x

以商用集中式手册及逐项来源为准。openGauss 5.0.0 A 模式的执行差异单列，商用实例待对应实施票复核。[逐项索引](gaussdb.tsv) · [JSON 函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2032.html) · [XML](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0411.html) · [XMLTYPE](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0412.html) · [商业实库实施票](https://www.tapd.cn/40899682/prong/tasks/view/1140899682001023250)

| 专题 ID | 检索示例 | 结论 | 整篇归属与核对依据 |
| --- | --- | --- | --- |
| `array` | array_append、cardinality | 修订、独立 | 补足 information_schema 数组辅助函数的参数。openGauss 5.0.0 A 缺少 cardinality(integer[])；在该实例先判断数组是否为 SQL NULL，再展开计数并转 integer。NULL、空数组和含 7、NULL 两个元素的数组分别得到 SQL NULL、0、2。 |
| `array-ops` | 数组包含 | 修订、独立 | 按元素检查包含、重叠或拼接；手册列出的重载范围与 PG 17 数组运算目录不同。 |
| `binary` | get_byte | 独立保留 | get_byte 对 bytea 从零计数，get_bit 取位，不与字符串位置混用。 |
| `binary-ops` | octet_length | 独立保留 | octet_length、overlay、substring 按二进制串选返回类型。 |
| `bits` | 按位与 | 独立保留 | 等长位串的逐位布尔运算与移位；同页不含 PG 的整套位串比较重载。 |
| `geo-cast` | circle | 独立保留 | 按点/路径/圆/矩形等输入转换几何对象，返回目标几何类型。 |
| `geo-ops` | 平面距离 | 修订、独立 | 二维坐标的距离、相交、平移，点距以输入坐标单位计。 |
| `geometry` | radius | 修订、独立 | 圆的半径与直径、矩形的高度与宽度分别指定，避免沿错误坐标轴取值。 |
| `json-1` | json_extract_path | 独立保留 | 厂商 JSON 函数含单独的 json_extract 路径语法及 jsonb_extract_path 的分段键签名。 |
| `json-2` | json_remove | 独立保留 | 含 json_remove/replace/set 和顶层存在性函数；其中路径字符串与分段键形态不同。 |
| `json-operators` | 缺键 | 修订、独立 | 补 JSON null 与缺键的结果和可执行 PostgreSQL 路径函数，区分 SQL 标量与抽屉公式。 |
| `macaddr` | macaddr | 独立保留 | trunc(macaddr) 清零后三字节；PG ref-net 的范围更广。 |
| `net-ops` | 网段包含 | 独立保留 | inet 严格子网与包含等号的谓词不同，厂商表的符号集合与 PG 不同。 |
| `network` | masklen | 独立保留 | 分别处理 inet/cidr 格式、网络前缀和地址族。 |
| `range` | 上界 | 独立保留 | 六种二/三参构造器及离散上界规范化；本篇没有 PG 的多范围契约。 |
| `range-ops` | 范围包含 | 修订、独立 | 补右开、闭合、空范围、无界对照，保留集中式手册的单范围重载。 |
| `subscripts` | 数组下标 | 独立保留 | generate_subscripts 可按维度及方向枚举真实下标，包括非 1 起始的数组。 |
| `types-collection` | FLOATVECTOR | 独立保留 | 集合、XML、伪类型与 FLOATVECTOR/BOOLVECTOR 的组合属于集中式产品类型表。 |
| `types-special` | HLL | 独立保留 | 汇集点、网络、位串、HLL、JSONB、范围和对象标识符，包含产品专有类型。 |
| `uuid` | sys_guid | 独立保留 | sys_guid、uuid、uuid_short 各有不同 SQL 返回类型，不能复用 PG 的随机 UUID 页。 |
| `xml` | xpath | 修订、独立 | XMLSERIALIZE 目标类型及厂商表述差异；XPath 与关系展开均区分实测产品。 |
| `xmltype` | existsnode | 修订、独立 | XMLTYPE 的特有重载与 EXTRACTVALUE 的唯一节点、10c/s5 示例条件。 |

## KingbaseES V8 手册与 V009R001C010 实例

手册基线为 V8。实例验证使用 V009R001C010 的 PG 和 SQL Server 模式；V8 Oracle/MySQL 模式的专有重载仍按各自章节核对。[逐项索引](kingbase.tsv) · [函数手册](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html)

| 专题 ID | 检索示例 | 结论 | 整篇归属与核对依据 |
| --- | --- | --- | --- |
| `grammar-types-2` | 范围包含 | 修订、独立 | 构造组合字段、二维几何与范围；补充左闭右开、闭合上界、空区间及无界。 |
| `ref-builtins-1` | 数组下标 | 修订、独立 | 数组的真实下界与 set-returning 读法；CHAR_LENGTH/CHARACTER_LENGTH 返回字符数。 |
| `ref-xml-json-1` | 缺键 | 修订、独立 | JSONB 缺键、JSON null 和键值行集区分；同篇含兼容 XML 函数，先尝试 PG 写法。 |
| `ref-xml-json-2` | XMLEXISTS | 修订、独立 | JSON_EACH_TEXT 产生键值行，XMLEXISTS 返回布尔，可用于过滤。 |
| `ref-xml-json-3` | XMLTABLE | 修订、独立 | XMLTABLE 返回带类型的行集，XPath 返回数组；两种实测模式的数组类型显示不同。 |

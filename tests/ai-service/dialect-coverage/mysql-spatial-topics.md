# MySQL 组的空间距离、向量相似度与近似统计

下表的 19 个产品专题均独立维护，无模板依赖。两种编辑器共用目录；按经纬度、按向量方向查最近邻、估算人数和求 P95 各有不同的输入和结果。运行时使用各产品的专题 ID 和适用条件。

| 产品 | 专题 ID | 整篇处理与检索依据 |
| --- | --- | --- |
| MySQL | `spatial-analysis` | 修订。按“球面距离”查球面米数；ST_Distance 的计算模型取决于 SRS。空间叠加及线插值还受 8.0 小版本限制。 |
| MySQL | `spatial-format` | 保留。可查“坐标轴顺序”。WKT/WKB 构造器可接 SRID 和 axis-order 选项，GeoJSON 转几何还涉及默认 SRID 4326。 |
| MySQL | `spatial-measure` | 保留。可查“面积”。保留地理点的经纬度访问器、SRID 赋值与投影转换的区别及线长单位条件。 |
| MariaDB | `ref-geographic-features` | 修订“空间索引”入口。按数据类型和引擎了解过滤条件；MBR 候选可再按形状判断。 |
| MariaDB | `ref-geojson` | 修订“地理坐标”检索并补充 GeoJSON 点的往返示例。13.0.2 的输入签名为几何 JSON 和可选 option。 |
| MariaDB | `ref-geometry-constructors` | 修订“构造几何”入口和孔位于外环内的多边形示例。保留点、线、面构造及无 ST_ 前缀的别名。 |
| MariaDB | `ref-geometry-properties` | 修订“坐标系”入口。ST_SRID(g) 可读取标识，ST_Distance 在该版本中仍按平面坐标计算。 |
| MariaDB | `ref-geometry-relations` | 修订“球面距离”检索与半径参数。ST_Distance_Sphere 以米返回，ST_Distance 以平面坐标单位返回。 |
| MariaDB | `ref-linestring-properties` | 修订“线长”入口。ST_PointN 从 1 起，附越界、长度和点值例子；保留 GLength 别名。 |
| MariaDB | `ref-mbr` | 保留。“外接矩形”可命中。MBRContains 仅测试包围盒，此产品有 MBREqual 单数拼写。 |
| MariaDB | `ref-point-properties` | 修订“点坐标”入口。X/Y、ST_X/ST_Y 读取点的坐标分量。 |
| MariaDB | `ref-polygon-properties` | 修订“面积”入口并补充带孔多边形面积与平方单位。保留外环、内环及别名。 |
| MariaDB | `ref-wkb` | 修订“几何二进制”入口。几何与字节串往返，保留本产品可选 SRID 和旧别名。 |
| MariaDB | `ref-wkt` | 修订“几何文本”入口并补充 WKT 格式的往返示例。MySQL 的第三个轴顺序选项不适用于这里列出的签名。 |
| TiDB | `vector-distance` | 修订。按“最近邻”读等维 VECTOR 的 L1、L2、余弦距离或负内积；增加异维报错、零向量和 NULL 边界。保留 TiFlash 索引条件。 |
| StarRocks | `ref-other-data-types` | 修订“精确去重”入口。逐值一一映射时，BITMAP 计数精确；HLL 保存可合并的近似基数状态。 |
| StarRocks | `ref-percentile-functions` | 修订“近似分位数”入口。区分 PERCENTILE 输入、合并状态、DOUBLE 估计结果与精确的连续/离散分位数。 |
| StarRocks | `ref-scalar-functions` | 修订“近似去重”入口。HLL_HASH 构造状态，HLL_CARDINALITY 返回 BIGINT 估计，分组时先合并。 |
| StarRocks | `ref-spatial-functions` | 修订。球面距离接受四个经纬度数值，ST_Circle 接受圆心和米制半径。两者参数均区别于接受两个几何对象的空间函数。 |

## 只读实库样本

- MySQL 8.0.46 与 MariaDB 13.0.2 对 SRID 0 的 (0,0)、(3,4) 返回平面距离 5。两者的 ST_Distance_Sphere 对 (0,0)、(0,1) 四舍五入均为 111195 米；指定球半径 1000 米得 17.453 米。相同两点标为 4326 后，MySQL ST_Distance 用显式经纬轴序所得约 110573 米，MariaDB 同名函数返回 1。MySQL 空间轴序与 MariaDB 平面模型均影响业务结果。[MySQL 空间距离](https://dev.mysql.com/doc/refman/8.0/en/spatial-relation-functions-object-shapes.html#function_st-distance) · [MariaDB 球面距离](https://mariadb.com/docs/server/reference/sql-statements/geometry-constructors/geometry-relations/st_distance_sphere)
- 直角三角形 `POLYGON((0 0,4 0,4 4,0 0))` 和点 (1,3) 在两库的 ST_Contains 均为 0，MBRContains 均为 1。MySQL 显式经纬轴序构造的 4326 点 (120,30) 取经纬度得 120、30。MariaDB 中边长 4 的方形减边长 1 的方孔，面积为 15，内环数为 1。点 (2,4) 经 WKB、GeoJSON 分别还原为 POINT(2 4)。[MySQL 8.0.46 来源及版本条件](mysql-8.0.46.tsv) · [MariaDB 13.0.2 函数与别名](mariadb.tsv)
- TiDB v8.5.3 对 [3,4] 和 [0,4] 返回维数 2、L2 距离 3、L1 距离 3、负点积 -16、首向量范数 5、余弦距离 0.2。余弦距离遇零向量返回 NULL，异维 L2 输入报错。资料基线为 8.5.8；本次仅执行普通距离计算，TiFlash 索引计划另验。[TiDB 向量资料与索引条件](tidb-8.5.8.md)
- StarRocks 3.5.21 的四参数 ST_Distance_Sphere 对 (0,0)、(0,1) 返回约 111195 米。以 (0,0) 为圆心、半径 1000 米，包含点 (0.005,0)，不包含点 (0.02,0)。[StarRocks 球面距离及 ST_Circle 的固定版本来源](starrocks.tsv)
- StarRocks 3.5.21 对 1 至 20000 的唯一整数，COUNT(DISTINCT v) 得 20000，通过 HLL_HASH(CAST(v AS VARCHAR)) 构造、合并后的估计为 19834。相同样本的近似 P95 为 19000.5，连续精确 P95 为 19000.05。协议列类型分别证实估算基数为 BIGINT、PERCENTILE_APPROX_RAW 的结果为 DOUBLE。普通整数作为 RAW 首参会被拒，空 PERCENTILE 状态取中位数返回 NaN。[PERCENTILE 状态聚合](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/percentile-functions/percentile_union.md) · [精确与近似聚合的其他入口](mysql-aggregate-topics.md)

## 其他产品与混合专题

- MariaDB 的 `ref-reference-2`（版本扩展主责）补充“向量距离”检索。对正交单位向量，13.0.2 的 VEC_DISTANCE_COSINE 返回 1，对 [1,0] 和零向量返回 0；排序应先过滤零向量。VEC_DISTANCE_EUCLIDEAN 对 [1] 和 [0,1] 返回 NULL。TiDB 的同类问题使用另一组签名，异维输入会报错。[MariaDB 向量条目](mariadb.tsv)
- StarRocks 的 `ref-math-functions-1`（数值函数主责）补充“向量相似度”检索。3.5.21 的 COSINE_SIMILARITY 对同向单位向量返回 1，正交返回 0，查最相似项按降序。TiDB 的 VEC_COSINE_DISTANCE 按升序。TiDB 的近似去重、百分位整数参数和 StarRocks 精确/近似聚合由各自的聚合专题维护。[StarRocks 数值入口](starrocks.tsv) · [聚合专题索引](mysql-aggregate-topics.md)
- MongoDB Connector for BI 2.14.28 没有本组的几何或向量主责专题。DataEase 预览能从合成 SQL 投影读回经度 120、纬度 30；调用 StarRocks 的四参数 ST_Distance_Sphere 返回该标量函数不受支持。实际集合可用的坐标列取决于关系映射。[连接器支持操作](https://www.mongodb.com/docs/bi-connector/current/supported-operations/) · [连接器映射说明](mongo-guide.md)

SQL 与计算字段两个助手在已知及未知版本上下文均可检索并按 ID 读取上述 19 篇和两篇混合专题。受控计算字段提案分别被静态函数校验拒绝的样本为 MySQL ST_Distance、MariaDB ST_Distance_Sphere、TiDB VEC_L2_DISTANCE、StarRocks PERCENTILE_APPROX_RAW。可以在数据集原生 SQL 先算出数值，再绑定结果字段；直接字段引用在四个受控上下文均通过绑定。

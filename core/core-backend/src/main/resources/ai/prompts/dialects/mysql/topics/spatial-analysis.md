# 空间关系、距离、缓冲与叠加

> 判断是否包含或相交、找附近位置、插值、合并几何，或区分真实形状与外包框时读。

两个几何参数应有相同且已定义的 SRS。笛卡尔和地理 SRS 对形状、算法及版本支持不同。有明确计量单位时使用匹配 SRS，SRID 0 没有可转换单位。
NULL、空几何、非法形状和 SRS 不匹配的处理依具体函数而定。

下表各函数都以 `(a,b)` 为参数，返回 1/0（或 NULL）。示例取
`a=ST_GeomFromText('POLYGON((0 0,3 0,3 3,0 0))')`、`b=Point(2,1)`，可用
`SELECT ST_Contains(a,b),MBRContains(a,b)`，两项均为 1。MBR 系列比较轴向最小外包框，同框的几何也可能形状不同。

| 判定含义 | 按真实形状 | 按外包框 |
| --- | --- | --- |
| a 含 b / a 在 b 内 | ST_Contains / ST_Within | MBRContains / MBRWithin |
| 相等 / 分离 | ST_Equals / ST_Disjoint | MBREquals / MBRDisjoint |
| 相交 / 边界接触 | ST_Intersects / ST_Touches | MBRIntersects / MBRTouches |
| 同维部分重叠 | ST_Overlaps | MBROverlaps |
| 内部相交且产生较低维交集等交叉关系 | ST_Crosses | 按形状测试 |
| 包含边界的覆盖 / 被覆盖 | 按形状定义组合判断 | MBRCovers / MBRCoveredBy |

- `ST_Distance(a,b[,unit])` 给出最短距离，`ST_Distance(Point(0,0),Point(3,4))` 为 5。
  `ST_Distance_Sphere(a,b[,radius])` 按球体计算点/多点可用组合的最短距离，返回米，半径参数单位为米。
  `ST_FrechetDistance(a,b[,unit])`、`ST_HausdorffDistance(a,b[,unit])` 自 8.0.23
  起返回离散 Fréchet（线串）/Hausdorff 距离，顶点采样影响结果。
- `ST_Buffer(g,d[,strategy1[,strategy2[,strategy3]]])` 返回距几何 d 的缓冲形状。
  `ST_Buffer_Strategy(name[,points_per_circle])` 生成末端、连接、点样式策略值，例如
  `ST_Buffer(Point(0,0),1,ST_Buffer_Strategy('point_circle',16))` 得笛卡尔点的近似圆面。地理
  SRS 缓冲从 8.0.26 支持点且有参数限制。
- `ST_ConvexHull(g)` 返回凸包。`ST_Difference(a,b)`、`ST_Intersection(a,b)`、
  `ST_SymDifference(a,b)`、`ST_Union(a,b)` 返回差、交、对称差、并的几何值。例如
  ST_Intersection(a,b) 返回上例的 b，ST_Union(a,b) 覆盖二者。地理 SRS 的差/并自 8.0.26 起，交/对称差自
  8.0.27 起。
- `ST_LineInterpolatePoint(line,f)`、`ST_LineInterpolatePoints(line,step)`、
  `ST_PointAtDistance(line,d)` 自 8.0.24 起按长度比例、比例步长或绝对距离在线上取点。取
  `line=LineString(Point(0,0),Point(4,0))`，f=0.5 返回 (2,0)，step=0.5 返回多个采样点，d=1
  返回 (1,0)。需在合法长度或比例范围内。
- `ST_Transform(g,target_srid)` 变换坐标并返回目标 SRS 的几何。8.0.30 增加部分投影支持（含 SRID 3857），
  8.0.32 扩展支持的 SRS。源与目标必须属于可转换组合。`ST_Collect([DISTINCT] g) [OVER (...)]` 在
  8.0.24+ 收集为 Multi* 或 GeometryCollection。如
  `SELECT ST_AsText(ST_Collect(p)) FROM (SELECT Point(0,0) p
  UNION ALL SELECT Point(1,0)) d`
  返回包含两点的集合。

MySQL 8.0.46 · 2026-12-01。
[spatial-relation-functions-mbr](https://dev.mysql.com/doc/refman/8.0/en/spatial-relation-functions-mbr.html)
[spatial-relation-functions-object-shapes](https://dev.mysql.com/doc/refman/8.0/en/spatial-relation-functions-object-shapes.html)
[spatial-operator-functions](https://dev.mysql.com/doc/refman/8.0/en/spatial-operator-functions.html)
[spatial-convenience-functions](https://dev.mysql.com/doc/refman/8.0/en/spatial-convenience-functions.html)
[spatial-aggregate-functions](https://dev.mysql.com/doc/refman/8.0/en/spatial-aggregate-functions.html)

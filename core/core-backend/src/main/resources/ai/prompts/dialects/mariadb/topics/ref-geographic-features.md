# Geographic Features · Geometry Types 至 SPATIAL INDEX

> 在 MariaDB 13.0.2 查 Geographic Features 的参数、写法或返回结果时读。

### Geometry Types

POINT、LINESTRING、POLYGON 及其集合表示不同维度。函数参数须满足对应的几何类型。

### SPATIAL INDEX

索引与存储引擎决定空间过滤所用的访问路径。用 MBRContains 只能检查包围盒；精确几何包含使用 ST_Contains。

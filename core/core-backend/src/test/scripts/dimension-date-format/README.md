# 跨源日期维度格式化回归

对应仪表板明细表日期维度在 PostgreSQL 查询时报 `function TO_CHAR(date, varchar) does not exist` 的问题。修复前 `Dimension2SQLObj` 对 `deExtractType` 为 null 的原始日期列直接生成 `DE_DATE_FORMAT(列, 格式)`，Calcite 对 PostgreSQL 译为 `TO_CHAR(date_col, '...')`，而 PG 没有该重载；修复后跨源或 PostgreSQL 系（pg/kingbase/gaussdb/redshift）的 `date`/`time` 列先通过 `DE_STR_TO_DATE(CONCAT(...))` 转成 TIMESTAMP 再格式化，其他数据源的非跨源行为保持不变。

## 运行

```sh
core/core-backend/src/test/scripts/dimension-date-format/run-dimension-date-format.sh
```

脚本会先安装 SDK、编译 core-backend，然后编译并运行回归夹具：

- 跨源 `date` 维度生成 `DE_CAST_DATE_FORMAT(DE_STR_TO_DATE(CONCAT(...)))`，PostgreSQL 方言包含 `TO_TIMESTAMP(concat(...))`；
- 跨源 `timestamp` 维度仍直接 `TO_CHAR(timestamp_col, ...)`；
- 非跨源 `date` 维度保持原 `DE_DATE_FORMAT` 表达式。

## 边界与未覆盖

- 夹具使用项目实际 Calcite-DE 做 PostgreSQL 方言反解析，不连接真实 PostgreSQL。
- 不覆盖 `y_Q` 等特殊日期样式、计算字段或填报场景；正式验收需在真实 PostgreSQL 数据源的仪表板明细表中核对报错字段。

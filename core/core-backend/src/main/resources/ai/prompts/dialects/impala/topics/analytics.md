# Impala NDV 近似基数与精确去重

> 近似基数、独立用户数、核对重复值或选择 NDV 的精度时读。

`NDV(user_id)` 基于 HyperLogLog 估计每组非 NULL 值的种数，返回 BIGINT。`NDV(user_id, 4)` 的可选 scale 是 1 到 10 的常量整数，精度为 scale + 8。省略时精度为 10。提高 scale 会增加用于估计的内存。估算不保证与精确值相同。

`SELECT COUNT(*), COUNT(x), COUNT(DISTINCT x), NDV(x) FROM (VALUES (1 AS x), (1), (2), (CAST(NULL AS INT))) AS t`。前三列分别为 4、3、2，最后一列是近似值。需要对账且要求精确去重时检查 APPX_COUNT_DISTINCT 选项处于关闭状态。跨批次合并去重状态可查 DataSketches 专题。

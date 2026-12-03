分组求中位数时，连续分位数可插值，离散分位数选已有的输入值。对 10、20、NULL，
`PERCENTILE_CONT(0.5) WITHIN GROUP (ORDER BY amount)` 得到 15，
`PERCENTILE_DISC(0.5) WITHIN GROUP (ORDER BY amount)` 得到 10。

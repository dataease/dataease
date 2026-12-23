WHERE 在分组前筛选输入行，GROUP BY 形成分组，HAVING 在分组后筛选。
例如 `GROUP BY GROUPING SETS ((shop, channel), (shop), ())` 同时得到门店渠道明细、门店小计和总计。
`ROLLUP(shop, channel)` 按顺序逐层去掉右侧键，产生相同分组。`CUBE(shop, channel)` 枚举所有组合，还产生渠道小计。需要稳定输出顺序时另写 ORDER BY。

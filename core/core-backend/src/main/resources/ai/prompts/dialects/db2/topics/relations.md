# 关系查询、联接、临时结果与历史版本

> 需要选择可用表、保留未匹配行、关联子查询、随机抽样、查看系统时间或业务时间历史数据时读。

### SELECT、FROM、WHERE 与子查询

SELECT DISTINCT 去除结果行重复，缺省 ALL。把明细条件放在 WHERE，分组后的阈值放在 HAVING。标量子查询必须只投影一列且至多一行；零行产生 NULL，多行会报错。相关子查询按外层键求值。只有最外层的 ORDER BY 规定交付顺序。

### JOIN 与 LATERAL

INNER JOIN 只保留匹配，LEFT、RIGHT 或 FULL OUTER JOIN 为未匹配侧补 NULL，CROSS JOIN 作笛卡尔积。LEFT JOIN 中希望保留无订单客户时，把订单日期条件放在 ON。需要右侧派生表引用左边的列时可在 FROM 中使用 LATERAL (SELECT ...) AS x。TABLE(function(args)) AS t 读取已授权、确认只读的表函数；有些用户定义表函数允许产生副作用，先核对声明。

### FOR SYSTEM_TIME、FOR BUSINESS_TIME、TABLESAMPLE

系统版本表用 `FROM orders FOR SYSTEM_TIME AS OF TIMESTAMP('2024-02-01-00.00.00') AS o` 查看某一时点。应用期表用 FOR BUSINESS_TIME AS OF，区间查询可写 FROM a TO b 或 BETWEEN a AND b，其结束时点处理不同。普通表未声明相应期间时不能使用这些子句。

TABLESAMPLE BERNOULLI(p) 按行采样，SYSTEM(p) 由引擎采样，p 以百分数表示；REPEATABLE(seed) 用于在数据与访问条件一致时重复一次样本。类型化表或视图可用 ONLY(t) 排除其子表行，用 OUTER(t) 访问类型层次的额外列。外部文件表、写入结果表以及管理分析不属于业务只读连接的来源。

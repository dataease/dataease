# 隔离级别、并发结果与行数优化

> 需要解释现有查询中的 FOR READ ONLY、OPTIMIZE FOR、WITH UR、跳过锁定行或稳定读取条件时读。

### 读取与优化

FOR READ ONLY 标明只读游标。OPTIMIZE FOR n ROWS 是获取前 n 行时的优化偏好，结果行数由 FETCH FIRST n ROWS ONLY 控制。没有业务指定的一致性要求时沿用数据源的隔离设置。

### 隔离与锁

WITH UR 允许读未提交数据，汇总可能随后变化。WITH CS 按游标稳定性读。WITH RS、WITH RR 提供更强的稳定性，Db2 11.5 的列组织表仅支持 UR 和 CS。WAIT FOR OUTCOME 要求在适用的 CS/RS 环境等待更新事务结果。SKIP LOCKED DATA 可跳过锁住的行，可能漏计；USE AND KEEP ... LOCKS、FOR UPDATE 等显式锁或可更新游标选项不用于普通只读报表。

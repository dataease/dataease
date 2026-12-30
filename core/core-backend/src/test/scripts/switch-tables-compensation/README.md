# 多表批量换表失败补偿回归

对应 `DatasourceSyncManage.switchTables` 在多表换表时“A 成功、B 失败”导致 A 旧表被提前 DROP、补偿后 A 表丢失的问题。修复前 H2 的 `switchSteps` 每张表最后一步立即 `DROP` 保存旧数据的 `tmp_` 表，且回滚后仍盲目按 inverse 改名；修复后：

- `switchSteps` 不再包含不可逆的 `DROP`，旧表数据在全部切换提交前只暂存在 `tmp_` 表中；
- 切换全部成功后，才延迟清理 `tmp_` 旧表；
- 方言声明 `transactionalDdl()`，区分 DDL 是否随事务回滚：回滚成功后不重复补偿；
- 补偿失败立即停止，不再继续盲目改名。

## 运行

```sh
core/core-backend/src/test/scripts/switch-tables-compensation/run-switch-tables-compensation.sh
```

脚本会先安装 SDK、编译 core-backend，然后用 H2 内存库编译并运行回归夹具：

- A 切换成功、B 因同名 `B_tmp` 故障失败：断言 A 旧数据（100）仍在、`tmp_A` 新数据（200）仍在、B 原表未动。
- 清除故障后重试成功：断言 A/B 均为新数据，`tmp_A`/`tmp_B` 等旧表被延迟清理。
- A 自身第二步失败（`tmp_A` 缺失）：断言 A 已执行的改名被逆序补偿回原状态，重试成功。

## 边界与未覆盖

- 使用 H2 2.2.220 内存库验证 H2 的 DDL 隐式提交与补偿路径；不连接真实 MySQL/PostgreSQL/Oracle/SQL Server/DM/StarRocks。
- PostgreSQL/SQL Server 的 `transactionalDdl()` 回滚后跳过补偿的行为基于其事务性 DDL 语义，尚未在真实库独立验证。
- `dropTables` 纯删除表的失败补偿不在本夹具范围内。

# Excel 追加分批写入事务回归

对应 Excel 追加“同一张表 1,000 行分批写入”的事务边界问题。修复前每批使用独立连接自动提交，后批失败会留下前半批数据，重试产生重复；修复后同一张表的所有批次在一个事务中提交，任一批失败整体回滚。

## 运行

```sh
core/core-backend/src/test/scripts/excel-append-transaction/run-excel-append-transaction.sh
```

脚本会先安装 SDK、编译 core-backend，然后用 H2 内存库编译并运行回归夹具：

- 第一批 1,000 行正常，第二批因主键重复失败，断言表中为 0 行（第一批已回滚）。
- 修正数据后重试 1,500 行成功，断言表中恰好 1,500 行（无重复）。

## 边界与未覆盖

- 使用 H2 内存库（`MODE=MySQL`）验证 JDBC 事务边界；不连接真实 MySQL/MariaDB 或业务库。
- 只覆盖 `DatasourceSyncManage.writeRowsInTransaction` 这一批写方法；完整 `appendUploadedExcel` 编排、通知、任务日志和 XPack 填报链路不在本夹具内。
- 如需在真实数据库复验，可给 Java 入口传 `-Dappend.tx.jdbc.url=...`，但默认 H2 已覆盖本问题的事务与重试行为。

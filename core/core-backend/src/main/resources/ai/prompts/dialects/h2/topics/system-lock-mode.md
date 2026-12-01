# 空值、数组、会话或元数据 · LOCK_MODE 至 NULLIF

> 排查零除数、锁等待或区分运维函数时读。LOCK_MODE、LOCK_TIMEOUT、MEMORY_FREE、MEMORY_USED、NEXTVAL、NULLIF。

## LOCK_MODE

`LOCK_MODE()`

读取库当前的锁模式值，作诊断用。

示例 `LOCK_MODE()`。本例返回 `INTEGER`，当前设置。

## LOCK_TIMEOUT

`LOCK_TIMEOUT()`

读取会话等待锁的超时毫秒数。

示例 `LOCK_TIMEOUT()`。本例返回 `INTEGER`，当前毫秒数。

## MEMORY_FREE

`MEMORY_FREE()`

仅管理员能获得可用内存的 KiB 值，调用会主动触发垃圾回收。 返回当前可用 KiB，类型 BIGINT。 条件示例 `MEMORY_FREE()`。

## MEMORY_USED

`MEMORY_USED()`

仅管理员能获得已使用内存的 KiB 值，调用会主动触发垃圾回收。 返回当前已用 KiB，类型 BIGINT。 条件示例 `MEMORY_USED()`。

## NEXTVAL

分配新序列值并推进序列状态。 此项仅用于辨认边界，助手查询使用授权的业务列。

## NULLIF

`NULLIF(aValue, bValue)`

两值相等返回 NULL，否则返回左参。用 price / NULLIF(qty,0) 处理零除数。

示例 `NULLIF(0,0)`。本例返回 `INTEGER`，`NULL`。

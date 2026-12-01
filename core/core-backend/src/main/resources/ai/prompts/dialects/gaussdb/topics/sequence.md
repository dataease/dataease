# GaussDB 序列当前值

> 读取已有会话的序列值、查询序列属性时读。

在已取得序列值的同一会话中，`currval('orders_seq'::regclass)` 读取当前值。序列或会话状态不存在时会报错。

### currval

- `currval(regclass)` → numeric。

### gs_get_sequence_last_value

- `gs_get_sequence_last_value(sequence_oid oid, OUT cache_value int16, OUT last_value int16)` → int16、int16。

### gs_get_sequence_parameters

- `gs_get_sequence_parameters(sequence_oid)` → int16、int16、int16、int16、Boolean。

### last_insert_id

- `last_insert_id()` → int16。

### lastval

- `lastval()` → numeric。

### pg_sequence_last_value

- `pg_sequence_last_value(sequence_oid oid, OUT cache_value int16, OUT last_value int16)` → int16，int16。

[华为云 GaussDB 集中式 V2.0-8.x · SEQUENCE函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0370.html)

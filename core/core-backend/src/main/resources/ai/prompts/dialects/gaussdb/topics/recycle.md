# GaussDB 回收站对象

> 判断对象是否仍在回收站时读。

例如可在元数据列中调用 `gs_is_recycle_object(classid, objid, objname)`，三个值必须标识同一对象，结果为布尔值。

- `gs_is_recycle_object(classid, objid, objname)` → Boolean。

[华为云 GaussDB 集中式 V2.0-8.x · 回收站对象函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2061.html)

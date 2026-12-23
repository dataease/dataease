# GaussDB 层次递归函数

> 返回父子路径及根节点值时读。

例如在组织树的层次查询里，`SYS_CONNECT_BY_PATH(label,'/')` 生成各级名称组成的路径。

### connect_by_root

- `connect_by_root(col)` 在每层返回所在树的根节点列。

### sys_connect_by_path

- `sys_connect_by_path(col, separator)` → text。在层次查询中把根到当前节点路径串联。分隔符应与节点值的显示要求一致。

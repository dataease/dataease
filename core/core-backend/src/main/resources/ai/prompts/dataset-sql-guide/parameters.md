## 由仪表板传入筛选值

由仪表板传入账户时，将已核对的列放在比较符左侧，右侧使用作者指定的参数名。需要自行命名时取独立名称，如 account。新建筛选条件时，将完整条件写在一个单行块内。

```sql
SELECT u.account FROM users u
WHERE $DE_PARAM{u.account = $[account]}
```

每个可选条件单独分块。普通运行中，缺少输入的块按真处理。用 OR 连接时，一个缺值块就能让整组条件为真。

固定值直接比较。需要预览默认值时，保留占位符，说明可在「参数设置」中配置类型和默认值。助手预览会使用适用的默认值，返回 parameters_required 时该次查询没有执行。

## 修改已有参数

从 sqlBasis 沿用相关参数名，以便复用已有配置。若草稿已经用旧式仪表板参数，新增参数也沿用该写法，系统变量直接放在比较条件里。

```sql
SELECT u.account FROM users u
WHERE u.account = ${account}
```

## 使用当前身份或自定义系统变量

例如「查询当前登录账户的信息」，用实际存储登录账号的列与账号系统变量比较。如果 systemVariableNames 含有显示名「账号」，可写为

```sql
SELECT u.account FROM users u
WHERE $DE_PARAM{u.account = $f2cde[账号]}
```

其他系统变量也使用 systemVariableNames 中的准确显示名。找不到对应项时，请作者确认编辑器中显示的名称。编辑器负责将显示名映射为运行标识，变量值由 DataEase 在运行时解析。

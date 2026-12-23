# 宿主查询边界、旧加密函数和管理上下文

> 需要判断游标、事件监控、身份标签、序列、旧加密、外部文件或用户自定义函数能否用于业务查询时读。

DataEase 使用当前已授权连接上的只读关系查询。下列名称供识别已有 SQL。执行管理操作、改变连接状态、处理凭据或刻意引发错误的入口不用于生成数据集查询。

### CURSOR_ROWCOUNT

参数是已打开的游标变量，返回累计提取行数；数据集查询没有这样的游标。

### IDENTITY_VAL_LOCAL

读取同一连接最近一次符合条件的单行插入所生成的身份值；连接池业务查询无法借此关联历史订单。

### ENCRYPT / DECRYPT_BIN / DECRYPT_CHAR / GETHINT

这些旧加解密和提示例程已弃用；依赖密文格式或密码上下文，业务查询避免接触密码或提示。

### EVENT_MON_STATE

读取指定事件监视器的状态，用于运维监控。

### RAISE_ERROR

按给定 SQLSTATE 与诊断文本中断语句。

### PARAMETER

仅在由 XQuery 的 db2-fn:sqlquery 调用的 SQL 中表达参数位置。

### SECLABEL

根据策略和组件值构造安全标签；属于数据库访问控制策略。

### SECLABEL_BY_NAME

按名称取得策略中的标签；属于数据库访问控制策略。

### SECLABEL_TO_CHAR

将安全标签转换成文本；属于数据库访问控制策略。

### VERIFY_GROUP_FOR_USER

判断当前用户所属组；属于数据库访问控制策略。

### VERIFY_ROLE_FOR_USER

判断当前用户获得的角色；属于数据库访问控制策略。

### VERIFY_TRUSTED_CONTEXT_ROLE_FOR_USER

检查由可信上下文授予的角色；属于数据库访问控制策略。

### 序列、行更改和以写入结果为表

NEXT VALUE FOR 会推进序列。PREVIOUS VALUE FOR、ROW CHANGE TOKEN/TIMESTAMP、游标状态、触发事件依赖连接或物理表上下文。OLD/NEW/FINAL TABLE 内嵌数据更改即使出现在 SELECT 中也会写入数据库。UPDATE、DELETE、INSERT、MERGE、CALL、DDL、管理例程、外部文件读取及 SELECT INTO 宿主变量都超出普通数据集查询。用户自定义函数及方法须确认定义、权限与副作用；无法判断时选已知只读表达式。

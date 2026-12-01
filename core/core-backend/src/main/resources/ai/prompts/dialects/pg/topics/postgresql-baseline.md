# PostgreSQL 17.12 核心、扩展与使用边界

> 需要判断 pg 版本、执行模式、已启用扩展、权限、函数重载或计算字段适用性时读。

DataEase 的 pg 单源直连按 PostgreSQL 语法执行。对应数据库实测为 17.12，LC_COLLATE / LC_CTYPE 为 en_US.utf8，standard_conforming_strings 为 on。跨源 SQL 节点按自身的 Calcite 执行方言读取相应专题。其他 PostgreSQL 实例先核对主版本、编码、排序规则、TimeZone、search_path 和扩展。

```sql
SELECT current_setting('server_version') AS version,
       current_setting('TimeZone') AS business_clock,
       current_setting('standard_conforming_strings') AS literal_mode
```

`SELECT e.extname, e.extversion, n.nspname FROM pg_extension e JOIN pg_namespace n ON n.oid=e.extnamespace ORDER BY e.extname` 显示当前数据库的扩展及模式。基线应用数据库仅启用 plpgsql 1.0。发行版附录 F 的可选模块、随安装包可用的扩展、第三方扩展各自需要单独判断。此环境另有可安装的第三方 vector，其向量操作需对应的独立规格和已启用的目标库。

函数专题的 SQL 语法给解析器接受的关键字、可选参数、窗口及有序集合形式。目录重载列出实际参数类型及返回类型。OUT 项是输出列。SETOF/TABLE 产生多行。对同名函数先匹配输入类型、参数数量、模式和调用上下文。对于 jsonpath 的谓词及方法，把表达式放入对应路径实参。数据集 SQL 能使用的窗口、子查询、集合返回函数或扩展，并不自动进入计算字段公式库。计算字段需用正式公式清单中已有的函数并绑定画布中的真实字段。

只读分析可以读取已有元组，计算标量、分组与窗口结果。序列分配 nextval/setval，写入型 CTE、SELECT INTO、行锁、advisory lock、配置写入、WAL/备份控制、逻辑复制槽消费、触发器和语言处理器都不属于该入口。只读诊断仍受对象、监控角色和服务配置限制。对已有存储函数、外部关系或接收查询文本的函数，先确认它读取的是已授权关系且没有写入或外部副作用。

PostgreSQL 17.12，2026-12-01 核对。[固定源](https://github.com/postgres/postgres/blob/REL_17_12/doc/src/sgml/func.sgml) · [系统目录](https://www.postgresql.org/docs/17/catalogs.html) · [已安装扩展](https://www.postgresql.org/docs/17/catalog-pg-extension.html)

# sys 库的只读格式化与性能诊断函数

> 已部署 sys 和 Performance Schema，需要解析路径、格式化监测值或查看线程诊断时读。

这些是 `sys` 库的存储函数，需存在对应对象、EXECUTE 以及底层数据可见权限。限定函数名可避免与 8.0.16+ 的无前缀内置函数混淆。

- `sys.extract_schema_from_file_name(path)` 与
  `sys.extract_table_from_file_name(path)` 从已知数据文件名字符串提取库名/表名。
  `sys.format_path(path)` 把已知服务器目录前缀改成可读的变量标记。例如对合成路径
  '/var/lib/mysql/demo/orders.ibd' 前两个函数可提取 demo、orders。这些函数处理传入的字符串。
- `sys.format_bytes(n)`、`sys.format_time(picoseconds)` 返回带单位的可读文本，例如对 4096 字节或
  1000000 皮秒输入。`sys.format_statement(sql_text)` 按 sys 配置整理、必要时截断长 SQL，
  `sys.quote_identifier(name)` 返回正确引用的名称。如 `sys.quote_identifier('sales total')`
  得带反引号的标识符。
- `sys.list_add(csv,item)`、`sys.list_drop(csv,item)` 返回加入或移除元素后的逗号列表，
  `sys.list_add('a,b','c')` 得 'a,b,c'。`sys.sys_get_config(setting,fallback)` 取
  sys_config 中的值，缺失使用后备值。`sys.version_major()`、`sys.version_minor()`、
  `sys.version_patch()` 返回版本三段整数，8.0.46 上分别为 8、0、46。
- `sys.ps_is_account_enabled(host,user)` 检查监测账号规则，
  `sys.ps_is_consumer_enabled(name)` 检查 consumer 是否有效开启，
  `sys.ps_is_instrument_default_enabled(name)`、
  `sys.ps_is_instrument_default_timed(name)` 检查指定 instrument 默认启用/计时策略。返回 YES/NO
  等状态文本，NULL/非法名称的处理因函数而异。例如
  `sys.ps_is_consumer_enabled('thread_instrumentation')`。
- `sys.ps_is_thread_instrumented(connection_id)` 返回该连接是否被监测。
  `sys.ps_thread_id(connection_id)` 将连接号映射到 Performance Schema 线程号，NULL 可以表示当前连接。
  `sys.ps_thread_account(thread_id)` 从线程号取登录账号文本。
  `sys.ps_thread_stack(thread_id,verbose)` 返回按事件层级组织的 JSON 文本，
  `sys.ps_thread_trx_info(thread_id)` 返回事务 JSON 文本。例
  `sys.ps_thread_account(sys.ps_thread_id(CONNECTION_ID()))` 返回当前线程的账号。
  诊断历史取决于已启用的采集项和保留长度。

MySQL 8.0.46 · 2026-12-01。
[sys-schema-functions](https://dev.mysql.com/doc/refman/8.0/en/sys-schema-functions.html)

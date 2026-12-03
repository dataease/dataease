# 会话信息、UUID、网络地址和单位格式化

> 区分登录与授权身份、读 TiDB 产品版本、转 UUID 或 IPv4/IPv6 格式、展示耗时时读。

- `DATABASE()`/SCHEMA() 返回当前数据库名，未选择可为 NULL。`USER()`、SESSION_USER()、SYSTEM_USER() 返回客户端身份；`CURRENT_USER[()]` 为认证身份，CURRENT_ROLE() 为当前角色，CURRENT_RESOURCE_GROUP() 为会话资源组。CONNECTION_ID() 给出当前连接编号，VERSION() 通常同时含协议兼容号和 TiDB 后缀；TIDB_VERSION() 的 Release Version 给出 TiDB 产品版本。确认 TiDB 功能门槛时读取后者，或核对 VERSION() 中明确标注 TiDB 的部分。
- ROW_COUNT()、FOUND_ROWS()、LAST_INSERT_ID() 读取会话前一操作的状态；连接池中不要据此推断数据集的总数或最新记录。LAST_INSERT_ID(expr) 会记录新会话值。DEFAULT(col) 取列定义的默认值。NAME_CONST('name',value) 返回带名常量，给输出列命名可直接使用 AS。
- `IS_IPV4(s)`、IS_IPV6(s) 判断地址文本。INET_ATON(v4_text) 转整数，INET_NTOA(n) 转点分十进制。INET6_ATON(ip_text) 转二进制（IPv4 为 4 字节、IPv6 为 16 字节），INET6_NTOA(binary_ip) 逆转。IS_IPV4_COMPAT(binary_ip) 和 IS_IPV4_MAPPED(binary_ip) 分别判断兼容和映射地址。无效转换可为 NULL。
- UUID() 生成标识文本，每次求值可能不同。IS_UUID(text) 检查格式，UUID_TO_BIN(text[,swap]) 与 BIN_TO_UUID(bytes[,swap]) 往返转换，互转须用相同的时间字段重排标志。UUID_SHORT 在本基线缺少实现。
- FORMAT_BYTES(n) 以 KiB、MiB 等展示字节数；FORMAT_NANO_TIME(n) 用合适的时间单位展示纳秒数，均返回文本。排序保留原数值。

~~~sql
SELECT INET_NTOA(INET_ATON('192.0.2.8')),
       BIN_TO_UUID(UUID_TO_BIN('12345678-1234-1234-1234-123456789abc')),
       FORMAT_BYTES(1048576), FORMAT_NANO_TIME(1000000)
~~~

结果为原地址、原 UUID、'1.00 MiB'、'1.00 ms'。在实例已注册实现上，CHARSET(x)、COLLATION(x) 分别返回字符集和排序规则名，COERCIBILITY(x) 返回比较规则选择优先级的整数；8.5 手册仍将三者列为不支持，跨补丁复用前应对目标实例确认。ICU_VERSION、ROLES_GRAPHML 未列为可用。

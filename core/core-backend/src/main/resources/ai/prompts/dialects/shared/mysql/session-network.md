- `DATABASE()`、`SCHEMA()` 返回当前默认库名，未选库为 NULL。`USER()`、`SESSION_USER()`、`SYSTEM_USER()` 返回客户端身份。
  `CURRENT_USER[()]` 反映认证上下文，`CURRENT_ROLE()` 返回当前角色，`CONNECTION_ID()` 返回当前连接编号。
  `SELECT DATABASE(),CURRENT_USER(),CONNECTION_ID()` 给当前会话一行。
- `ROW_COUNT()`、`FOUND_ROWS()`、`LAST_INSERT_ID()` 依赖连接状态。连接池中不能据此还原数据集总数、最新记录或业务表主键。
  `LAST_INSERT_ID(n)` 会改变连接状态。`DEFAULT(col)` 取列默认值。`NAME_CONST('label',42)` 返回带名常量，查询可直接写 `42 AS label`。
- `INET_ATON(ipv4_text)` ↔ `INET_NTOA(integer)` 在 IPv4 点分十进制文本与无符号数间转换。
  `INET6_ATON(text)` ↔ `INET6_NTOA(bytes)` 支持 IPv4/IPv6 的 4/16 字节表示。
  `IS_IPV4(text)`、`IS_IPV6(text)` 判格式合法性。`IS_IPV4_COMPAT(bytes)` 与
  `IS_IPV4_MAPPED(bytes)` 分别判 IPv4 兼容/映射的 16 字节 IPv6 表示。
  `IS_IPV4_MAPPED(INET6_ATON('::ffff:192.0.2.1'))` 返回 1。无效转换可能返回 NULL。
- `UUID()` 生成 UUID 标识文本，每次求值可能不同。`IS_UUID(s)` 判可接受格式。`UUID_TO_BIN(s[,swap])` 转 16 字节，`BIN_TO_UUID(b[,swap])`
  反向转文本。swap=1 调整基于时间的字段顺序，往返须相同。
  `BIN_TO_UUID(UUID_TO_BIN('aaaaaaaa-bbbb-1ccc-8ddd-eeeeeeeeeeee',1),1)` 还原原字符串。

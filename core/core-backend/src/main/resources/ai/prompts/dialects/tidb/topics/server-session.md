# 会话信息、UUID、网络地址和单位格式化

> 区分登录与授权身份、读 TiDB 产品版本、转 UUID 或 IPv4/IPv6 格式、展示耗时时读。

{{shared:mysql/session-network}}

- CURRENT_RESOURCE_GROUP() 为会话资源组。VERSION() 通常同时含协议兼容号和 TiDB 后缀；TIDB_VERSION() 的 Release Version 给出 TiDB 产品版本。确认 TiDB 功能门槛时读取后者，或核对 VERSION() 中明确标注 TiDB 的部分。
- UUID_SHORT 在本基线缺少实现。
- FORMAT_BYTES(n) 以 KiB、MiB 等展示字节数；FORMAT_NANO_TIME(n) 用合适的时间单位展示纳秒数，均返回文本。排序保留原数值。

~~~sql
SELECT INET_NTOA(INET_ATON('192.0.2.8')),
       BIN_TO_UUID(UUID_TO_BIN('12345678-1234-1234-1234-123456789abc')),
       FORMAT_BYTES(1048576), FORMAT_NANO_TIME(1000000)
~~~

结果为原地址、原 UUID、'1.00 MiB'、'1.00 ms'。在实例已注册实现上，CHARSET(x)、COLLATION(x) 分别返回字符集和排序规则名，COERCIBILITY(x) 返回比较规则选择优先级的整数；8.5 手册仍将三者列为不支持，跨补丁复用前应对目标实例确认。ICU_VERSION、ROLES_GRAPHML 未列为可用。

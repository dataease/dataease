# 可加载函数、审计、加密与管理边界

> 遇到 Enterprise Encryption、审计、查询属性、版本令牌或仅在插件中存在的函数时读。

可加载函数需管理员已安装相应组件、插件或 UDF，并具备其权限。8.0.46 社区版的内置函数索引与此目录分别核对。第三方 UDF
和各库自定义存储函数的输入/副作用以部署定义为准。

- Enterprise Encryption 从 8.0.30 使用组件。`create_digest(digest_type,s)` 返回二进制摘要。例
  `HEX(create_digest('SHA256','sample'))` 给十六进制文本。
  `asymmetric_encrypt(algorithm,s,public_key)` 与
  `asymmetric_decrypt(algorithm,bytes,private_key)` 产生密文/还原明文。
  `asymmetric_sign(algorithm,text,private_key,digest_type)` 产生签名字节，
  `asymmetric_verify(algorithm,text,signature,public_key,digest_type)` 返回是否通过。
  组件使用 RSA，摘要与 OpenSSL 版本有关。可用测试向量的公开列
  `asymmetric_verify('RSA',payload,sig,test_public_key,'SHA256')` 验证记录。旧
  openssl_udf 的 sign/verify 接收摘要，RSA 与 DSA 对摘要类型参数的规则不同。密钥范围、填充方式和新组件有别。
- `create_asymmetric_priv_key(algorithm,key_length)`、
  `create_asymmetric_pub_key(algorithm,private_key)` 返回相应密钥字符串。旧库还提供
  `create_dh_parameters(bits)`、`asymmetric_derive(public_key,private_key)`，分别生成
  DH 参数、派生共享密钥。密钥生成/派生和向结果集返回密钥的调用属专用密钥管理场景，普通业务查询可直接验证已有的公开测试签名。
- query_attributes 组件的 `mysql_query_attribute_string(name)` 取本次语句的协议属性，返回文本或 NULL，
  如 `mysql_query_attribute_string('report_tag')`。企业防火墙的
  `normalize_statement(sql_text)` 返回去值的 SQL 模式文本。Version Tokens 插件的
  `version_tokens_show()` 返回版本令牌配置字符串，需要相应动态权限。Enterprise Audit 的
  `audit_log_read_bookmark()` 返回最新审计位置，`audit_log_read([json_options])` 返回 JSON
  日志事件并在会话中维护阅读位置，只适用于获准的审计任务。示例 `audit_log_read_bookmark()` 可取得后续审计读取的起点。
- 变更审计配置或写日志的函数包括 audit_api_message_emit_udf、audit_log_encryption_password_set、
  audit_log_filter_flush、audit_log_filter_remove_filter、
  audit_log_filter_remove_user、audit_log_filter_set_filter、
  audit_log_filter_set_user、audit_log_rotate。audit_log_encryption_password_get、
  keyring_key_fetch 会读取密钥类材料。keyring_key_length_fetch(id) 和
  keyring_key_type_fetch(id) 分别返回自有密钥的字节长度、类型标识，限相应授权。keyring_key_generate、
  keyring_key_remove、keyring_key_store、keyring_aws_rotate_cmk、
  keyring_aws_rotate_keys、keyring_hashicorp_update_config 修改密钥或配置。
- 防火墙配置和重载缓存使用 firewall_group_delist、firewall_group_enlist、
  mysql_firewall_flush_status、read_firewall_group_allowlist、read_firewall_groups、
  read_firewall_users、read_firewall_whitelist、set_firewall_group_mode、
  set_firewall_mode。重写缓存维护使用 flush_rewrite_rules、load_rewrite_rules。锁服务使用
  service_get_read_locks、service_get_write_locks、service_release_locks。令牌维护和加锁使用
  version_tokens_delete、version_tokens_edit、version_tokens_lock_exclusive、
  version_tokens_lock_shared、version_tokens_set、version_tokens_unlock。
  上述操作不属于返回业务行的分析查询。

MySQL 8.0.46 · 2026-12-01。
[loadable-function-reference](https://dev.mysql.com/doc/refman/8.0/en/loadable-function-reference.html)
[enterprise-encryption-functions](https://dev.mysql.com/doc/refman/8.0/en/enterprise-encryption-functions.html)
[enterprise-encryption-functions-legacy](https://dev.mysql.com/doc/refman/8.0/en/enterprise-encryption-functions-legacy.html)
[audit-log-reference](https://dev.mysql.com/doc/refman/8.0/en/audit-log-reference.html)
[query-attributes](https://dev.mysql.com/doc/refman/8.0/en/query-attributes.html)
[version-tokens-reference](https://dev.mysql.com/doc/refman/8.0/en/version-tokens-reference.html)
[firewall-reference](https://dev.mysql.com/doc/refman/8.0/en/firewall-reference.html)

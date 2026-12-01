# GaussDB 摘要和脱敏

> 处理字段摘要、脱敏、按权限查询数据库信息时读。

例如 `inet_client_addr()` 返回当前客户端地址，实际结果取决于连接方式。读取审计或安全信息还需对应角色权限。

### aes_decrypt

- `aes_decrypt(pass_str, key_str, init_vector)` → text。含 B 兼容限定条件。

### aes_encrypt

- `aes_encrypt(str, key_str, init_vector)` → text。含 B 兼容限定条件。

### alldigitsmasking

- `alldigitsmasking` → text。

### basicemailmasking

- `basicemailmasking` → text。

### creditcardmasking

- `creditcardmasking` → text。

### fullemailmasking

- `fullemailmasking` → text。

### gs_decrypt

- `gs_decrypt(decryptstr, keystr, decrypttype)` → text。

### gs_decrypt_aes128

- `gs_decrypt_aes128(decryptstr,keystr)` → text。

### gs_decrypt_bytea

- `gs_decrypt_bytea(decryptstr, keystr, decrypttype)` → text。

### gs_digest

- `gs_digest(input_string, hash_algorithm)` → text。

### gs_encrypt

- `gs_encrypt(encryptstr,keystr, encrypttype)` → text。

### gs_encrypt_aes128

- `gs_encrypt_aes128(encryptstr,keystr)` → text。

### gs_encrypt_bytea

- `gs_encrypt_bytea(encryptstr, keystr, encrypttype)` → bytea。

### gs_password_deadline

- `gs_password_deadline` → interval。

### gs_password_notifytime

- `gs_password_notifytime()` → int32。

### gs_query_audit

- `gs_query_audit(starttime, endtime, audit_log)` → record。

### inet_client_addr

- `inet_client_addr` → inet。

### inet_server_addr

- `inet_server_addr` → inet。

### login_audit_messages

- `login_audit_messages(BOOLEAN)`

### login_audit_messages_pid

- `login_audit_messages_pid`

### pg_query_audit

- `pg_query_audit(starttime, endtime, audit_log)` → record。

### randommasking

- `randommasking` → text。

### shufflemasking

- `shufflemasking` → text。

[华为云 GaussDB 集中式 V2.0-8.x · 安全函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2047.html)

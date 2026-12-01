# GaussDB 哈希值

> 计算数组、数值、范围或文本的哈希值时读。

例如 `hash_numeric(17::numeric)` 返回哈希值，哈希碰撞决定它不适合替代业务唯一键。

### hash_array

- `hash_array(anyarray)` → integer。

### hash_numeric

- `hash_numeric(numeric)` → integer。

### hash_range

- `hash_range(anyrange)` → integer。

### hashbpchar

- `hashbpchar(character)` → integer。关联设置 behavior_compat_options。

### hashchar

- `hashchar(char)` → integer。关联设置 behavior_compat_options。

### hashenum

- `hashenum(anyenum)` → integer。

### hashfloat4

- `hashfloat4(real)` → integer。

### hashfloat8

- `hashfloat8(double precision)` → integer。

### hashinet

- `hashinet(inet)` → integer。

### hashint1

- `hashint1(tinyint)` → uint32。

### hashint2

- `hashint2(smallint)` → uint32。

### ora_hash

- `ora_hash(expression,[seed])` 关联设置 a_format_dev_version, a_format_version。

[华为云 GaussDB 集中式 V2.0-8.x · HashFunc函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0400.html)

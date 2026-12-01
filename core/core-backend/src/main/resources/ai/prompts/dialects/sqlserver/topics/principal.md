# 用户、身份和权限属性

> 核对当前主体、对象可见性、角色成员或已有证书和密钥的元数据时读。

```sql
SELECT CURRENT_USER AS db_user, ORIGINAL_LOGIN() AS login_name,
       HAS_PERMS_BY_NAME(DB_NAME(), 'DATABASE', 'CONNECT') AS can_connect
```

权限判断用当前会话，不同于资源拥有者或报表访问者。无权限、主体不存在及参数无效可能返回 NULL，具体按函数区分。

## ASYMKEY_ID

`ASYMKEY_ID ( 'Asym_Key_Name' )`

在现有密钥或证书的名称、数值 ID、GUID 及密文标识之间查询。 返回类型 int。

## ASYMKEYPROPERTY

`ASYMKEYPROPERTY (Key_ID , 'algorithm_desc' | 'string_sid' | 'sid')`

按 ID 取非对称密钥、对称密钥或证书的属性。 返回类型 sql_variant。

## CERT_ID

`CERT_ID ( 'cert_name' )`

在现有密钥或证书的名称、数值 ID、GUID 及密文标识之间查询。 返回类型 int。

## CERTENCODED

`CERTENCODED ( cert_id )`

按证书 ID 读取二进制公有证书。 返回类型 varbinary。

## CertProperty

`CertProperty ( Cert_ID , '<PropertyName>' ) <PropertyName> ::= Expiry_Date | Start_Date | Issuer_Name | Cert_Serial_Number | Subject | SID | String_SID`

按 ID 取非对称密钥、对称密钥或证书的属性。 返回类型 sql_variant。

## CURRENT_USER

`CURRENT_USER`

读取当前数据库主体、会话身份或连接最初登录名，执行身份切换会影响其中部分结果。 返回类型 sysname。 示例 `CURRENT_USER`。

## DATABASE_PRINCIPAL_ID

`DATABASE_PRINCIPAL_ID ( 'principal_name' )`

按名称读取数据库主体 ID。省略名称时使用当前主体。 返回类型 int。 示例 `DATABASE_PRINCIPAL_ID(USER_NAME())`。

## HAS_DBACCESS

`HAS_DBACCESS ( 'database_name' )`

检查数据库访问或指定主体对对象的有效权限，NULL 与拒绝值 0 含义不同。 返回类型 int。 示例 `HAS_DBACCESS(DB_NAME())`。

## HAS_PERMS_BY_NAME

`HAS_PERMS_BY_NAME ( securable , securable_class , permission [ , sub-securable ] [ , sub-securable_class ] )`

检查数据库访问或指定主体对对象的有效权限，NULL 与拒绝值 0 含义不同。 返回类型 int。 示例 `HAS_PERMS_BY_NAME(DB_NAME(), 'DATABASE', 'CONNECT')`。

## IS_MEMBER

`IS_MEMBER ( { 'group' | 'role' } )`

检查数据库角色、Windows 组或服务器角色成员关系。 返回类型 int。

## IS_OBJECTSIGNED

`IS_OBJECTSIGNED ( 'OBJECT', @object_id, @class, @thumbprint )`

判断有相应指纹的证书或非对称密钥是否已签署指定模块。 返回类型 int。

## IS_ROLEMEMBER

`IS_ROLEMEMBER ( 'role' [ , 'database_principal' ] )`

检查数据库角色、Windows 组或服务器角色成员关系。 返回类型 int。

## IS_SRVROLEMEMBER

`IS_SRVROLEMEMBER ( 'role' [ , 'login' ] )`

检查数据库角色、Windows 组或服务器角色成员关系。 返回类型 int。

## Key_GUID

`Key_GUID( 'Key_Name' )`

在现有密钥或证书的名称、数值 ID、GUID 及密文标识之间查询。 返回类型 uniqueidentifier。

## Key_ID

`Key_ID ( 'Key_Name' )`

在现有密钥或证书的名称、数值 ID、GUID 及密文标识之间查询。 返回类型 int。

## KEY_NAME

`KEY_NAME ( ciphertext | key_guid )`

在现有密钥或证书的名称、数值 ID、GUID 及密文标识之间查询。 返回类型 varchar(128)。

## LOGINPROPERTY

`LOGINPROPERTY ( 'login_name' , 'property_name' )`

返回指定登录名的一个属性。 返回类型 int。

## ORIGINAL_LOGIN

`ORIGINAL_LOGIN( )`

读取当前数据库主体、会话身份或连接最初登录名，执行身份切换会影响其中部分结果。 返回类型 sysname。 示例 `ORIGINAL_LOGIN()`。

## PERMISSIONS

`PERMISSIONS ( [ objectid [ , 'column' ] ] )`

旧式位图权限查询。检查具名权限可使用 HAS_PERMS_BY_NAME。 返回类型 int。

## SESSION_USER

`SESSION_USER`

读取当前数据库主体、会话身份或连接最初登录名，执行身份切换会影响其中部分结果。 返回类型 nvarchar(128)。 示例 `SESSION_USER`。

## SUSER_ID

`SUSER_ID ( [ 'login' ] )`

查询服务器登录 ID、名称或安全标识符。 返回类型 int。 示例 `SUSER_ID()`。

## SUSER_NAME

`SUSER_NAME ( [ server_user_id ] )`

查询服务器登录 ID、名称或安全标识符。 返回类型 nvarchar(128)。 示例 `SUSER_NAME()`。

## SUSER_SID

`SUSER_SID ( [ 'login' ] [ , Param2 ] )`

查询服务器登录 ID、名称或安全标识符。 返回类型 varbinary(85)。 示例 `SUSER_SID()`。

## SUSER_SNAME

`SUSER_SNAME ( [ server_user_sid ] )`

查询服务器登录 ID、名称或安全标识符。 返回类型 nvarchar(128)。 示例 `SUSER_SNAME()`。

## SYMKEYPROPERTY

`SYMKEYPROPERTY ( Key_ID , 'algorithm_desc' | 'string_sid' | 'sid' )`

按 ID 取非对称密钥、对称密钥或证书的属性。 返回类型 sql_variant。

## SYSTEM_USER

`SYSTEM_USER`

读取当前数据库主体、会话身份或连接最初登录名，执行身份切换会影响其中部分结果。 返回类型 nvarchar(128)。 示例 `SYSTEM_USER`。

## USER_ID

`USER_ID ( [ 'user' ] )`

数据库用户 ID 与名称互查。 返回类型 int。 示例 `USER_ID()`。

## USER_NAME

`USER_NAME ( [ ID ] )`

数据库用户 ID 与名称互查。 返回类型 nvarchar(128)。 示例 `USER_NAME()`。

## USER

`USER`

读取当前数据库主体、会话身份或连接最初登录名，执行身份切换会影响其中部分结果。 返回类型 nvarchar(128)。 示例 `USER`。

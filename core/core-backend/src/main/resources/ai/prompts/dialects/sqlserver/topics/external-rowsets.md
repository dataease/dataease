# 已配置外部行源、链接服务器和批量文件读取

> 解释现有的 OPENQUERY、OPENROWSET 或 OPENDATASOURCE 只读行集连接、来源和前提时读。

OPENQUERY(linked_server, 'SELECT ...') 作为 FROM 中的表源返回远端查询的首个结果集。linked_server 必须已配置，远端使用对应的登录映射和授权。外层筛选未必下推，将可下推的条件放到远端只读 SELECT 中。例如对已配置的报表端点，`SELECT q.amount FROM OPENQUERY([Reports], 'SELECT amount FROM sales.monthly_totals') AS q` 返回该查询的 amount 列。名称、列及映射需由实际授权上下文提供。

OPENROWSET(provider, provider_string, object_or_select) 用选定 OLE DB 提供程序读取行集。OPENDATASOURCE(provider, init_string) 提供四段对象名的第一段。两者均依赖已启用的 Ad Hoc Distributed Queries、已安装提供程序及允许访问的连接配置。常规业务数据集使用已有的授权连接。示例中的链接服务器形式不需要向助手提供任何连接串或凭据。

OPENROWSET(BULK file, SINGLE_BLOB | SINGLE_CLOB | SINGLE_NCLOB) 分别读取为 varbinary(max)、varchar(max) 或 nvarchar(max) 的单行 BulkColumn。解释现有文件型数据集时，要核对文件读取权限、来源、编码和实际版本。格式文件、CODEPAGE 和 DATA_SOURCE 等选项用于已配置的受控文件源。外部提供程序和文件访问需在部署环境单独验证。

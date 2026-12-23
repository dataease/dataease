# 数据类型、字面量、精度和转换

> 选定数值精度、文本长度、Unicode、二进制、时间、类型优先级或排序规则时读。

整数 tinyint、smallint、int、bigint 占 1、2、4、8 字节。bit 表示 0、1 或 NULL。decimal(p,s) 与 numeric 同义，最大精度 38。money、smallmoney 是定点货币。float(n)、real 是近似数，累计金额宜用 decimal。无小数点整数字面量超过 int 上限时可推断为 decimal，必要时显式 CAST。
char(n)、varchar(n) 的 n 按字节，nchar(n)、nvarchar(n) 的 n 按 UTF-16 字节对。补充字符可能占两对。binary、varbinary 存储字节，0x4142 是二进制字面量。varchar(max)、nvarchar(max)、varbinary(max) 适合大值。text、ntext、image 为旧类型，使用相应 max 类型转换后处理。COLLATE 后使用已知的排序规则名。
date、time(p)、datetime2(p)、datetimeoffset(p) 与旧 datetime、smalldatetime 表示不同精度或时区信息。无歧义字面量用 YYYYMMDD，ISO 时间用 T 分隔。rowversion（同义名 timestamp）是数据库递增的 8 字节版本值，不能当作时间。uniqueidentifier 为 16 字节 GUID。xml、sql_variant、hierarchyid、geometry、geography 具有专门操作。
混合类型先按优先级转换。比较 varchar 编号与数字时非法数字会报错。TRY_CONVERT(decimal(12,2), N'12.50') 得 12.50，TRY_CONVERT(int,N'x') 得 NULL，明确禁止的类型转换仍会报错。日期格式样式 112 输出 yyyymmdd，23 输出 yyyy-mm-dd，126 用 ISO 8601。

旧式类型同义名包括 character/char、character varying/varchar、binary varying/varbinary、dec/decimal、double precision/float、integer/int、national character/nchar、national character varying/nvarchar、national text/ntext。

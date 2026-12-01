# GaussDB XMLTYPE

> 按 XMLTYPE 处理节点、文本或结构转换时读。

例如 `createxml('<sale>8</sale>'::varchar2)` 用单个文本参数创建 XMLTYPE 值。

### createxml

- `createxml(varchar2 [,varchar2 ,numeric ,numeric])` → xmltype。
- `createxml(clob [,varchar2 ,numeric ,numeric])` → xmltype。
- `createxml(blob, numeric [,varchar2 ,numeric ,numeric])` → xmltype。

### existsnode

- `existsnode(xmltype, varchar2[, varchar2])` → numeric。

### extractvalue

- `extractvalue(xmltype | xml, varchar2[, varchar2])` → varchar2。关联设置 a_format_dev_version, a_format_version。

### extractxml

- `extractxml(xmltype, varchar2[, varchar2])` → xmltype。

### getblobval

- `getblobval(xmltype, numeric)` → blob。

### getclobval

- `getclobval(xmltype)` → clob。

### getnamespace

- `getnamespace(xmltype)` → varchar2。

### getnumberval

- `getnumberval(xmltype)` → numeric。

### getrootelement

- `getrootelement(xmltype)` → varchar2。

### getstringval

- `getstringval(xmltype)` → varchar2。

### isfragment

- `isfragment(xmltype)` → numeric。

### xmlsequence

- `xmlsequence(xmltype)`

### xmltype

- `xmltype(varchar2 [,varchar2,numeric ,numeric])` → xmltype。
- `xmltype(clob [,varchar2 ,numeric ,numeric])` → xmltype。
- `xmltype(blob, numeric [,varchar2 ,numeric ,numeric])` → xmltype。

[华为云 GaussDB 集中式 V2.0-8.x · XMLTYPE类型函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0412.html)

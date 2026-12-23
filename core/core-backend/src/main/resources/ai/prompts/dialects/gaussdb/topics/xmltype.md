# GaussDB XMLTYPE

> 按 XMLTYPE 处理节点、文本或结构转换时读。

处理普通 XML 的路径提取先用 PostgreSQL 的 xpath、xpath_exists 和 XMLSERIALIZE。
若原生 PostgreSQL 写法及其等价式无法满足 XMLTYPE 专有接口需要，再核实当前版本、兼容模式及函数条件。
计算字段要用原生节点结果时，可在数据集 SQL 中先把它转为标量列。

例如 `createxml('<sale>8</sale>'::varchar2)` 用单个文本参数创建 XMLTYPE 值。

### createxml

- `createxml(varchar2 [,varchar2 ,numeric ,numeric])` → xmltype。
- `createxml(clob [,varchar2 ,numeric ,numeric])` → xmltype。
- `createxml(blob, numeric [,varchar2 ,numeric ,numeric])` → xmltype。

### existsnode

- `existsnode(xmltype, varchar2[, varchar2])` → numeric。

### extractvalue

- `extractvalue(xmltype | xml, varchar2[, varchar2])` → varchar2。
  要求 XPath 1.0 的节点值唯一，可取元素的单个文本子节点或属性值。
  集中式手册示例的 a_format_version 为 10c、a_format_dev_version 为 s5。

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

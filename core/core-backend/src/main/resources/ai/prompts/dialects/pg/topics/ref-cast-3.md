# 类型转换与范围构造 · xml

> 将文本解析成 XML 文档或 XML 内容片段时读。

服务器需带 libxml。显式指定输入边界可避免依赖 xmloption：`XMLPARSE(DOCUMENT '<item/>')` 为完整文档，
`XMLPARSE(CONTENT 'Q2')` 为合法内容片段，后者的 IS DOCUMENT 为假。

## xml

按目标类型转换可兼容的输入。重载按源类型和目标修饰符选择。

目录重载（参数 → 返回）

- `xml(text) → xml`

例如 `SELECT CAST('<item/>' AS xml)`。

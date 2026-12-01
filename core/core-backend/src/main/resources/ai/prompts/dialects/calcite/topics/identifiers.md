# 引用表名与列名

> 使用物理名称、大小写或限定表名时读。

DataEase 的 Calcite 使用 JAVA 词法规则。需要引用表名或列名时，使用反引号，例如 `` `column_name` ``。

保留字、空格或特殊字符用反引号保护。对路径逐段引用，例如 ``SELECT t.`order` FROM `sales`.`orders` AS t``。
限定用点号，成员名使用元数据中的真实名称。宿主设置 caseSensitive=false，按大小写不敏感解析；反引号不会授予其他 schema
或列的访问权限。

来源为 DataEase CalciteProvider 的连接属性和
[Calcite 1.35.0 标识符](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#identifiers)
。宿主版本 1.35.40-de，核对日期 2026-12-01。

# 字符编码、进制、列表查找与格式化

> 处理 ASCII、十六进制、Base64、位集合、排序权重或数字显示格式时读。

{{shared:mysql/text-encoding}}

- `WEIGHT_STRING(s [AS CHAR(n)|BINARY(n)])` 产生排序比较用二进制权重。例如
  `HEX(WEIGHT_STRING(_utf8mb4'A' COLLATE utf8mb4_bin))` 可观察该规则的字节表示。结果依赖当前排序规则，适合观察比较权重。

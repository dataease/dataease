用 `xpath(xpath, xml [, nsarray])` 取匹配节点组成的 XML 数组，可显式绑定命名空间。
例如 `xpath('/sales/item', XMLPARSE(DOCUMENT '<sales><item>8</item></sales>'))` 匹配一个节点。匹配两个节点时数组第一维长度为 2，没有匹配时得到空数组。只判断是否存在匹配可用 `xpath_exists(xpath, xml [, nsarray])`，返回布尔值。

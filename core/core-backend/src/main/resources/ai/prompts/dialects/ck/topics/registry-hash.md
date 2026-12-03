# 注册表 Hash · xxHash64Spark 至 yandexConsistentHash

> 在 ClickHouse 26.11 查 注册表 Hash 的参数、写法或返回结果时读。

### xxHash64Spark

`xxHash64Spark(arg)`

起始版本 26.7.0。参数类型 arg String。返回 Int64。

示例 `SELECT xxHash64Spark('ABC')`

### yandexConsistentHash

`yandexConsistentHash(input, n)`

等价名称 kostikConsistentHash。起始版本 22.6.0。参数类型 input UInt64；n UInt16。返回 UInt16。

示例 `SELECT kostikConsistentHash(16045690984833335023, 2)`

# Impala 数组展开、MAP 与 STRUCT 路径

> 数组展开时需要区分笛卡尔积与按位置配对、取 MAP 的键值或 STRUCT 字段时读。

`ARRAY<T>` 中的元素有相同类型，`MAP<K,V>` 的键为标量且值可以嵌套，`STRUCT<name:T,...>` 以字段名选取。`SELECT o.id, a.pos, a.item FROM orders o, o.items a` 返回数组位置（从 0 开始）与值。元素是结构体时引用其字段。`SELECT m.key, m.value FROM orders o, o.properties m` 遍历键值。`SELECT o.address.city FROM orders o` 读取嵌套结构字段。列式文件及执行模式需支持该复杂类型。

两个独立集合引用会在同一父行内做笛卡尔积。数组 [1,2,3] 和 [10,11] 分别展开，共得到 6 行。按位置配对用 `SELECT a.item, b.item FROM orders o, UNNEST(o.left_arr, o.right_arr) AS (a, b)`。按三个位置输出 (1,10)、(2,11)、(3,NULL)。也可写 `SELECT UNNEST(o.left_arr), UNNEST(o.right_arr) FROM orders o`。FROM 中的多个待配对数组放进同一个 UNNEST，别名与数组逐个对应。

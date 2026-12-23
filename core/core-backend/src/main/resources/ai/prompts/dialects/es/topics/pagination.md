# Elasticsearch SQL 8.17 排序与分页

> 需要取第二页、按唯一键稳定排序、理解分页限制时读。

给定订单号 1、2、3、4，返回订单 3、4。order_id 必须构成唯一、稳定的顺序。 此例以上一页最后一个唯一键 2 作为下一页起点。

```sql
SELECT order_id, amount FROM "orders"
WHERE order_id > 2 ORDER BY order_id LIMIT 2
```

LIMIT 限定整条 SQL 最多返回的行数。REST 请求的 fetch_size 控制每批大小，在该总上限内按响应的 cursor 续取，直到服务端不再返回 cursor。当前 DataEase ES Provider 读取首次返回的 rows，编辑器未暴露 REST cursor。用上例的唯一排序键继续分页。没有普通 OFFSET 子句和跨索引关系 JOIN；仅当底层类型及映射兼容时才能用索引模式统查。多值与嵌套字段受 SQL 接口限制。

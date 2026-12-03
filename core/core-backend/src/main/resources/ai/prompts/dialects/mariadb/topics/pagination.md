# MariaDB 排序与分页

> 按唯一键取第二页、区分 LIMIT 的行数和偏移量，或用 OFFSET、FETCH 保留并列行时读。

{{shared:mysql/pagination}}

{{shared:mysql/keyset}}

MariaDB 10.6 起，`ORDER BY order_id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY` 也能取得订单 3、4。
需要保留末位并列时才用 WITH TIES，并按决定并列的业务键排序。

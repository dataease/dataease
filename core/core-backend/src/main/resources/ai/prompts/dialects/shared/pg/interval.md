两个时间戳相减得到间隔，对时间戳加间隔仍得到时间戳。
例如 `TIMESTAMP '2025-03-02 07:00' - TIMESTAMP '2025-03-01 06:00'` 相差 25 小时。`INTERVAL '2 hours' / 2::double precision` 得 1 小时。

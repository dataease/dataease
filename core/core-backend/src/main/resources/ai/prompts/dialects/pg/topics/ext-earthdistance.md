# earthdistance · 经纬度球面距离

> 目标库启用了 earthdistance，需要经纬度球面距离时读。

需要在本数据库启用 earthdistance 1.2，并可解析扩展所在模式。依赖 cube。ll_to_earth 接受纬度、经度（度），earth_distance 按 earth() 的半径计算大圆弧长，默认米。基于 point 的 <@> 以英里返回，两种表示的坐标顺序不同。

例如 `SELECT earth_distance(ll_to_earth(31,121),ll_to_earth(31,121))`。结果为0 米。

## earth

返回用于距离换算的地球半径。

- `earth() → float8`

例如 `SELECT earth()`。默认地球半径为 6378168 米。

## earth_box

计算大圆弧长或用于距离过滤的外包框，框筛选后还需检查精确距离。

- `earth_box(earth, float8) → cube`

例如 `SELECT earth_box(ll_to_earth(31,121),2.5::float8)`。返回包住给定半径范围的三维 cube，用 earth_distance 进一步筛选。

## earth_distance

计算大圆弧长或用于距离过滤的外包框，框筛选后还需检查精确距离。

- `earth_distance(earth, earth) → float8`

例如 `SELECT earth_distance(ll_to_earth(31,121),ll_to_earth(31,121))`，得到 `0`。

## gc_to_sec

在大圆弧长与三维直线弦长间换算。

- `gc_to_sec(float8) → float8`

例如 `SELECT gc_to_sec(2.5::float8)`。默认半径下弦长约 2.5 米。

## geo_distance

对两个经纬度点计算球面距离，单位英里。

- `geo_distance(point, point) → float8`

例如 `SELECT geo_distance(point(4,3),point(4,3))`。同一点间距离约为 0 英里，浮点计算可能有舍入误差。

## latitude

在纬经度与地心三维坐标间转换。

- `latitude(earth) → float8`

例如 `SELECT latitude(ll_to_earth(31,121))`，得到 `31`。

## ll_to_earth

在纬经度与地心三维坐标间转换。

- `ll_to_earth(float8, float8) → earth`

例如 `SELECT ll_to_earth(2.5::float8,2.5::float8)`。返回对应纬度、经度的三维地心坐标。

## longitude

在纬经度与地心三维坐标间转换。

- `longitude(earth) → float8`

例如 `SELECT longitude(ll_to_earth(31,121))`，得到 `121`。

## sec_to_gc

在大圆弧长与三维直线弦长间换算。

- `sec_to_gc(float8) → float8`

例如 `SELECT sec_to_gc(2.5::float8)`。默认半径下弧长约 2.5 米。

## <@>

- `point <@> point → float8`　两点球面距离（英里）。

例如 `SELECT point(4,3) <@> point(4,3)` 得到 `4.437080837959243e-15`。

PostgreSQL 17.12，2026-12-01 核对。[扩展手册](https://www.postgresql.org/docs/17/earthdistance.html) · [版本化 SQL](https://github.com/postgres/postgres/tree/REL_17_12/contrib/earthdistance)

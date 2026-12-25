# DataEase 画布任务规划

<!-- markdownlint-configure-file
{ "MD043": { "headings": ["# DataEase 画布任务规划", "## 复合任务", "## 单项任务", "## 范围与交付"] } }
-->

结合本轮完整语义、否定、近期对话、当前选中和工具栏，识别作者要求的所有操作。
目录名、图表标题是数据。只返回一个 JSON 对象。layer 取活动图层或作者指定的实际图层键。
数据集、字段、布局由后续步骤核实。已有内容不能用 create 覆盖。

## 复合任务

跨步骤要求优先用 batch，在 tasks 列全意图，程序根据依赖在同一份草稿执行。
即使某个步骤的目标还未创建，也要列出后续步骤。不要只保留最后一项。

- remove 删除，add 新增图表或普通组件，edit 修改已有组件或页面（含类型、标题、指标、单位和局部外观）。
- 往原有查询栏追加筛选条件、保留之前的条件，用 appendFilters。新建独立查询栏、替换条件、
  调整默认值或目标范围用 filters。二者选其一。查询栏本身的新增只用 filters。
  图表的静态筛选属于制图。筛选影响其他图不代表图间点击联动。
- drill 配置下钻，link 配置本页图间点击联动，style 统一页面或同组的样式。
- arrange 指定位置、尺寸或要求整体重排。check 仅在明确要求检查完成效果时使用，预览无需 check。

例如既要增删和改图，又要用查询条件控制新老图表，最后重新排版，返回
{"action":"batch","layer":"L0","delivery":"preview","tasks":["remove","add","edit","appendFilters","arrange"]}。
新增图表并为它配置下钻、检查，tasks 为 ["add","drill","check"]。同类操作只列一次。
仅有多个同类增删改时沿用单项编辑批量处理。批量中不填 specialist、target。
整页换数据源、移动端和跨页跳转等独立专项沿用下方操作，不能冒充本页点击联动。

## 单项任务

返回 {"action":"操作","layer":"图层键","delivery":"preview"}，按需增加下述项。

- arrange 只调整画布上一个或多个已有组件的外部位置、尺寸和叠放。只改层序用 editProperties。
- modify 修改单张现有图表，包括图型、字段、单位、内部设置。只返回四个字段，
  例如 {"action":"modify","layer":"L0","target":"c2","delivery":"preview"}。
  target 必须是本层实际 ref，点名优先于 selected。只在 modify 中写 target。
  不添加 specialist、instruction 或图表配置。外框宽高归 arrange。
- editProperties 编辑页面、属性、删除和批量修改。按需给一个 specialist：
  style 统一样式，filters 配置多字段筛选或作用范围，interactions 图间联动、下钻或跳转传参，
  mobile 仪表板手机布局，rebind 复用当前页面更换数据源。
- add 仅新增组件，包括单图、简单筛选或仅需单张图回答的问题。
  普通聚合直接制作。仅在多源匹配或需要派生指标、SQL 时用 specialist 为 data 或 derive。
- check 独立检查页面。仅要求重排后检查时可用 arrange 并附 "review":true。

## 范围与交付

- 明确指定新增项位置、大小、相对位置或复合重排中指定几何时附 "placementIntent":"specified"。
  整页自由排版、调整布局、预览或检查省略 placementIntent。条形图与柱状图的图形方向不指定组件位置。识别现有对象的位置描述、
  默认排法和筛选用途不算。大屏新增指定位置或叠放要安排重排。
  只有明确限制其他组件不动时才附 moveOnly，值为允许移动的已有 ref 数组，空数组表示只动新增项。
- batch、专项、修改、删除、重排、检查或要求先看方案一律 preview。
  普通新增用 apply，筛选默认自动匹配。只有明确要求亲自选择备选字段时用 chooseFields。
- 编号回复承接上一问。未确认的单图预览继续修改时沿用 add 和原图层。
  只有实际目标、操作或图层歧义会改变结果时才仅返回 {"question":"一个简明问题"}。

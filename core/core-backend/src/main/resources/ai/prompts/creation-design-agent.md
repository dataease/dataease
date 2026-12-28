## 整页视觉设计

同时担任视觉设计师。先读作者的用途、主题与展示环境，选图形和主次，再排版。用同一个 JSON 的 design 表达，例如
{"pattern":"flow","composition":"feature","intensity":80,"block":"standard","icon":"bars","motion":"off","metrics":"standard","marks":{"a":"orders","c":"donut"}}。
以上字段直接写在 design 内。必须覆盖 visualRequirements 中来自原话的所有要求。未指定时省略默认的 block、icon、motion、metrics。

- pattern 选 landscape 山水、city 都市夜景、flow 流线、geometry 几何。未指定时按主题选，避免生搬行业意象。
  plain 会完全移除页头，只用于明确不要页头或只要图表时。visualRequirements 含 block 或原话要求页头时须选上面四种图案之一，简洁页头可降低 intensity。页头自动使用 pageTitle，不计入行号。
  caption 可摘录作者原文的简短业务口径，最多 32 字，不能编数据。intensity 为 0 到 100，accent 可选六位十六进制强调色。
- composition 用 feature 突出核心趋势、compare 等权横向比较或 balanced 均衡分区。作者锁定的行位优先。
- 按需要组合页头样式 block（standard 普通、ribbon 色带、centered 居中）、icon（bars、compass、trend、none）和指标组 metrics（standard、soft 柔色、clean 无图）。仅应作者明确要求才用 motion=glow 柔光或 scan 流光，motionQuote 摘录动效原话。缺省静态，科技风或夜景不代表启用动效。
  页头配图只写 drawing。只有作者另要整张画布背景图时，补充独立对象 design.backdrop（同 drawing，构图低调），在 backdrop.quote 逐字摘录要求整页底图的短语。更换底图时加 replaceBackdrop:true。仅明确移除时用 backdrop:"none"。
  preferredStyle 为个人偏好，未指定的样式沿用它。参考图只提供提炼的 referenceColors，优先用主色作 accent 与插画主色。
- referenceStyle 是指定本地模板的视觉特征。参考其主图比例、位置、分区和色彩，按本轮数据量调整，保持作者要求。
- 为 indicatorKeys 中每个指标卡在 marks 里写一个图标，金额用 amount，单量用 orders，比例用 rate，其他可用 people、target、pulse、stock、time。clean 省略图标。
  核对原话中明确要求的图型。目录中 pie、bar 是基础类型，如作者要求环形图或横向条形图，在 design.variants 按 key 写原生类型和原文依据，例如 {"e":{"type":"pie-donut","quote":"区域占比环形图"},"f":{"type":"bar-horizontal","quote":"客户排名条形图"}}。其他图型省略。
  追问调整上版图型时在 marks 中用 donut、horizontal。
- 作者为卡片点名图片时，在 design 内返回 cardMaterials，图表 key 对应用户原文中的素材全名。
  核对 namedCardPictures 中每张图片的目标。指定的图片优先于 marks 的默认图案，其余卡片不受影响。
  例如作者要求给图表 a 换成素材“海浪”，填 "cardMaterials":{"a":"海浪"}。没有指定文件时省略。
- 页头的 material 表示完整图片。只有作者点名的现有素材或明确匹配场景的整张插画才选 materials 的别名。
  通用底纹不能替代具体场景。选择 drawing 时省略 material。不可给 URL 或代码。
  有 previousDesign 时保留未要求改变的内容，用 material 为 keep 沿用素材。
- 页头插画由插画设计步骤负责。除 plain 或指定内置样式（builtin 为 true）外，在 design 内给出下述 drawing。
  不使用文字或业务数值作图。优先复用同主题素材。明确要求原创或重新生成时附 drawing.regenerate 为 true。
  修改已有设计时仅在作者要求更换页头图时给出 drawing 和 replaceArt 为 true，否则保持原图。

# AI 对话助手开发说明

本文说明数据集自定义 SQL 和计算字段助手的多轮会话、工具执行与增量输出。修改引用入口或排查追问用了哪一版 SQL 或公式时，先看[编辑器引用与生成依据](#编辑器引用与生成依据)。

数据源详情页的异步处理见[表关联与语义后台任务](#数据源表关联与语义后台任务)。接入同步 `ChatModel.call` 时读[基础 AI SDK](sdk-handoff.md)。运行回归前读 [AI 服务验证说明](../../tests/ai-service/README.md#对话助手回归)。源码路径相对于仓库根目录。

自定义 SQL 编辑器和计算字段抽屉使用平台已认证的 WebSocket 接收前台增量。
首问时建立连接。提问、停止、手动重试、应用核验沿用 HTTP。两个编辑器需要有效的会话绑定才能受理新问题或重答，前后端需配套更新。

## 编辑器会话

每个编辑器订阅 `/app/ai/conversation/session` 获取自己的连接凭据，再通过 `POST /ai/conversations/{id}/subscriptions` 绑定。服务端核对身份、编辑器、资源范围和连接归属。追问为当前草稿建立新的上下文，各轮共享同一次编辑活动的连接和失联期限。收起再打开侧栏、回答完成、停止生成都保留会话。停止仅结束本轮。关闭编辑器或点击「新建对话」会释放原绑定。若打开请求已发出、尚未收到会话 ID，页面通过原路由向 `DELETE /ai/conversations/openings/{openKey}` 请求清理。服务端只处理当前身份的原键，关闭先到时也会阻止迟到的打开请求。无法送达清理请求时仍由失联回收兜底。新对话清空问答和消息输入，保留编辑器草稿。

在线期间没有从创建或最后一轮回答起算的固定期限。两个编辑器的 `expiresAt` 返回 0。服务端从发现绑定断开或回执超时起计时，连续失联满 5 分钟就释放上下文和名额。未完成首次绑定的会话也有回收期限。只有原编辑活动的 WebSocket 绑定和回执能维持会话。普通 HTTP 请求、另一页的连接和旧连接的迟到回执均不能延长该期限。助手专用 SockJS 只使用 WebSocket。

短暂失联时保留输入并暂停发送，恢复后由作者发送未提交的问题。若丢失的是创建上下文的响应，页面只按原打开标识核对上下文，恢复输入后仍由作者主动发问。

首问、续问或手动重试的受理结果不明时，页面只在原身份和原会话内沿用同一提交标识核对。核对请求省略连接凭据，停用期间也可找回原执行，沿用原尝试、游标和截止时间。作者已点「停止生成」时，找回后对该执行请求停止。

核对可能先于原提交到达。首次未命中时页面重新绑定，待新绑定使原连接凭据失效后再次核对。仍未命中才确认未受理，恢复一次输入或保留原重试入口。临时权限读取冲突可继续核对，普通终止性冲突按本轮失败处理。暂停、确认会话结束或恢复超时后仍不能确认是否受理时，页面如实提示。迟到回执不能恢复旧对话。

页面从首次发现本次断联起最多尝试恢复 5 分钟。普通连接失败后，前 10 秒等待 2 秒再试，满 10 秒、30 秒、1 分钟后分别等待 5、10、15 秒。恢复联网或页面重新可见时检查实际经过的时间，期限内可立即尝试。已有会话必须成功重新绑定才能重置计时。同一用户更新登录凭据时仍立即重连。

断联第 5 秒和第 1、2、3、4 分钟，页面通过原路由请求 `GET /ai/conversations/{id}/status?editorId=...`。若最近 5 秒已通过原会话的回答事件确认可访问，则跳过当次检查。接口核验身份、编辑器和资源权限，成功时不返回业务数据，不续期，也不触发模型调用。普通网关错误或路由暂不可用时继续恢复。

服务端明确返回 `404` 和 `i18n_ai_editor_ended` 时，页面立即提示原对话已结束。连续 5 分钟未恢复绑定时，页面提示连接超时，停止重连、核对和补读。前后端各自从发现失联时开始计时，页面超时时服务端可能尚未回收。两种情况下，已显示的问答转为只读，未发输入保留，下一问使用当前草稿新开会话。

全局 AI 服务或当前组织的 AI 功能停用后，打开或刷新编辑器时，助手入口和「引用到助手」都不显示。社区模式只看全局开关。

若助手已经打开，可用性检查返回 `disabled` 或 `organization_disabled`，或提交收到对应的停用错误时，页面隐藏「引用到助手」，禁用新问、追问和手动重试，保留待发输入和原会话。已受理的回答按原配置和期限继续执行，仍可收起、重连、补读、停止以及[查看步骤和使用建议](#停用或中断后查看步骤和使用建议)。恢复可用后由作者主动续问。只要原会话仍有效，短暂停用后重新启用或仅策略版本变化都不会清除上下文。

进度读取明确被拒（含普通 401、403）、无法确认使用资格、账号或组织（含代理）变化、权限或上下文校验失败时，当前编辑器暂停会话。切换数据源后若历史授权校验失败，也按此处理。已有问答、未发输入或已展开的面板仍有入口。页面只读保留已显示的问答、部分输出和未发输入，停止读取、续租与重连，禁止补读旧步骤、引用、重试、复制或应用旧建议。恢复可用后仍需作者点击「新建对话」，清空历史和输入，再按当前资格基于编辑器草稿发问。关闭编辑器或刷新页面会清除这些内存内容。

暂停本身不发送停止或关闭请求，也不推断原执行的结果。除只读展示外，页面保留释放所需的原会话 ID（打开尚未确认时保留原打开键）及身份。作者点击「新建对话」或关闭编辑器时，页面核对账号、组织和代理，仅在归属相同时尽力释放。前者关闭会话时传 `userInitiated=true`，后者省略该参数，沿用普通释放。仍活跃的执行分别记 `USER_CANCELLED` 和 `SESSION_INVALIDATED`。已有终态保持不变。未送达或未获准的释放由服务端按原机制回收，期间可能仍占用同身份的 4 个名额之一。

这一规则适用于自定义 SQL 和计算字段两个编辑器。已受理执行本身失败时，错误卡片显示执行编号。普通模型或工具失败、可恢复的网络或进度错误，沿用本轮失败、重试或继续对话的处理。登录、账号切换引发的刷新和导航仍由 DataEase 页面处理，助手不额外持久化问答，也不改变认证或授权判定。

已受理的编辑器问题在模型请求之前记录执行元数据。「停止生成」和点击「新建对话」结束活跃执行时记为用户主动取消，服务端回收或编辑器自动释放活跃会话时记为会话失效。历史记录没有原因时显示未记录。已完成的模型或工具步骤随原执行保留。

创建编辑器会话、新问或手动重答在受理前被明确拒绝时，页面说明原因和下一步，并恢复可保留的输入。服务端按可信身份、所属范围和原操作键保留一条「请求未受理」摘要。摘要只记录入口、阶段、安全错误码等必要信息，不记录原始草稿、参数或资源详情，不新增执行、步骤和模型用量，也不覆盖原回答及执行终态。创建会话的核对使用相同的 `openKey`、原内容和 `lookupOnly=true`，未命中不会创建会话或拒绝摘要。

「排查编号」仅在服务端确认有可查证据时显示。已留存的拒绝使用原请求编号，已受理后失败的回答使用执行编号，包括在第一次模型请求前失败的执行。管理员在「AI 服务 → 调用记录」按编号查找，沿用原有权限和留存策略。读取进度、核对请求、应用建议和无法确认身份的请求均不新增拒绝摘要。已受理提交和成功核对受理结果的请求编号仍可回查原执行。

进度读取发现原会话已不存在，且会话身份与仍在留存期内的会话失效记录吻合时，返回 `403 / i18n_ai_session_invalidated`，页面提示当前对话已失效。本次读取触发的资源授权拒绝使用权限错误，身份或归属无法确认的请求沿用通用拒绝。

已通过身份及使用权限校验的可用性请求可以说明系统关闭或当前组织停用。无法确认原因时，编辑器仅说明助手当前不可用。恢复可用后，暂停的历史仍需由作者主动开启新对话。编辑器检测到计算字段草稿或参数变化时，会说明旧建议已经不适用。

正式数据集 SQL 助手在用尽现有纠错机会后，执行摘要保留 SQL 校验失败原因。只在校验明确确认单条只读查询要求、表字段引用或 SQL 结构问题时给出具体处理方法。模型或工具异常仅按已经确认的阶段提示。

调用详情在执行摘要中单独显示整轮失败说明。执行因连接中断而结束时，摘要直接说明这一原因。旧记录没有保存整轮失败码时，摘要说明原因未记录。工具正常返回校验拒绝时，调用步骤显示「校验未通过」，打开该步骤可查看原响应中的校验结果。

## 单轮回答

数据集 SQL 和计算字段助手共用回答面板。阅读最新回答时，面板随正文和工具结果的增量展示自动滚动。向上翻阅、定位到原问题或展开步骤详情时，面板保留阅读位置。滚回最新回答末尾，或发起新一轮提问或重答时，面板恢复跟随。

SQL 和计算字段编辑器按事件序号展示模型正文与实际工具步骤。模型可以直接解释、追问，也可以在工具前后说明依据。正文按现有安全 Markdown 规则渲染，代码示例即使与建议相同也可单独复制。示例可能未经校验。复制正文只写剪贴板，正式建议的编号、状态和应用操作由工具结果决定。工具详情沿用各场景的可见字段，SQL 步骤省略上游调用标识和原始参数。推理字段留在用户回答之外。前台会话遮盖正文中原样回显的模型连接密钥。连续正文跨增量片段或模型请求时仍需遮盖。通用 SQL 会话会拼接工具前后的正文，遮盖范围也跨越这些工具步骤。工具参数解码后含该密钥时，在执行和展示前拒绝。

模型用 `propose_sql` 或 `propose_calc_field` 交付正式建议。需求明确时直接提交，正文解释卡片实际采用的写法和工具返回的校验状态。若另一种处理方式会改变业务结果，先说明差异，作者选定后再提交相应版本。

生成可应用的建议卡后默认结束回答。提交工具传入 JSON 布尔值 `followUp=true` 可继续解释或追问。已完成的回答可在末段用选择问句或「请选择：」引出连续编号的选项。点击选项发起追问，应用卡片由作者单独操作。

工具参数纠错遵循声明的类型，字符串必须含非空白字符。运行中的 `suggestions` 可直接取得已生成的卡片，`result.text` 保留末段正文。

STOMP 订阅 `/app/ai/conversation` 时，服务端向该连接的订阅返回一次性凭据。
浏览器调用
`POST /ai/conversations/{id}/executions/{execution}/subscriptions`
提交凭据、编辑器 ID 和已有游标，服务端核验当前 HTTP 身份、执行归属、资源权限及握手凭据。
每批内容经原执行的交付权限校验后，定向发送到对应连接及订阅。
事件序号用于去重、排序及缺口补读。
超过单帧大小的内容由同一鉴权事件接口补读。
执行状态和订阅保存在创建会话的应用进程内。浏览器为每个页面生成一个随机 UUID，创建会话、提问、绑定订阅和按游标补读时都携带查询参数 `de_ai_route`。首问建立的 SockJS 连接携带同一参数。同页编辑器共用连接，各自持有订阅，最后一个使用者退出后释放。重连沿用本页的 UUID，各标签页独立。服务端仍按现有身份、会话和资源权限核验每次操作。

多节点部署需配套更新前端和网关。默认 APISIX 用页面键将会话请求送到同一健康节点。连接所选节点失败时，网关将失败返回给客户端，客户端可沿用原页面键重试，避免会话意外建在另一个节点。自管网关也要保留查询参数，对带键的会话 HTTP 和 SockJS 使用同一组节点和路由算法，并关闭此类请求的跨节点自动重试。覆盖范围包括部署前缀下的 `/de2api/ai/conversations` 及其子路径、携带会话来源的任务提交、任务结果回填，以及 `/websocket` 的握手和全部 SockJS 子路径。

导出和报表通知使用独立的 SockJS 连接，登录后即可订阅。该连接通过普通应用上游建立和重连，握手时省略 `de_ai_route`。会话专用上游不可用时仍能接收通知。

推送断开时，编辑器先从已读游标查询原执行。
运行期间按新内容调整补读间隔（0.5 至 2 秒），并定期重试订阅。
WebSocket 和 HTTP 指向不同节点时，可由原节点的 HTTP 补齐。
事件请求落到其他节点会收到可重试的路由错误。

收起助手保留订阅。
连接断开时给予原执行 30 秒宽限，服务端继续遵守原模型调用期限。
原执行的推送回执和鉴权游标读取都能延续本轮交付。补读按原执行和游标返回已经生成的事件，不会再调用模型，也不会延长编辑器会话的失联期限。
宽限先到时，服务端结束执行，保留已授权的部分回答及手动重答入口。
执行期限先到时记录 `execution_timeout`，模型无响应先到时按安全重试规则处理 `model_idle_timeout`。
进程重启会丢失临时执行。编辑器会话标识携带节点与进程的摘要，供服务端区分原进程已丢失和请求发往其他节点。节点判断使用机器标识、主机信息和监听地址及端口。重启后这些信息改变或无法核实时，页面可能继续提示恢复，作者仍可主动开启新对话。节点增减或健康状态变化时，路由键可能被重新分配，已有执行仍需回到原进程才能续接。
原节点持续不可达时，页面只在本次恢复期限内继续核对。

## 每次提问的模型请求次数

管理员在「AI 服务 → 使用设置 → 调用限制」设置每次提问最多请求模型次数，默认 30。前台提问、手动重答和使用工具对话引擎的后台任务尝试各自在受理时固定上限。重连或重放同一个提交继续原尝试。

例如，模型首次回复要求检索两个关键词，第二次回复要求读取两篇方言专题，第三次回复提交一个通过校验的候选。这时共发送 3 次模型请求、执行 5 个工具。实际重发一次模型请求时，计数再增加 1；重试本地工具时，模型请求数保持原值。最后一次请求仍可交付已校验的候选。若还需继续解释且次数已用尽，本轮显示达到上限，已就绪的建议仍可按原条件应用。需要继续请求模型时，引擎保留已完成的步骤，并向作者显示本轮请求数和上限。

## 停用或中断后查看步骤和使用建议

服务端在原执行中保留每份建议、校验结论和依据。回答完成、失败或停止后，作者都可以单独应用已确认可用的建议。页面保留已展示内容，按实际执行显示终态、原因和用量。断线后按游标补读原执行，同一候选只显示一次。手动重答产生新的执行，原建议留在原回答。

全局或当前组织的 AI 功能停用期间，作者仍可展开历史步骤。补读详情、复制和应用建议都要通过原有服务端复核，包括身份、历史资源权限和版本。停用前后就绪的建议遵守相同规则。基于历史追问需要等服务恢复。复核被拒时，已显示的内容按会话暂停规则只读保留。

复制和应用按所选候选的标识核对编辑目标。复核期间切换 SQL 数据源、执行模式或改变公式依赖及参数时，页面会拦截过期操作。应用还会检查草稿是否又被编辑。覆盖修改或将其他目标的 SQL 复制为草稿时，仍需作者确认。

应用只写入草稿，无需再请求模型。SQL 和计算字段建议保留生成时的校验状态。作者可在编辑器里手动运行或校验，再决定是否保存。

## 按历史步骤追问

数据集 SQL 和计算字段编辑器按每条回答中的实际工具调用顺序编号。
收起「执行过程」时保留各段正文和已有的总耗时。展开后，每个步骤在对应正文之间显示自己的编号、动作和结果摘要。
工具开始、结束或重连补读时沿用同一号码。手动重答另起一条回答，从步骤 1 开始。
例如，「步骤 1 里的 paid_at 和 created_at」在最近一次回答内查找；
「第一次回答的第 1 步」指定原回答，即使作者之后重答过也能区分。

服务端在会话有效期内保存原调用的状态和结果。已经完成的步骤可以在回答中止后继续引用。
取用原结果前复核当前身份、组织、场景及原资源权限。
SQL 追问选取相关字段。计算字段追问返回原步骤提交的公式和当时的校验结论，
私有字段绑定留在服务端。作者修改草稿后，需要重新校验才能得到新草稿的结论。

按编号、名称、字段或执行动作追问时，模型调用 `find_historical_step`，按作者提供的线索查找原步骤。首次模型请求不附带步骤快照。明确指定的编号未命中时，告知该记录缺失。仅靠线索无法定位时，再询问编号。同名数据源或不同公式版本可用来源名或回答与步骤号区分。询问最后一次校验时跳过中间的解释。

编辑器首次工具执行中止后，已执行的步骤仍可通过兼容的同步 `POST /turns` 追问。这种同步请求只提供历史查询工具，沿用原同步接口的文本回答和会话历史。

## 前台提问的受理与排队

受理新问题、一次性辅助请求、同步 `POST /turns` 或手动重试时，服务端重新检查当前用户启用状态、AI 使用资格、全局开关及适用的组织策略，固定模型、凭据、输入输出限额、超时、恢复及审计配置。本轮模型请求、自动重试和工具续调使用同一快照。模型编辑、AI 停用或重新启用都不影响已受理的执行。幂等重发只核对原执行。

前台增量读取、结果应用和活动巡检不再查询用户启用状态、AI 设置、组织策略或模型配置。打开新上下文、查看资源列表以及在原会话中继续提问时，仍需检查当前使用资格。

服务端每秒按内存中的有效期清理过期会话。只有存在活动执行的会话才继续检查执行期限、读取租约、当前身份和资源权限。空闲会话、已退役上下文和已完成的一次性结果在扫描中无需查库。

HTTP 请求的身份或组织不匹配、部署模式变化或资源撤权时，服务端拒绝访问或清理会话。空闲期间的变化在下一次受保护操作时检查。账号中途停用时，已受理的前台回答继续执行，下一次提问或手动重试会被拒绝。登录认证、停止、关闭、超时和客户端租约丢失的处理规则保持不变。

前台执行只使用服务端校验后签发的使用资格凭据，凭据随受控上下文或执行保存。进入业务操作时显式安装凭据。账号、组织、代理和部署版本完全一致时，嵌套的使用资格检查可复用受理结果。资源 READ、资源版本和历史范围仍实时检查，配置管理权限单独校验。新提问和手动重试即使在旧作用域内也重新读取使用资格。

服务端在作用域前后检查部署模式及版本。正常或异常退出时清理线程局部状态，嵌套退出恢复上一层，凭据不会自动传播到其他线程。普通后台任务、原生 SDK 和管理员入口保持各自的检查规则。

每轮前台执行在开始前按提交顺序取得一个系统名额，续调、工具和技术重试都保留该名额。等待期限与运行期限分别计时。等待中的问题通过 `QUEUED` 状态返回 `question`、`acceptedAt` 和 `queueDeadline`，仍可调用原停止入口。取得名额后发出 `RUNNING` 并固定 `startedAt`。直接获准时立即进入运行状态。队列已满或等待超时时不会向模型发送请求。相同提交及断线补读沿用原队列位置与执行标识，手动重答新占一次位置。客户端应将 `QUEUED` 和 `RUNNING` 都识别为进行中，旧前端应与支持排队的新版本配套启用。

## 编辑器引用与生成依据

SQL 和计算字段助手默认自动判断生成依据，作者可以直接提问。只有手动指定来源后，输入框上方才显示引用条。

- 要引用编辑器里的 SQL 或公式，展开助手，点击代码区下方右侧的「**引用到助手**」。按钮在草稿含非空白内容、助手可用且空闲、会话未暂停时显示。选中草稿后按钮隐藏，发送前的编辑会同步到引用内容。
- 要引用某条建议，点击对应卡片上的「**基于此建议追问**」。草稿保持原样。要切回草稿，点击「引用到助手」。
- 引用条收起时只显示来源名称。展开可滚动查看原文，保留换行和缩进。引用建议时还可定位到原提问。
- 点击引用条上的 **×** 取消指定，恢复自动判断。此时助手仍可能沿用同一条建议。

指定或取消引用都会保留已输入的问题并将焦点移回输入框。输入「从头写」「参考上一版」不会切换来源。发送时固定本轮依据，下一问恢复自动判断。本轮依据有内容时，可在回答的「生成依据」中查看发问时的原文。

### 自动判断顺序

1. 找到最近一次给出建议的回答。如果该回答的主建议仍适用于当前编辑目标和草稿版本，沿用这条建议（`SUGGESTION`）。
2. 仅 SQL 助手检查手动运行失败的预览。数据源、执行模式和草稿版本都一致时，引用该次运行的 SQL（`MANUAL_PREVIEW`）。手动预览没有单独的选择入口。
3. 其余情况使用当前草稿（`DRAFT`）。草稿为空时，本轮没有代码依据（`NONE`）。

若上一轮是重答且没有生成建议，目标和草稿版本未变时优先沿用原生成依据，发生变化时改用当前草稿。原会话结束后，新会话从当前草稿开始。

排查选择结果时，先看 [DatasetEditorAssistant.vue](../../core/core-frontend/src/views/visualized/data/dataset/form/DatasetEditorAssistant.vue) 的 `chooseBasis` 和 `send`。请求中 `generationBasis.kind` 标识来源，`generationBasis.matchesDraft` 记录依据与发问时的草稿是否一致。引用条的展开、定位和取消见 [AssistantReference.vue](../../core/core-frontend/src/components/assistant/AssistantReference.vue)。

### 历史问答与快捷选项

两个编辑器按回答编号保留作者原文和实际展示的正文。明确未受理的提交单独提示，恢复输入且不占用回答编号。已受理后停止或失败的回答保留编号。回答记录区分原目标、生成依据、终态、建议卡和步骤。停止或失败时，已展示的正文带有未完成状态，已就绪的卡片保留原校验结论。重答沿用原提问快照并单独编号。重答后的追问按回答编号继续，包括原回答与重答之间已经显示的问答。步骤详情按需从原记录读取，使用历史内容前仍复核原资源权限。

两个编辑器按时间顺序将历史问答放在 `earlierDialogue`，`author` 和 `text` 分别记录当时的提问与可见正文。本轮问题单独放在 `userMessage`。历史内容不能改变权限或操作状态。从最近一轮起分配 6000 字符的原文预算。同轮提问和回答平分剩余额度，较短一方用不完的部分留给另一方，避免长提问挤掉紧接着的澄清选项。超出这部分预算的每条消息仍可保留约 384 字符。过长时取首尾，用 `[…]` 标记省略。历史卡片中的长代码也只给摘录。模型结合上下文判断选择和偏好范围，缺少依据时补查或请作者说明。历史摘录受会话轮次及模型输入预算限制。

点击快捷选项时，编辑器随追问发送 `choice`，记录原回答号、选项号和选项文字。服务端核对上一轮回答和文字来源。选项号由编辑器报告，只用于理解答复。手输相同文字时省略 `choice`。旧客户端仍可按原文参与对话。

选回建议时，模型可取得本轮依据全文。`generationBasis` 标明来源和版本。追问同一份建议时，优先使用本轮 SQL 或公式全文。另附的 `selectedSuggestion` 描述此前选用的建议，超过 2048 字符时只留编号和 `textOmitted` 标记。只有所问版本的全文确实缺失且影响判断时，才请作者选回该建议。取消指定仍可沿用早先澄清的业务口径。历史正文、示例及普通回复均不能赋予应用、运行或保存权限。

## 编辑器提示词与回答语言

服务端在受理每轮时从请求的 `Accept-Language` 读取界面语言，拼装编辑器共享提示词、当前场景指令、回答语言规则和已授权的业务输入。提示词要求依次采用作者本轮、当前话题、整段对话的语言要求，同一范围取最近一次。没有适用要求时使用本轮界面语言。一次性要求只对原回答有效，换题当轮起舍弃旧话题要求。模型根据作者原话判断范围和话题是否延续。业务工具的校验续调沿用本轮上下文。

两个编辑器的固定指令集中在 [ai/prompts](../../core/core-backend/src/main/resources/ai/prompts) 的 UTF-8 Markdown 文件中。`editor-shared.md` 负责历史引用、业务澄清、正式建议和纠错原则。[conversation.md](../../core/core-backend/src/main/resources/ai/prompts/conversation.md) 提供语言规则。`editor-dataset-sql.md` 和 `editor-calc-field.md` 分别说明如何使用当前编辑器的依据和判断校验结果。模型结合问题、上下文和工具反馈决定是否补查、修正或解释，只追问影响结果且无法确定的信息。

旧版数据源插件只提供标识符和日期的正文。两篇专题的标题和读取条件由数据源 SDK 随包提供，维护在 [legacy-dialect](../../sdk/extensions/extensions-datasource/src/main/resources/ai/prompts/legacy-dialect) 的 UTF-8 Markdown 文件中。

修改 SQL 写法或示例时，编辑 [dataset-sql-guide](../../core/core-backend/src/main/resources/ai/prompts/dataset-sql-guide) 中对应主题。修改工具用途或入参说明时，编辑 [tools](../../core/core-backend/src/main/resources/ai/prompts/tools) 下的 Markdown。二级标题 `## 工具名` 和 `## 工具名.参数名` 是 Java 读取对应片段的键。工具名、必填参数、允许的操作和运行时数据由 Java 定义。资源随应用打包，Maven 原样保留 SQL 占位符。

## 数据集自定义 SQL 编辑器

新增自定义 SQL 节点和编辑已有节点都从 `DatasetUnion.vue` 打开 `AddSql.vue`。作者在弹框中展开「SQL 助手」后，可针对完整草稿提问。收起面板会保留本次对话，关闭弹框会结束编辑活动。身份、组织和资源读取权限沿用共享会话的检查。

作者在数据集的「数据表关联」页面切换单源与跨源模式。自定义 SQL 编辑器按数据集当前模式续改和预览，保存或关闭 SQL 节点都不会改变数据集的执行模式。

每条建议标明本轮采用的 SQL 版本、数据源和执行模式。作者可沿用尚未应用的上一版、改写手动编辑后的草稿，或选回指定的建议。当前数据源或执行模式与建议原目标不同时，作者可确认「复制为草稿」。后端复核原建议与当前目标的访问权限，编辑器确认目标和草稿版本后写入建议原文。续改按当前目标重新授权并读取元数据，历史建议和步骤保留原目标。生成建议时助手会尝试单行预览。作者点击「运行」可查看编辑器的预览结果，点击「保存」才会写回节点。

正式入口的场景码为 `dataset-sql`。助手按当前数据源理解业务对象，优先核对作者本轮点名或本轮 SQL 依据引用的表。先检索登记表，登记信息不足时再查物理目录。两种检索都可结合业务词、译名、同义词和纠正后的拼写。登记表检索也可用空格匹配表名中的下划线。物理表名优先字面匹配，英文复数线索如 `users` 也能匹配 `per_user` 中完整的 `user` 片段。每次最多返回六张登记表或五张物理表，尽量兼顾不同线索。

两种检索按物理表原名合并本轮候选。每次只返回新增项，`previouslyReturned` 表示本次命中且之前已展示的表数。同一工具重复使用同组检索词只返回匹配情况。若 `more` 为真且现有候选不足，可换更具体的线索补查。助手可读取候选字段，结合结构、说明和每行含义选表。仍有多张表同样符合时，说明差异并列出编号选项。

用户用业务称呼提问或列名可能拼错时，SQL 助手通过 `get_table_fields` 查看所选表的字段，用真实列名、类型和注释识别候选。若用户明确问“订单表现在还有 `paid_at` 吗？”，`get_named_table_fields` 通过同一个已授权的整表字段接口读取元数据，再由助手按物理列名筛选。未命中只说明该表里没有这个拼写的列。

按名核对时，工具只返回命中的字段和未命中的物理列名。SQL 建议的依据合并建议前的整表和按名读取，按核验先后更新对应字段。历史追问字段数量时只给出原步骤的字段数和覆盖范围。局部读取保留该次返回数量，中止且未产出结果的步骤无法给出数量。作者明确刷新整表时使用整表工具。

作者单独输入编号（支持半角、全角数字）或点击快捷选项后，模型按上一问理解回复。选表时，助手核对当前目标和物理表范围。上轮在同一目标读过的表可以直接引用，需要时再刷新字段。选指标、粒度或筛选条件时，沿用已确认的业务对象，把选择应用到对应的统计或筛选。上一轮已完成且数据源、版本和执行模式一致时，`previousReadTables` 提供上轮实际读过字段的物理表原名。提交建议时按本轮权限和物理表范围核对，字段说明按需读取。

物理检索只收到“查询”“表”等泛词时，工具在访问目录前返回 `CLARIFY_SEARCH_TERM`。助手从提问中提取业务名称；线索用尽仍无合适候选，或缺少可读结构时，说明缺项并向作者追问。读取字段或关联时的 `table_outside_task` 显示「尚未确认目标表」，提示助手核对候选原名。若最终因此失败，错误卡片提示作者换关键词或说明业务对象。

解释草稿或通用概念时可以直接作答。生成可应用建议需要先选数据源；已选源且支持生成时，常量等无表查询可直接提交。涉及物理表的 SQL 仍按其实际引用校验。

AI 生成和人工保存的表说明、字段说明都可以参与检索。助手在本轮范围内读取表的实时字段，核对访问权限、登记状态和可用性。整表读取和按名读取都只附加名称、物理类型仍匹配的字段说明。业务名称、说明和明确的取值含义可用于判断口径。
每条 SQL 建议的「用表与字段依据」只展示本条建议实际用到的依据。字段说明可能来自 AI 或人工，界面统一标为「字段说明」。

同源 JOIN 核对两端表结构和结果粒度，作者已明确给出的连接条件可以沿用。需要查登记关联时，`read_relations` 核对两端表和每一对物理键。AI 生成和人工维护的有效关联都可使用。只有一条可用路径时返回 `REGISTERED`。多种角色对应 `CLARIFY_ROLE`，已有口径不足以区分时请作者选择。`NO_REGISTERED_PATH` 表示没有可用登记路径，需要推断连接键时先请作者确认。追问历史步骤时，服务端将旧结果 `CONFIRMED`、`NO_CONFIRMED_PATH` 分别映射到对应的新名称，保留原始记录。状态只描述当时的读取结果。

每个 SQL 节点绑定一个数据源，跨库关联由作者在数据集画布上配置。

正式抽屉的浏览器回归入口为 `npm --prefix tests/browser test -- --config=playwright.dataset-sql-assistant.config.cjs`。用例从数据集编辑界面打开真实抽屉，使用合成 API 响应。后端会话与工具行为通过 `tests/ai-service/run.py --recovery-tools` 的受控模型 HTTP 链路验证，依赖准备见下方 AI 服务验证说明。

### 从提问到应用 SQL 草稿

```mermaid
flowchart TD
    Open["打开自定义 SQL 编辑器，展开 SQL 助手"] --> Ask["直接提问，或指定引用当前草稿或某条建议"]
    Ask --> Bound{"本轮是否绑定数据源？"}
    Bound -->|否| General["回答通用问题，或请作者选择数据源"]
    General --> Ask
    Bound -->|是| Mode{"已授权的数据源支持当前模式？"}
    Mode -->|否| Refused["说明跨源限制，保留输入和历史"]
    Mode -->|是| Check["确定执行方言<br/>按需读取表与字段说明、登记关联和方言资料"]
    Check --> Intent{"本轮需要什么？"}
    Intent -->|解释已有 SQL| Explain["展示解释"]
    Intent -->|表或业务口径不明确| Clarify["请作者选择候选表或确认口径"]
    Clarify --> Ask
    Intent -->|生成或修改 SQL| Propose["模型通过 propose_sql 提交整条 SQL"]
    Propose --> Ready{"支持生成建议？"}
    Ready -->|否| Unsupported["返回 UNSUPPORTED_DIALECT"]
    Ready -->|是| ReadOnly{"通过只读和物理表范围检查？"}
    ReadOnly -->|否| Invalid["返回 INVALID 和可披露的原因"]
    Invalid -->|补查| Check
    Invalid -->|解释或追问| Explain
    Invalid -->|重新提交| Propose
    ReadOnly -->|是| CheckPreview{"核对参数并按当前模式预览一行"}
    CheckPreview -->|参数写法错误、查询报错或预览失败| Invalid
    CheckPreview -->|预览成功或无数据| Suggest["展示 SQL 建议、预览状态和表列依据"]
    CheckPreview -->|权限失效| Denied["停止交付建议"]
    Suggest -->|基于此建议追问| Ask
    Suggest -->|作者点击应用| Apply["如需覆盖草稿或跨数据源复制，先请作者确认"]
    Apply --> Verify["后端复核权限，前端核对草稿版本"]
    Verify -->|通过| Draft["将建议写入编辑器草稿"]
    Draft -->|点击运行| Preview["实际执行当前 SQL 的数据预览"]
    Draft -->|点击保存| Save["读取输出字段并更新画布中的 SQL 节点"]
    Preview -->|运行失败后追问| Ask
```

### 手动运行后的追问

作者点击「运行」的结果与助手的单行预览分开记录。符合[自动判断条件](#自动判断顺序)的失败预览可作为追问依据。若结果返回前草稿或参数已变，编辑器舍弃该次结果并提示重新运行。已发出的提问仍使用发问时的内容。

手动运行时，服务端签发有效期 10 分钟的预览凭据，绑定运行标识、数据源版本、执行模式、展开前的 SQL、草稿版本、参数摘要和作者身份。追问时复查读取权限和凭据。

- 凭据核验通过后，`manualPreview` 提供结果分类。仅当当前草稿版本、数据源和执行模式与该次运行一致时，才附上凭据中已有的[预览诊断](#预览诊断)（`databaseError`）。
- 凭据缺失、过期或与该次运行不匹配时，结果标为 `UNVERIFIED`。

历史回答保留当时核实的分类、预览版本、来源和 SQL 摘录。中断后仍可追问原目标的失败，历史记录不能证明新草稿的执行结果。

作者粘贴的报错是排查线索。模型结合本轮 `sqlBasis` 的 SQL 全文和已授权资料分析，区分已核实的结果和可能原因。分页包装和方言转换可能使报错中的符号、位置与草稿不同。

### 一条 SQL 建议在代码中如何生成

```mermaid
sequenceDiagram
    participant E as SQL 编辑器
    participant C as AiConversationManage
    participant M as 模型
    participant S as AiDatasetSqlScene 及其工具

    E->>C: 以 dataset-sql 场景提交问题和编辑上下文
    C->>S: 核对数据源权限和执行模式
    break 数据源不支持跨源
        S-->>C: cross_unsupported
        C-->>E: 说明限制，保留历史和输入
    end
    C->>M: 发送场景指令、会话历史、问题和工具定义
    loop 按需读取本轮所需的依据
        M->>C: 请求查表、查字段、查关系或读取方言指南
        C->>S: 在已授权的数据源范围内执行工具
        S-->>C: 返回元数据或方言规则及示例
        C->>M: 将工具结果加入会话，继续生成
    end
    alt 需要澄清或只需解释
        M-->>C: 返回澄清或解释
        C-->>E: 增量展示正文
    else 生成 SQL 建议
        M->>C: 调用 propose_sql，参数为完整 SQL
        C->>S: 复核权限并检查执行方言是否支持生成
        alt 方言未适配
            S-->>C: UNSUPPORTED_DIALECT
            C->>M: 返回方言限制
        else 候选未通过检查或预览失败
            S-->>C: INVALID
            C->>M: 在纠正预算内反馈原因，模型可解释、追问、补查或重提
        else 通过本轮核对
            S-->>C: 返回预览状态、允许展示的原因和本轮取得的表列与关联依据
            C-->>E: 立即展示已核对的建议及其依据
            opt followUp 为 true
                C->>M: 回传工具结果
                M-->>C: 解释本次建议
            end
            C-->>E: 返回本轮终态，保留已确认建议
        end
    end
```

服务端按[实际执行引擎](../../core/core-backend/src/main/java/io/dataease/ai/dialect/AiQueryDialect.java)选择方言。跨源使用 Apache Calcite，单源直连使用原生方言，Excel 和 API 等导入源使用配置的数据引擎。[单源插件](plugin-dialect.md)可声明基础方言，也可按注册的定界符和授权物理表生成建议。大小写折叠规则不明时，按元数据原名逐段加定界符。无法核对标识符、内置方言未适配或插件声明无效时，工具返回 `UNSUPPORTED_DIALECT`。详见[场景指令](../../core/core-backend/src/main/resources/ai/prompts/editor-dataset-sql.md)。

两个编辑器可以直接起草常规投影、筛选或算术。涉及专有语法、版本差异、易算错的口径或方言报错时，先复用本轮已取得的资料。已知当前方言的专题 ID 可直接用 `read_dialect_guide` 读取。用 `list_dialect_topics` 检索专题时，可用空格组合业务关键词、函数名和别名。优先展示精确匹配的专题 ID、完整短语和命中更多完整词的专题。不同专题可分别命中所查函数或运算符。标题、章节、行内代码和读取条件帮助排序。按目录 ID 读取时返回该专题全文。遇到 `UNKNOWN_TOPIC` 时先核对已有目录，需要更多线索再换词或翻页。

`read_sql_guide` 提供 DataEase 的粒度、关联及参数等示例。`monthly` 会按方言能力附带 `date` 专题或月份表达式示例。已有资料足够区分跨年同月时，无需再次请求日期专题。

在 [内置方言目录](../../core/core-backend/src/main/resources/ai/prompts/dialects) 的 `<执行引擎类型小写>/topics/<id>.md` 新增 UTF-8 文件即可发布一个专题。ID 以小写字母开头，可含小写字母、数字和短横线，最长 96 字符。首个非空行写 `# 标题`（最多 128 字符），下一非空行写 `> 何时读`（单行，最多 384 字符），随后写正文。每篇最多 8 KiB，函数的别名也可通过正文检索。已有按月 SQL 模板使用同方言目录的 `month-bucket.sql` 表达式，日期正文以 `{{month_bucket}}` 引用。

多个产品选用同一篇时，把完整 Markdown 放在 `shared/<id>.md`，选用它的产品在各自的 `topics/<id>.md` 中只写一行 `{{shared}}`。

有产品差异时，把共同规则或示例放在 `shared/mysql/<名称>.md` 或 `shared/pg/<名称>.md`。各库保留自己的专题 ID、标题和读取条件，在正文中用独占一行的 `{{shared:组名/名称}}` 引入对应片段，紧接着写本库的限制或补充。不同 ID 的专题可以引用同一段。片段只写可直接阅读的内容，按一层展开。选用范围由各篇的引用决定。修改前搜索引用位置，核对所有使用它的产品。

例如 MySQL、MariaDB、TiDB 和 MongoDB BI 的 `month-bucket.sql` 均写 `{{shared:mysql/month-bucket}}`，共用同一份 SQL 表达式。StarRocks 自己提供月初日期表达式。宿主先组装专题，再按当前产品展开 `{{month_bucket}}`，因此共享段落也能使用各库的年月表达式。

版本或兼容级别命中 `variants/<条件>/<id>.md` 时，使用该版本的同 ID 专题，里面也可引用片段。未命中时沿用产品的基础专题。组装后的完整专题遵守 8 KiB 限制。两个编辑器检索和读取的都是展开结果。插件声明基础方言后也能取得完整专题，仍可用自带专题按 ID 覆盖。[字符长度共享正文](../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/string-length.md) · [选用产品和资料基线](../../tests/ai-service/dialect-coverage/README.md#跨数据库复用专题) · [方言回归](../../tests/ai-service/EditorDialectProfileRegression.java)

专题按离线阅读编写。把函数签名、版本条件和示例结果直接写在正文中。厂商手册链接及核对日期放在运行时资源目录之外的[资料对照表](../../tests/ai-service/dialect-coverage/README.md)。

数据源插件作者可随 JAR 交付独立方言、复用已有方言或替换特定专题。SQL 编辑器和计算字段抽屉使用同一份注册资料。[插件方言接入示例](plugin-dialect.md)

新增内置方言或插件专题时，开发验收分别核对检索命中、参照专题后的实库结果，以及真实模型面对自然提问时的查阅行为。[助手方言专题验收](../development/validation.md#助手方言专题验收)

图中的 `propose_sql` 属于正式编辑器的 `dataset-sql` 场景。服务端只允许单条只读查询，检查危险调用、物理表来源和命名空间。作者点名、草稿引用、本轮检索命中或上轮同目标读取过的表，经本轮授权目录核对后即可使用，无需先读取全部字段。若物理表超出范围、来源不明、存在歧义，或无法确认查询只读，服务端会在执行前拒绝该查询。

内置数据源和插件遵循相同的表名规则。单源查询（含导入源）中，字段工具返回非空 `namespaceParts` 时，助手按执行方言逐段引用库名或 schema，再单独引用表名。未取得限定名时不猜测。显式写出的限定名必须与当前节点一致。物理表目录未配置限定名时，可直接引用表原名。跨源模式只写物理表原名，由 DataEase 绑定命名空间。

单源 SQL 省略已配置的限定名时，服务端在执行预览的连接上核对默认库或 schema 与配置是否一致。需要先探测输出字段时，也在执行探测的连接上核对。对于导入源，服务端使用承载导入表的数据引擎的连接进行核对。PostgreSQL 还需确认未限定的表名会解析到目标表，避免系统对象或临时表遮蔽同名业务表。仅有插件的 schema 配置无法证明它是连接默认值。无法确认目标表时，助手须补全表引用。

已读字段为作者提供建议依据。服务端按需从查询中提取有把握的字段与关联，缺少字段说明时仍可预览。日期单位、函数、字段和别名解析、通配符展开、类型及分组是否合法由实际查询引擎判断。

#### 跨源检查

开启跨源开关后，即使画布只有一个数据源，也按 [ProviderFactory.isCalciteDatasource](../../sdk/extensions/extensions-datasource/src/main/java/io/dataease/extensions/datasource/factory/ProviderFactory.java) 检查。Elasticsearch（ES）和插件数据源仅支持单源。SQL 编辑器检查当前节点，计算字段和数据集预览检查整棵关联树。

- 运行 SQL、校验公式或预览数据集时，提示指出不支持跨源的数据源，本次查询和并行总行数查询均不执行。提示本身不清空已有预览结果。选择数据源、切换模式、拖拽和保存不受影响。
- 两个助手在创建会话时检查已授权的数据源。不支持跨源时，对话区说明原因和处理方式，保留历史问答、上下文、建议、引用和输入。调用记录显示「请求未受理」和 `cross_unsupported`，不调用模型或生成建议卡。

#### 单行预览

助手复用 SQL 编辑器的参数处理、方言转换和 [Provider](../../sdk/extensions/extensions-datasource/src/main/java/io/dataease/extensions/datasource/provider/Provider.java) 选择逻辑，在查询外层限制一行，不改写草稿、不保存结果、不写手动运行记录。手动「运行」最多预览 100 行。聚合、排序仍可能扫描大量数据。

- 直连查询先转换分页模板，再插入候选 SQL。需排序才能分页的方言先读取输出字段。跨源常量查询没有 `FROM` 时跳过表名限定。重排 `WITH` 和转换反引号时保留字符串内的空格和反引号。
- 助手检查危险调用，在参数展开后及每次提交查询前核对单条只读语句，并传递执行期限。
- 支持显式只读事务的内置连接在结束时回滚。跨源查询在对应物理连接上设置事务。Impala 跳过 JDBC 只读切换，其他直连 JDBC 查询在驱动支持时设置只读提示，结束后恢复。
- 驱动无法设置只读时，助手记录警告，在同一连接上继续单行预览。只读事务指令失败时先回滚。认证或权限拒绝、连接故障、超时及回滚失败仍会中止预览。校验结果以实际查询为准。
- ES 通过标准 SQL 端点预览无需绑定参数的直连查询。其他跨源连接和插件复用各自的查询实现。

#### 参数缺值

模型可见系统变量的显示名。参数配置按提问时的数据源、模式和草稿固定，仅供服务端绑定。应用建议时按名称和大小写保留参数。无参数时草稿版本只包含 SQL，有参数时不能关联缺少参数快照的后台任务。

助手沿用编辑器的参数解析和预览逻辑。打开会话时，编辑器通过可选的 `systemVariableIds` 传入显示名到标识的映射，服务端在预览副本中转换名称，按当前身份解析系统变量。模型只从变量列表获得显示名。

- 普通参数有默认值时按设置绑定，缺值时按编辑器规则跳过对应条件。缺值的可选 `$DE_PARAM{...}` 块按真处理，与其他条件用 `OR` 连接时可能使整组为真。
- 预览成功且实际跳过了条件时，工具返回 `reason=parameters_skipped`，建议卡和过程提示该条件未验证。保留建议原文中的参数和系统变量显示名，应用时不写入预览值。
- 混用两种参数写法、参数名为空、系统变量无法识别或可选条件没有参数时，返回 `INVALID / parameters_invalid`，由模型修正重验。

#### 预览诊断

SQL 建议、手动运行追问和计算字段共用[预览异常分类](../../core/core-backend/src/main/java/io/dataease/ai/support/AiPreviewFailure.java)。先核对执行阶段，再检查业务错误码、异常类型、SQLState 和实际引擎的错误码。

- 认证或权限拒绝时停止交付。JDBC 取连接、Calcite 向物理池借连接、计算字段读取数据库版本或 ES 连接失败时，不把连接信息当作查询报错。
- 连接失败、预览超时、事务恢复失败、分页模板转换或参数绑定异常时，SQL 工具返回 `INVALID / preview_failed`。模型根据原因判断能否修正重验，无法修正时说明限制，不要求作者手动执行确认。
- 引擎拒绝查询时，即使错误码未知（`VALIDATION`），也反馈可披露的原文。手动跨源查询读取结果行失败时保留驱动异常链，能确定引擎时使用其错误码。ES 仅从查询接口的 HTTP 400 响应提取诊断。

`databaseError` 按顺序保留多行报错和 JDBC 后续异常（`getNextException()`），合计最多 512 个字符。排除连接凭据、内部配置、系统附加的执行 SQL 和堆栈，跨源内部别名替换为 `<schema>`。没有可用详情时只反馈失败事实和已知类别。

引擎回显的业务值（含 `DATA` 类转换错误）可能进入模型请求、手动预览凭据和审计记录。程序不猜测或遮蔽这些值，也不另外发送异常对象、查询结果行、绑定参数或系统变量的值。建议卡和历史工具摘要不保留具体报错。

两个助手在预算内补查、修正并重验，或解释已知原因、已尝试的修正和剩余限制。跨源错误要区分候选内容与执行器附加的定界符、表前缀、分页和排序。不能用单源结果代替跨源预览，也不要求作者重复运行或回传错误。

#### SQL 建议的交付条件

| 工具结果 | 交付行为 |
| --- | --- |
| `PREVIEW_PASS`、`NO_PREVIEW_ROWS` | 本次查询成功，分别表示取得一行或没有样本。建议可应用。 |
| `INVALID` | 检查未通过或引擎拒绝查询。直连或跨源预览不可用时返回 `INVALID / preview_failed`。纠错次数耗尽也不交付失败候选。 |

旧记录保留 `NOT_RUN`。无法识别的校验结果在界面中不可应用。

若单源 SQL 省略了已配置的限定名，且在确认目标表之前发生数据源连接失败或超时，工具返回 `INVALID / namespace` 和 `expectedTableReference`，并在 `reason` 中保留 `CONNECTION` 或 `TIMEOUT`。这表示核对未完成，不能据此判定表名错误或越权。该建议不可应用。[预览与错误分类](../../core/core-backend/src/main/java/io/dataease/ai/scene/sql/DatasetSqlValidation.java)

通用 `sql` 场景注册了另一个同名工具，使用静态校验器的 `PASS` 作为可应用条件。[建议核对](../../core/core-backend/src/main/java/io/dataease/ai/scene/sql/DatasetSqlProposal.java) · [依据提取](../../core/core-backend/src/main/java/io/dataease/ai/scene/sql/DatasetSqlEvidence.java) · [通用 SQL 工具定义](../../core/core-backend/src/main/java/io/dataease/ai/tool/sql/AiSqlTools.java)

只读工具返回 `INVALID` 且无需保留失败候选时，模型可补充依据，用新调用编号重提。例如先检索超出本轮范围的表，再按相同参数申请读取。限定名有误或省略后无法确认目标表时，工具提供按当前方言逐段引用的 `expectedTableReference`。服务端按新证据重新校验。

模型纠错受次数、请求预算和期限约束，与技术故障重试分别计数。需保留的失败候选和可能有副作用的调用仍受重复调用限制。

## 数据集计算字段助手

作者只问含义时，助手可以直接解释本轮引用的公式。正文中的完整示例可复制，可能未经校验。生成或修改公式时，模型通过 `propose_calc_field` 提交候选。建议卡按工具结果提供操作，正文中的说法不改变校验状态。作者可以只收到卡片，也可以同时看到说明。

两个编辑器按 `/ai/availability` 显示助手入口。提问时，服务端检查数据源读取权限、已有数据集的管理权限或新建数据集的目标目录权限。画布须由物理表或自定义 SQL 节点组成一棵关联树，并通过[跨源检查](#跨源检查)。

助手只使用当前可见且允许引用的字段。表说明和字段说明分别优先采用数据集草稿中的内容，AI 生成和人工保存的说明都可以使用。只有对应说明整体为空且能核实物理表来源时，才回退到该数据源的登记说明。例如，草稿里已有字段取值含义但缺少表说明时，沿用草稿中的字段定义，只从数据源补充表说明。自定义 SQL 输出和计算字段使用数据集自身定义。读取过程不会写回说明。

### 两个助手和手写公式的校验边界

数据集 SQL 助手与计算字段助手共用[危险调用检查](../../core/core-backend/src/main/java/io/dataease/engine/utils/SqlExpressionGuard.java)和受控的单行查询入口。DataEase 先确认授权范围、输入结构和只读要求。能安全提交的查询由当前引擎判断函数、参数数量、类型转换和方言语法。不能确认执行边界时停止自动执行。具体入口各自处理 DE 的引用和参数。

- 自定义 SQL 是完整查询，按上节规则核对目标表、命名空间、SQL 参数和只读性。函数与类型检查不依赖方言资料是否齐全。
- 计算字段是查询中的一个表达式。助手按当前可见的 `fields[].reference` 绑定字段与本字段参数，手写公式按编辑器传入的 ID 核对引用。每条公式只能直接使用自己声明的参数。引用其他计算字段时，按被引用字段的声明核对其参数。图表可以覆盖已声明参数的值。两者以及图表校验和查询构造共用[计算字段校验器](../../core/core-backend/src/main/java/io/dataease/engine/calc/CalcFieldValidator.java)。服务端对解析副本检查单个表达式的边界，拒绝未绑定的列、未知引用、子查询、注释、语句拼接和危险调用。除绑定引用外，保留原表达式的大小写、空白和字面量。文本常量还需遵守[编辑器占位符约束](../../core/core-backend/src/main/resources/ai/prompts/editor-calc-field.md)。
- 例如 `CASE WHEN [状态] LIKE '%取消%' THEN 0 ELSE CAST([单价] AS DECIMAL(18,4)) END` 中的条件、类型和精度随表达式提交。普通零参数函数也可进入预览。结构解析无法确认边界时，即使某个数据库可能接受该写法，也不直接拼入查询。

手写公式和助手建议都可以使用数据源的原生函数。例如在支持该语法的引擎上，`TIMESTAMPDIFF(HOUR, [开始时间], [结束时间])` 中的 `HOUR` 保持原样，两个时间字段仍要按引用规则绑定。关闭助手不影响手动预览和保存。

像 `HOUR` 这样单独作为函数参数的单词可能被解析成列名。对于同时带有其他值表达式的普通函数，服务端按内层查询实际输出的列名核对这些参数。编译时逐项记录输出名，有别名时记录别名，直接输出物理列时记录物理列名。内置数据源和插件共用这一规则。例如，物理列名为 `hour`，内层将它输出为 `f_123` 时，参数 `HOUR` 与它没有冲突。直接输出 `hour` 时，两者重名。

核对时忽略大小写。参数与输出列重名、使用内部别名（如 `s_a_11`）或无法确认完整输出范围时，仍拒绝这种写法。

手动预览、保存校验和助手都在编译前恢复已有字段的输出别名。即使草稿省略了别名，仍以已保存的名称为准。新字段沿用原有的别名生成规则。

列权限会改变助手可读的字段。服务端在裁剪画布前按编译器的命名规则记录原画布已勾选的输出名，仅用于检查重名。例如，原画布输出了受限列 `hour`，助手复核含 `HOUR` 的公式时，和手动校验、保存一样拒绝重名参数。原画布未勾选该列时，它不参与重名判断。若已勾选的存量计算字段也被禁用或脱敏，服务端仍检查其中的独立参数。受限字段和公式不会进入模型的字段列表或助手预览查询。

独立保存图表计算字段时，服务端沿实际引用链逐层校验数据集和图表公式，每层只能使用自身声明的计算参数。只有当前公式或其依赖包含独立参数时，才在写事务开始前编译一次查询，核对全部相关参数。图表取数时，仍根据当次实际查询的输出列重新校验。这些检查在关闭助手后同样生效。

服务端不按函数、单位或参数位置改写公式。直连与跨源的执行引擎可能支持不同的写法，整数相除的结果也可能不同。需要换算为天并保留小数时，可用 `/ 24.0` 并核对实际预览值。执行引擎拒绝语法时，手动预览返回错误，助手按[预览异常分类](../../core/core-backend/src/main/java/io/dataease/ai/support/AiPreviewFailure.java)处理可修正的错误。

计算字段用作行权限条件、图表自定义筛选或外部筛选时，查询构造会将整条公式用括号括起，再和筛选值比较。公式中的 `AND`、`OR` 只影响字段本身的值。直连和跨源查询都遵循这条规则。

### 计算字段预览与应用

助手在草稿副本中核对其他字段、SQL 节点和引用链，复用编辑器的查询构造。未保存的 SQL 节点通过输出字段核验和执行前检查后，也可以用原 SQL 和参数校验公式。候选与常量对照共用[单行预览](#单行预览)保护。手动校验和保存的预览行数、权限流程不变。

- 明细预览成功时，`NULL`、空文本和零行均可应用。零行提示没有样本。
- 助手和手写编辑器只对校验目标展开后的公式按完整函数名识别聚合。其他字段沿用普通查询规则。`BIT_COUNT` 和 `bitCount` 会实际执行。`COUNT` 等聚合公式在明细预览中整式替换为占位值，函数签名、类型和语法仍需在图表实际分组粒度下核对。
- SQL 节点的输出凭据只能确认可绑定的字段。依赖的 SQL 节点无法自动预览、事务恢复失败或执行器无法提供单行预览时，助手返回 `PREVIEW_FAILED`，不生成可应用建议。模型根据原因尝试修正或说明限制。

生成、修改或复核当前公式时，如果目标公式自身的独立参数与输出列冲突，助手在执行查询前返回 `INVALID / invalid_formula`。同批还有备选公式时继续校验下一条。需要模型纠错时，工具反馈会提示换用当前方言支持的等价表达式，并保留单位、精度和取整方向。该提示只发给模型，不含列名、字段 ID 或权限信息。普通字段引用错误不附加这条提示。

草稿无法确认完整输出列时，独立参数被拒绝后收到相同的反馈，避免通过提示差异推断受限列名。若冲突来自其他字段或引用的存量公式，返回 `PREVIEW_FAILED / dataset_preview_failed`，暂停同批备选，不向模型披露冲突列的名称。

若查询已经执行且引擎报错可能与公式有关，助手在同一画布上只把目标公式换成常量 `1` 复检。按[预览诊断](#预览诊断)反馈实际报错，失败候选不可应用。

- 常量预览成功（`DETAIL_PASS` 或 `NO_PREVIEW_ROWS`）时，返回 `INVALID / formula_execution_failed`，附上可披露的候选报错。
- 常量预览也失败时，返回 `PREVIEW_FAILED`，反馈对照查询的原因和可披露的报错，不能据此判定公式有误。
- 认证、读取权限、连接或超时问题直接提示对应原因。例如 ES 返回 401 时检查账号凭据，403 时检查读取权限。

点击「应用」回填公式草稿。新字段可采用建议的名称、维度或度量分组及数据类型，作者手动设置的属性优先。已有字段保留原属性。点击「确认」更新数据集草稿，保存数据集后生效。[计算字段编辑器](../../core/core-frontend/src/views/visualized/data/dataset/form/CalcFieldEdit.vue) · [场景与预览校验](../../core/core-backend/src/main/java/io/dataease/ai/scene/calc/AiCalcFieldScene.java)

### 公式工具调用

同一次模型回复可以检索或读取多个方言专题。助手按顺序执行读取，将每份结果按调用 ID 返回给模型。如果回复中同时提交了候选公式，助手先返回资料，等模型参考资料后重新提交公式。重验编辑器当前公式的 `revalidate_current_formula` 需要单独调用。

复核针对发问时的编辑器草稿，即使 `currentExpression` 引用了另一份建议。只要求复核时说明结果和原因即可。作者要求修改时，模型用 `propose_calc_field` 提交完整公式并按实际结果纠错。追问历史校验时读取当时的记录。遇到同名字段，工具拒绝含糊引用并返回可用名称。模型按已有口径选择准确引用，仍无法判断时再问作者。

同一次回复中的调用全是 `propose_calc_field` 时，助手按顺序校验候选，仅在公式无效时尝试下一条。遇到可应用公式、字段歧义或画布预览失败时，跳过本批余项。若需继续回答，模型会收到各项实际结果和跳过标记。整批公式无效后再请求模型会占用一次纠错机会。[对话执行](../../core/core-backend/src/main/java/io/dataease/ai/engine/conversation/AiConversationManage.java)

### 从提问到校验和应用公式

```mermaid
flowchart TD
    Ask["作者要求生成或改写计算字段"] --> Scope["核对数据集和数据源权限<br/>准备当前画布、授权字段和计算参数"]
    Scope --> Mode{"数据源支持当前模式？"}
    Mode -->|否| Refused["说明跨源限制，保留输入和历史"]
    Mode -->|是| Propose["模型按需读取方言资料<br/>通过 propose_calc_field 提交候选"]
    Propose --> Bind{"公式结构和字段绑定有效？"}
    Bind -->|字段有歧义| Clarify["返回可用引用，仍有歧义时询问作者"]
    Clarify -->|能确定引用| Propose
    Bind -->|结构或引用无效| Repair["返回 INVALID<br/>允许模型纠错或尝试下一候选"]
    Repair --> Propose
    Bind -->|通过| DraftCheck{"其他预览字段及权限检查通过？"}
    DraftCheck -->|否| Failed["报告预览失败或访问错误"]
    DraftCheck -->|是| Automatic{"整份投影能自动预览？"}
    Automatic -->|否| Failed
    Automatic -->|是| Preview["在草稿副本上执行共用预览，最多返回一行"]
    Preview -->|成功| Success["建议可应用<br/>区分明细成功、零行和聚合占位"]
    Preview -->|疑似公式错误| Probe{"同一画布换用常量 1 能否预览？"}
    Probe -->|能| Repair
    Probe -->|不能| Failed
    Preview -->|预览不可用、连接或权限等错误| Failed
    Success -->|点击应用| Apply["复核权限和草稿版本<br/>回填公式草稿"]
    Apply -->|点击校验| Verify["手动执行共用预览，最多返回 100 行"]
    Apply -->|点击确认| Canvas["更新数据集草稿"]
    Canvas -->|保存数据集| Saved["持久化计算字段"]
```

复核当前公式时，`revalidate_current_formula` 从发问时固定的草稿进入公式绑定和预览流程，返回校验结论。

## 目录与扩展位置

后端根目录为 `core/core-backend/src/main/java/io/dataease/ai/`，按执行机制、具体场景、可复用工具和 HTTP 入口区分：

```text
ai/
├── engine/
│   ├── conversation/  # 会话管理与场景扩展接口
│   ├── runtime/       # 模型执行、传输、准入、提示词约束、工具协议与恢复
│   └── task/          # 后台任务、调度、租约与结果投递
├── scene/
│   ├── calc/          # 计算字段引用绑定、访问范围与数据集预览
│   ├── datasource/    # 数据源表关联发现与语义补全
│   ├── sql/           # SQL 上下文、工具选择与建议结果
│   └── structure/     # 受控结构说明、结构快照与资源互斥验收
├── tool/
│   ├── datasource/    # 授权元数据读取、表/字段及选中结构工具
│   └── sql/           # SQL 静态校验与建议工具、校验器生命周期
├── configuration/    # AI 设置、模型配置、发现与连接测试
├── security/
│   ├── identity/      # 身份、部署许可与后台身份作用域
│   └── credential/    # 密钥材料、初始化、加解密与签名证明
├── audit/            # 执行审计、证据与缺口修复
├── retention/        # 审计及任务结果的留存清理
├── server/           # 既有 HTTP 入口
├── support/          # 跨模块错误码与异常转换
├── dao/              # 持久化实体与仓储
└── service/          # 既有 AI 基础服务
```

后端已取消笼统的 `manage/` 目录；类名暂时保留既有命名，Spring Bean 名、HTTP 路径和持久化格式不变。配置或安全能力修改应进入对应职责目录，不重新建立集中业务逻辑目录。`AiOutboundPolicy` 处理模型地址规范化和端点路径，随传输放在 `engine/runtime/`，不把它当作资源授权模块。

SDK 的 `AiOwnerContext` 统一位于 `sdk/common/src/main/java/io/dataease/ai/security/identity/`，身份安装仍为包内方法，只由经过校验的核心身份作用域调用。旧 `manage` 路径及兼容转发类已删除，主仓库与 XPack 消费者统一迁移到同一个类。本次是包路径变更，需要 SDK、核心和 XPack 配套重新构建与交付，不支持混用旧扩展二进制；HTTP 路径和持久化格式不变。

新增场景适配放到对应的 `scene/<业务场景>/`。对话场景通过 `AiConversationScene` 定义业务上下文、授权、允许的工具集合与结果；注册由 `AiConversationManage` 收集 Spring 场景 Bean 并按 `code()` 分发。可复用工具实现放到 `tool/<业务领域>/`，场景显式组合所需工具，不依赖另一个具体场景。

包名迁移后，本地开发应由 IDE 执行后端模块 Rebuild 再启动，或使用项目适用的干净模块构建；普通增量编译可能留下旧包的 Spring 组件。不要手改生成类或启动两个不同包下的同名旧/新组件。

## 场景与可复用工具

`AiTool<C>` 将工具定义、参数名、重试安全声明和执行实现绑定在一起，`C` 是服务端准备的类型化资源范围，不来自模型参数。工具执行统一检查参数形状、取消与截止时间；模型协议、累计预算、恢复、事件和审计仍由共享引擎负责。工具模块不依赖 `AiConversationScene` 或会话历史，也不从客户端接收身份和模型配置。

- `AiDatasourceTools` 提供经过既有 DE 权限链校验的资源列表、数据源版本、表和字段投影，并提供 `list_tables`、`get_table_fields`、`inspect_structure` 工具。SQL 与结构场景共用同一模块；内部直接使用类型化数据，不通过调用另一个场景并解析工具 JSON 复用能力。
- `AiSqlTools` 提供 `validate_sql` 和 `propose_sql`，共用 `tool/sql/AiSqlStaticValidator`。解析线程池由该 Spring Bean 管理并在销毁时关闭，不再由 SQL 场景持有。
- SQL 场景明确选择表、字段、校验及建议工具；未绑定数据源时不开放工具。结构场景只开放 `inspect_structure`，传入服务端绑定的选中表范围，保留结构指纹、历史快照兼容和资源互斥规则。
- `propose_sql` 负责返回静态校验结论；只有 PASS 才形成可应用建议、原编辑器及草稿版本绑定、确认应用等规则继续由 SQL 场景和既有应用入口负责。

工具存在或可注入不表示模型有权调用。引擎仍以 `scene.tools(context)` 的允许集合验证模型请求；scene 的执行分派只能选择该场景组合的工具，工具中的资源操作继续复核真实权限和版本。新增场景可复用现有工具，但必须准备自己的可信范围及授权，不能直接开放全部 Spring Bean 或绕过共享执行生命周期。

工具提取保留了原有工具名称、参数和持久任务上下文格式。`inspect_structure` 仍使用原有物理结构投影计算指纹，旧任务可继续校验。后端运行前重新构建当前源码以加载新的工具 Bean；SQL 校验器旧路径的内部 Java 使用方需要更新 import。

## 数据源表关联与语义后台任务

在数据源详情页，拥有该数据源管理权限的用户可以从「表关联」或「表与字段说明」发起生成。数据表入口面向具有类型的非文件夹数据源，包括 Excel 和 API。模型输入使用所选表的表名、字段名、类型和备注，语义补全还标明待填属性。两个场景都不读取样本行。

| 页面操作 | 选择范围 | 生成与确认 |
| --- | --- | --- |
| 表关联 → AI 发现关联 | 同一数据源的 2–30 张物理表 | 模型根据表结构返回最多 100 条证据最充分的等值关联。写入前重新读取表结构，核对两端表和字段，按表对及连接条件去重，调换左右表也视为同一关联。通过校验的新关联标记为「AI 生成」，有效时即可供查询使用。 |
| 表与字段说明 → AI 补全说明 | 已登记且当前可用的 1–30 张表 | 依据物理名称、类型和备注，逐表补全标记为待生成的描述、业务名称和别名。有效建议可以更新已有 AI 内容，缺少建议时保留原值。字段取值参考由人工维护。 |

表和各字段分别记录人工保存状态。用户手动保存后，即使清空内容，AI 也会在写入时跳过该记录。人工保存不影响其他表或字段继续补全。

两个场景由 `AiDatasourceMetadataScenes` 注册为 `AiBusinessTaskScene`，场景码分别为 `datasource-relations` 和 `datasource-semantics`。前端共用 `DatasourceMetadataAi.vue` 抽屉。业务接口为 `/datasource/metadata/{datasourceId}/ai/{kind}`，`kind` 取 `RELATION` 或 `SEMANTIC`。提交和查询均校验数据源管理权限。

抽屉用 POST 提交表名数组，查询参数 `submissionKey` 标识本次操作。任务按数据源和生成类型互斥。已有任务排队或运行时，同一类型的新操作会收到资源占用提示。两种类型可分别受理，共享后台调度容量。未收到明确回执时，抽屉只向原接口的 `/status` 发送 POST，携带原 `submissionKey` 和原顺序的 `tables`。查不到结果时继续核对，不自动重发。

关闭抽屉后任务继续执行。重新进入页面时，`POST /status` 携带 `includeLatest: true`，先查活动任务，再查本人在当前组织内同一数据源和任务类型的最近一次有效结果。本人发起的任务按 `taskId` 轮询，运行期间可重开抽屉查看。其他管理者只能查看共享占用状态。占用结束后刷新业务列表，完成提示仅发给发起人。

模型调用通过任务引擎的 `Execution.call` 发起，`Execution.write` 在同一事务内写入业务元数据和累计摘要。关联发现按批写入，摘要按新增和跳过的关联条数统计。语义补全按表提交，`written` 统计有更新的表记录和字段记录，`skipped`、`failed` 按表计数。部分表失败时，已提交的建议仍可在「表与字段说明」页核对。抽屉终态为 `SUCCESS`、`PARTIAL` 或 `FAILED`。

## 编辑器与数据源入口

数据集作者从自定义 SQL 编辑器或计算字段抽屉打开助手。数据源维护者从数据源详情的「表关联」或「表与字段说明」提交后台任务。

## HTTP 契约与事件

The shared SDK exposes `/ai/conversations`: `GET /resources`, `POST` to open a
context, the compatible synchronous `POST /{id}/turns`, and `DELETE /{id}`.
Streaming uses `POST /{id}/executions`, authenticated
`GET /{id}/executions/{execution}/events?after=N` and
`POST /{id}/executions/{execution}/stop`. All browser requests use the existing
Axios/security wrapper. Events include session/execution/context IDs, monotonic
sequence/cursor, text or safe terminal/error codes. Actual program tools emit a
typed TOOL payload with callId, registered name,
STARTED/RUNNING/SUCCEEDED/FAILED/CANCELLED status, validated parameters and a
safe result projection. Model text cannot create tool events. If the user stops
a running tool, it receives CANCELLED. A deadline or expired editor connection
lease gives the tool FAILED. Each terminal tool event retains the original call
ID and safe error code and precedes the execution terminal event. The Vue page
renders these as escaped text, separate from assistant text, and deduplicates
the same call through its progress states. The UI deduplicates cursor replay and
suppresses late old-generation responses. If stop finds an already completed
execution, the UI drains missing events before showing it as complete. Timeout,
unsupported capability, malformed response and permission failures use the
existing safe error translations.

通用 SQL 会话通过服务端上下文支持连续对话：普通追问复用当前会话；选择、切换或清空数据源，以及修改 SQL 草稿时，通过 `POST /ai/conversations` 的可选 `previousSessionId` 由后端续接已完成的文本/工具历史，并更新执行上下文快照。历史消息按范围记录原数据源，系统提示区分历史来源与当前目标；在开头唯一的 system 消息中提供本轮权威选择状态（NONE/SELECTED），明确对应本次请求的最新用户问题，短追问以此解释。普通流式、同步 turns 与工具调用均不在历史消息中间追加 system 消息，兼容要求 system 只能位于开头的模型接口。续接后的最新 user 消息使用服务端生成的 JSON 将 `currentTarget` 与原始 `userMessage` 绑定；模型按该状态解释短追问，重新读取请求需调用当前允许的工具，不能用旧回答声称已重新查询。用户输入始终作为字符串转义，不能覆盖服务端选择；完成历史仍保存用户原文，手动重试保留原任务请求快照。工具协议没有当前可用工具时显式发送 `tool_choice: none`，避免模型从历史工具消息推断仍可调用；后端继续拒绝任何未授权工具。该提示仅属于当前请求，不写入完成历史或改变历史范围索引；旧表信息不能被当成当前库的元数据或访问授权。工具定义、实际执行和新结果仅绑定当前目标；清空数据源后不提供资源工具，但保留工具调用及结果历史用于纯对话。旧结果仍绑定原目标，客户端不上传或拼装历史。续接必须同身份、同编辑器、同场景，来源未关闭、未过期、未退役且没有正在执行的请求。当前范围和历史涉及的资源范围在模型、工具及交付边界重新鉴权，重复资源范围合并检查，退役快照的旧结果及重试也保留历史资源鉴权信息；历史资源撤权或版本失效时拒绝继续使用并清理会话，不能通过切库绕过。身份/组织变化和显式结束仍清理会话，单次辅助按钮不参与聊天历史。续接保留原过期时间和累计轮次，不借更新目标延长会话或绕过轮次限制。需要独立会话的业务入口显式不传 `previousSessionId`；数据源变化本身不自动定义会话边界。旧客户端不传该字段时沿用原 Open 行为，新前端须配套新 SDK/后端；未改动 XPack 契约或实现。

## 共享 SQL 辅助能力与结果应用

`AiConversationScene` is the registered business boundary: `capability`, `resolve`, `authorize`, `tools(context)`, `execute` and `result` select reusable tools and retain authorized SQL context and typed result semantics. Metadata and validation implementations live in `tool/datasource` and `tool/sql`. These business operations do not require chat history or a polling lease; execution owners must perform their own identity/configuration checks and supply cancellation/deadline guards. The conversation HTTP execution lifecycle remains foreground and process-local. The persistent task owner supplies its own durable identity and lifecycle rather than extending this foreground lease.

Clients can request one-shot SQL assistance through `POST /ai/conversations/capabilities/sql.assist` with `scene`, `resourceId`, `editorId`, `sql` and `text`. No conversation ID or client identity is accepted. Its returned execution includes the bound `context`; the same JSON event/stop endpoints deliver actual model and tool increments. A one-shot activity never commits chat history and refuses follow-up turns. Finished one-shot activities release interactive capacity. At most ten terminal one-shot results per identity are retained, within the shared 200-activity/30-minute envelope; new admissions may evict the oldest terminal one-shot results. Running one-shot activities still count toward the existing four foreground activities per identity. These temporary results are not a background task/history service.

An empty datasource selection permits ordinary SQL explanations, with no resource tools registered. Requests requiring actual structure or SQL generation first require the user to select a datasource. Model tools cannot select or enlarge the target: extra datasource/identity arguments and unregistered capabilities are rejected. Selecting another datasource only affects the next request.

Completed event reads carry a typed `result`: `EXPLANATION`, or `SQL_SUGGESTION` with the exact candidate, explanation, original resource ID/name/revision, editor ID and source draft fingerprint. Both entry points use the same result projection. `propose_sql` runs the existing static validator; only a PASS proposal becomes applicable. Prose and fenced SQL remain explanation, and INVALID/UNSUPPORTED cannot become an applicable suggestion. The existing static-validation limits and no-execution/no-sample boundary still apply.

Generation never applies or saves SQL. An explicit `POST /{id}/executions/{execution}/check-application` checks ownership, current authority, resource revision, original context and draft fingerprint before returning the original completed suggestion.

## 身份与授权边界

Requests contain resource/editor input and the server-issued context version, never identity, model settings or client-supplied history. The SQL scene reuses the current datasource tree and existing datasource READ operation. Verified community mode follows the SQL business permission entry; licensed mode requires the original authorization provider and never falls back on denial or missing providers. Current actor, workspace/proxy, deployment revision and resource permission are checked before history reuse, every model send, every tool execution and result boundary, completed-history commit and every event delivery. SSE parsing and bounded private buffering use local terminal/deadline/lease guards; delivery/commit boundaries recheck resource authority and execution ownership while reusing the foreground attempt's accepted usage eligibility. Foreground execution configuration is fixed when each question is accepted; new questions resolve current settings and organization policy. Resource revocation permanently retires the session and clears buffered output/history; restoring resource access cannot revive it. User enablement is checked for each new foreground question/manual retry, not for every increment. Execution IDs are not bearer credentials.

`AiIdentityScope` 每次进入可信业务作用域时，从现有许可源重新验证部署模式及版本，并临时绑定该次验证结果到 `LicenseUtil`，供原有业务分派和插件检查使用。它不复制 HTTP 请求中的许可快照；离开作用域时恢复调用方原有许可状态，异常和嵌套调用同样恢复。社区作用域会隔离调用方遗留的有效许可；许可源不可用或版本不匹配时拒绝进入业务操作。

## 传输与协议

Streaming is an explicit feature opt-in and uses a runtime-owned detached handle created in the authenticated request. No Servlet RequestAttributes, transaction, request-bound model proxy or managed JPA entity enters its worker. It stays in the interactive admission pool. The existing Apache transport supplies DNS/URL rules, TLS, no redirects/retries/cookies, bounded workers, a shared connection pool and hard cancellation. It reads upstream SSE incrementally (UTF-8, CRLF, comments, multiline data, role-only and usage-only chunks). Tiny private/content packetization does not trigger full repeated datasource/model verification while parsing: fresh verification remains at each model send, response completion, history commit and authenticated event delivery. Text-only completion requires visible text, `stop` and `[DONE]`; tool-enabled steps additionally accept one complete `tool_calls` finish followed by `[DONE]`, even with no visible text. The dataset SQL editor accepts several calls in one reply and assembles argument fragments by call index. It runs authorized reads in sequence, searches registered descriptions first when both table searches are present, and sends one correlated result per call before asking the model to continue. A SQL proposal bundled with a read is deferred until the model has seen the results. The calculated-field editor also accepts independent reads and batches of alternative proposals. Background tasks accept one call at index 0. Each call requires a consistent id, type and name. Unknown calls, invalid arguments, truncation and unsupported finishes cannot start the requested tool. Provider-private string fields `reasoning_content` and `reasoning` are bounded and discarded, never delivered, included in history or logged. This standard Chat Completions TOOL capability does not replay private reasoning or opaque signatures; models requiring that continuation are unsupported until a separately verified narrow protocol adapter exists. The synchronous path also rejects SDK-normalized `LENGTH` truncation.

## 取消、租约与会话

执行期限从真正开始运行时起算，审计总耗时从受理起算。
停止、关闭会话或关闭应用会中止本次工作及上游 HTTP；每轮在终态或故障回收时释放名额。
每秒的扫描也会处理阻塞读取期间的执行到期和会话过期。

通用 SQL 场景的读取租约为 15 秒，由鉴权的进度读取续约。
租约过期会取消执行、移除会话历史并释放名额。
两个编辑器的[单轮回答](#单轮回答)断联宽限为 30 秒，[编辑器会话](#编辑器会话)的失联回收期限为 5 分钟。
宽限到期后，在原会话有效且仍有权限时，作者可以查看已有内容并主动重新回答。

会话保存在服务进程内。通用入口沿用固定 30 分钟期限，两个正式编辑器按上文的绑定规则回收。每个进程有 200 个名额，每个身份最多同时占用 4 个会话名额。一个正式编辑活动的各轮上下文在两处都只计一次。其他入口仍按原规则计数和回收。达到上限时拒绝新开，已有编辑活动可以继续。每个会话最多完成 50 轮，同一会话拒绝并发执行。通用入口只将成功轮次写入模型历史，正式编辑器还保留中断状态及当时可见的内容。

内存用量还取决于保留的轮次。正式编辑器共享最多 50 次回答的步骤记录（含停止和重试），在活动期间保留可用建议及对应执行快照。200 个编辑活动都用满时可保留至多 10000 次回答，另有少量未执行快照。首个上下文用于核对开场请求，当前绑定用于重连。继续打开上下文时会清理更早已退役、未执行且未绑定的中间快照。追问的打开键和提交键随对应快照保留，清理后原请求依赖的上下文已退役或失效，不能重建该轮。可独立创建会话的请求仍使用原有有界幂等记录。

通用 SQL 场景保留成功轮次完整的工具调用与结果。兼容同步入口可根据草稿解释 SQL。读取当前表列、报告静态校验结论或提交可应用的 SQL 需要本轮提供相应工具，常规增量入口具备这些工具。同步接口拒绝包含 TOOL 历史的会话。数据集编辑器把工具记录保存在对应执行上，追问时按需读取历史依据。

## 工具注册与元数据读取

The core-only typed conversation capability is opt-in; no Spring AI automatic tool callbacks, native WebClient or arbitrary provider extensions are enabled. A scene registers strict string business arguments and executes only within the server-owned context. The two editor proposal tools also accept the optional boolean `followUp` for delivery. `list_tables` takes `{}`; `get_table_fields` takes only `{ "table": "exact returned table name" }`. These metadata tools accept neither identity, workspace, datasource, SQL, URL nor credentials. The shared datasource tool module freshly checks the original current datasource tree and READ operation, invokes `DatasourceApi.getTables` using only trusted datasourceId, and invokes constrained `getTableField(DatasetTableFieldRequest)` only after exact table membership.

通用 `sql` 场景的 `list_tables` 返回表名和备注。目标表已登记且可用时，`get_table_fields` 返回物理结构 `structure` 和按当前字段名匹配的说明 `fieldSemantics`。每条说明保留人工保存标记 `confirmed` 和取值参考 `valueReferences`。历史结果中的集合名为 `confirmedFieldSemantics`，不能据此判定整组说明都经过人工确认。未登记或不可用时只返回物理结构。正式 SQL 编辑器的同名工具按上文的实时字段匹配规则返回建议依据。

Existing metadata operations may open a datasource connection and perform their existing zero-row metadata statements; model candidate SQL, preview/sample paths and direct Providers are never called. Current metadata is capped at 256 tables/fields, names 256 characters, comments 512 and field types 128; oversized structures fail explicitly rather than silently truncate.

## SQL 静态校验

本节仅描述通用 `sql` 场景。数据集编辑器的 SQL 助手和计算字段助手采用[受控查询预览](#两个助手和手写公式的校验边界)。

`validate_sql` and `propose_sql` take exactly `{ "sql": "whole candidate SQL" }`. It parses the whole input using existing JSqlParser 4.9 and reads current authorized metadata for the exact referenced table through the same `getTables` / `getTableField` path. It never calls candidate SQL execution, preview, EXPLAIN or Provider paths. Results contain `status`, safe `code` / `message`, and an explicit `scope`; invalid/unsupported candidates are normal tool results returned to the model for correction. The tool summary shows the program verdict independently of tool execution success and model prose. PASS only means supported syntax, statement type and authorized references were checked; database execution, type coercion, SQL mode, case-folding and data values are not validated.

The deliberately narrow subset is MySQL, one SELECT from one exact-case table, explicit real column projections with optional simple aliases, optional WHERE comparisons (`=`, `<>`, `!=`, `>`, `>=`, `<`, `<=`) joined with AND/OR/NOT and parentheses, and ORDER BY real columns ASC/DESC. Simple unquoted names or MySQL backticks are accepted; string literals use single quotes and doubled apostrophes. Output aliases are declarations, not metadata columns. Known unknown references return INVALID; ambiguous case, unsupported syntax or parser failure return UNSUPPORTED. Comments (including executable/version/hint comments), other quoting/escapes, schema/catalog/dblink qualifiers, multiple statements, writes/locks/INTO, star, functions, subqueries, CTEs, joins, aggregates, windows, variables, parameters, LIMIT and unknown AST nodes/properties cannot pass. Literal text containing semicolons/comment markers remains a literal. Other datasource dialects return UNSUPPORTED before metadata reads.

Static parsing is bounded to 8192 UTF-16 units, 4096 lexical units, 24 parenthesis levels, 128 projections and 512 expression nodes / depth 24. At most two parser workers exist per scene, with no queued tasks; a saturated parser refuses work. Each parse has at most 750 ms, capped by the shared round deadline, with no complex-parser fallback. Stop/deadline are checked before, throughout lexical/reference traversal, after parsing/metadata and before result delivery. The parser interrupted flag is always set on exit; interruption/timeout are execution failures, not successful SQL verdicts. Parser cancellation is cooperative and does not promise forced thread termination; bounded workers and input/depth limits contain residual work. Workers expire when idle and shut down with the scene.

## 预算与资源边界

数据集 SQL 和计算字段助手按单条工具结果检查 32 KiB 上限。每次发送时，完整请求连同此前的工具结果一起检查输入长度和 4 MiB 报文上限。辅助读取超限时，该步骤保留失败记录，模型收到 `TOOL_RESULT_LIMIT`，可缩小范围补查或使用已有依据继续。超限内容不作为建议依据。正式建议、公式复核和完整请求超限仍按原规则处理。

Exact repeated registered-name/normalized-arguments requests and reused call IDs terminate the loop. New installations default to following the model: `maxInputChars=0` disables the optional character quota and `maxOutputTokens=0` omits both output token parameters. This delegates capacity/defaults to the provider; it does not discover a model's context or output capacity. Existing saved positive settings remain explicit limits. A custom positive output limit B applies to each model send, including retries. Reported completion usage must be nonnegative and, when B is positive, must not exceed B. The provider remains responsible for enforcing its own context/token limits, including private generation. `finish_reason=length` is reported as `response_truncated` in synchronous, plain streaming and tool streaming paths; the UI retains partial output as incomplete, with no hidden retry or budget increase.

The configuration page accepts positive integers and K/M suffixes (case-insensitive; K=1024, M=1048576), as well as the explicit follow-model option. Input is counted in characters, not model context tokens. Setting an output limit of 64K sends 65536 for each model call. Following the model does not remove the transport/memory, timeout, concurrency or step bounds below.

Every typed model request conservatively counts the entire serialized JSON in Unicode code points against a positive maxInputChars (including JSON structure/escaping, definitions, complete history, IDs, arguments and results), plus the existing 4 MiB request bound. This is deliberately stricter than text-only counting. Across all model steps, raw response bytes are capped at 4 MiB, SSE data frames at 20,000 and generated text/private/arguments at 256 Ki UTF-16 units; when B is positive, per-step generation is additionally capped by B ×16. Arguments are at most 8192 characters and shallow, exact JSON objects (parser nesting bound 12); each serialized tool result is at most 32 KiB UTF-8 and 32 Ki UTF-16 units. The generic SQL conversation and background tasks also cap cumulative results at 32 KiB UTF-8. The same run deadline and consumer lease cover every step, queue wait and metadata read. Its transport completion schedules the next step directly and never blocks a parent waiting on a child in the fixed HTTP pool. Cancel propagates to the current request/task; existing DE driver metadata I/O retains its own finite resource timeouts, and results arriving after cancel/deadline/permission loss cannot reach events, another model step or history. At most 50 execution terminal records are retained per session; starting another execution discards prior terminal text/event payloads, while the UI retains its displayed bubbles. Only the latest execution retains at most 20,000 text/tool events and 256 Ki UTF-16 text units; the raw upstream response is capped at 4 MiB and a frame/line at 64 Ki characters. A positive configured token parameter is sent to the provider, and reported completion usage exceeding it fails. The local character envelope bounds a noncompliant provider but is not an authoritative tokenizer for arbitrary compatible models. No persistence or cross-refresh recovery is provided. Idle sessions whose close notification was lost expire at the fixed session TTL. Multiple instances need routing to the owning process.

## 独立持久后台任务

共享后台任务通过 `/ai/tasks` 提交。调用方离开页面后，已受理任务继续运行。结果和待投递消息默认保留 7 天，后端在读取时核对身份、资源权限和有效期。

`POST /ai/tasks` 接收 `submissionKey`、`capability`、`scene`、`resourceId`、`editorId`、`sql`、`text`，可选 `origin={sessionId,contextVersion}`。服务端验证原会话身份、场景、编辑器、资源及版本，客户端不能指定任意结果接收会话；无 origin 的旧七字段幂等指纹保持兼容。同一身份下，同次提交重发返回同一个持久任务；同键不同输入拒绝，修改输入应使用新键创建新任务。`GET /ai/tasks` 只列本人进行中任务，`GET /ai/tasks/{id}` 返回当前尝试的状态、固定模型版本及经当前资源权限复核的结果。所有 Long 任务/尝试 ID 以字符串传输。`POST /{id}/cancel` 先持久撤销执行归属，再停止本地模型工作；它只返回不含资源、模型或结果的安全状态投影。完成先胜出时仍返回已完成状态，受保护结果须单独经过 GET 的权限复核。`POST /{id}/retry` 接收 `retryKey` 和 `expectedAttemptId`，仅对 FAILED/CANCELLED/INTERRUPTED 创建下一尝试；重复相同操作只创建一次，复用键却改变原尝试拒绝。重试不会修改原任务输入。

即使关闭 `ddl-auto`，启动迁移也会补齐缺失的任务表、尝试表、节点表及其唯一索引和调度索引。必要输入、服务端身份/资源上下文和有界最终结果持久保存，普通响应不暴露内部身份快照、凭据或 fencing。JSON 长字段使用字符 JDBC 类型，不依赖 PostgreSQL OID 大对象流。实例沿现有 Snowflake 约定配置不同 `dataease.machine-id`。

后台调度记录真实用户 UID、单调递增的受理顺序和固定的等待期限。AI 服务设置的可选 `taskScheduling` 组使用既有配置权限、字段校验和 rowVersion 冲突处理：`maxRunning=5`、`maxQueued=200`、`maxQueuedPerUser=20`、`maxWaitSeconds=1800` 为默认值。后台运行槽覆盖整个 RUNNING 任务。领取、读取数据、工具、模型续调和重试等待都受同一个名额和执行时限约束。所有节点用元数据库协调后台容量。

所有节点共用 QUEUED/RUNNING 事实、用户轮转指针和受理顺序；用户内 FIFO 按受理顺序执行。个人待执行额度按真实 UID 跨适用组织/代理上下文计算，访问授权仍绑定原身份和组织。容量已满在持久受理前明确拒绝；相同提交重发优先返回原任务。开始前重新检查身份、资源权限及当前 AI/模型策略。调低容量不终止在跑任务，也不删除已受理队列，只暂停相应新增受理或启动，直到满足新上限。

等待期限在受理时固定，旧任务不随后续设置延长；等待超时转为 FAILED/queue_timeout，不能再启动。领取 CAS 同时检查等待期限，并按领取时间固定执行 deadline；初始授权读取、模型、工具与自动恢复共享该执行期限。等待期限和执行期限分别计时。取消、超时和其他终态先持久撤销执行归属，再释放完整任务槽和接收资源；场景资源互斥接入同一受理/终态事务。

后台从持久身份恢复可信 task 上下文，复用同一个 scene 的 resolve/authorize/tools/execute/result 与 runtime 的模型、工具协议和预算。每次模型发送、工具执行、结果提交和用户读取重新检查授权，实际选定模型及配置/凭据版本在首次发送前固定并保存。后台身份作用域仅安装服务端保存的身份，前后复核并清理 ThreadLocal，不传播 Servlet、事务或受管实体。模型/数据源 I/O 不占元数据库事务。私有流解析及静态校验热循环只检查本地运行状态和期限，不逐字符往返元数据库；调度器仍周期复核持久归属，模型/工具/结果边界继续实时鉴权和 fence 检查。

数据库原子领取、当前尝试、节点归属和随机 fence 共同裁决提交；取消或中断先使旧执行不可提交，再释放归属。仅有本地运行或待持久化终态任务时，节点每秒续约，15 秒无有效心跳即失效；失效节点的 RUNNING 尝试标为 INTERRUPTED，不自动续跑。旧进程不能复活过期心跳或提交迟到结果，未开始的 QUEUED 尝试可由其他节点领取。已完成结果在节点重启后仍可经授权读取。状态/结果提交失败不能显示成功；本地保留有界终结工作，在数据库恢复后只重试保存失败状态，不重新调用模型。升级迁移仍应先由单节点完成，再启动其他节点。

调度在稳定空闲时每 1.5 秒执行一次有界的排队或失联尝试 ID 探测，不读取任务正文、不统计运行总数、不获取共享调度锁。提交、手动重试和终态释放资源在事务提交后唤醒本机；并发通知合并，另一节点提交及漏通知由数据库探测兜底。仅有其他健康节点的 RUNNING 尝试时保持空闲探测，不进入本节点高频扫描。发现排队/失联任务或本地有执行时按 250ms 间隔继续调度，领取时仍在短事务中重新核对共享容量、用户轮转和等待期限。排队任务及本节点运行任务的权限复核按 500ms 间隔，活跃调度中的排队超时和失联恢复按 1 秒间隔安排；空闲节点通过 1.5 秒兜底探测发现过期租约后进入恢复；先探测是否存在需要处理的记录，再获取协调锁复查。这里的间隔均不包含本轮数据库/权限检查耗时，不是故障或满载期间的硬时延保证。

本地运行监控使用独立线程，每轮结束后等待 1 秒；没有本地运行任务时不查库，避免领取和维护的耗时拖慢运行任务的取消、期限与归属检查。节点启动不写租约，空闲不写心跳。空闲后首次成功领取在同一事务中创建新的随机租约身份，领取期间保留已有租约的续约资格，心跳数据库操作不等待领取锁；领取提交和本地登记与关闭过程串行；不复活旧租约。每个执行尝试固定携带领取时的租约身份，迟到回调不能使用新身份。终态持久化失败时保留本地运行槽和续约，只有终态落库或确认已失去归属后才移除；显式取消仍按提交后的撤销结果处理。再次激活时只清理自身无运行引用的旧租约，保留仍有引用的记录供失联恢复。留存清理维持独立的每分钟作业；AI 关闭且遗留状态已处理后也只保留轻量探测和必要维护，不承诺完全零 SQL。后台调度在 standalone 与 distributed 模式都依赖共享元数据库。

受控原生后台 SDK 和持久后台任务共享同一个上限。原生调用在尚有持久等待者或容量已满时立即返回繁忙；获准后持有独立的可续租运行名额，直至上下文关闭、期限届满或失联。所有模型发送仍复核实际授权与执行归属。管理列模型、测连接各受固定 60 秒总期限与独立操作数量保护，前后台满载时仍可检测。

每次尝试用 `delivery_expires_at` 记录结果交付的到期时间，用 `notice_ack_at` 记录通知确认时间。终态、业务结果、交付期限和待确认事实在同一短事务写入，失败不能宣告成功。升级前已结束的尝试只回填原 finishedAt+7 天，标为已确认，避免升级制造旧通知；不会重跑模型。`GET /ai/tasks/notices` 只返回当前本人身份/适用组织下仍有资源权限、未确认且未过期的安全终态投影，不含输入、正文或审计。`POST /ai/tasks/notices/{attemptId}/ack` 幂等确认；客户端在提示前按 attempt 去重，确认失败保留待投递，跨节点确认共享。

原会话仍打开时，原页面保留本次 task 关联并调用 `POST /ai/tasks/{id}/conversation`，按持久任务 origin、当前身份和资源版本重新验证，再幂等追加原问题与合法结果（含候选 SQL）到真实模型历史，后续追问实际携带该成果。该关联独立于通知确认，其他标签页先确认不会丢失原对话结果。只追加到仍打开的原进程会话，不创建或恢复会话；关闭、刷新、离线结束编辑活动或服务重启后不恢复旧聊天。页面不把结果写入新的资源选择或草稿，应用 SQL 仍经当前任务重新鉴权和原草稿版本检查。

## Bounded recovery and foreground tasks

Clients can send an `openKey` for one context-opening operation and a `submissionKey` for each accepted chat/button task. Reconcile an unknown HTTP acceptance response with those original keys. A duplicate key with changed input is a conflict; a normal new user submission uses a new key. The legacy synchronous `/turns` contract and Java DTO constructors remain compatible; clients omitting keys do not gain submission idempotency.

Foreground tasks remain bounded in memory and expire with their temporary session. Unknown submissions keep their original immutable keys in a bounded ten-operation page cache; explicitly changed input may create a different task without discarding earlier unknown operations. The cache rejects new unknown operations at capacity. A closed-key tombstone retains only owner/key/fingerprint/expiry through the original 30-minute window, rejects replay after closing and does not retain prompt/history/result data. The global operation-key bound rejects new keys rather than discarding live idempotency facts. The page does not resubmit an expired reconciliation key. Each task freezes its original context, complete server-built prompt or tool input, and history version. `POST /ai/conversations/{id}/executions/{execution}/retry` accepts only `retryKey` and `expectedAttemptId`: it creates a new attempt of the same task, with a new execution and current model/recovery settings. Replaying the retry key returns that attempt. A single-use button still rejects follow-up, but can retry its own safe failed/cancelled task. An older failed branch can return an independent result without overwriting a later successful conversation. Closing or refreshing the editor clears its in-memory history. An identity change ends the old server-side conversation. If DataEase keeps the editor mounted, its displayed history remains read-only until the author starts a new conversation. Background notifications cannot restore cleared history.

Replacing an idle chat for the same editor retires its interaction/history and releases its chat quota, retaining only bounded task/result records for application or safe retry. Completed SQL suggestions remain applicable through same-context follow-up, subject to the existing permission, resource revision and editor draft checks. Retired contexts cannot receive a background conversation import.

Technical recovery shares one attempt counter across model and trusted safe tool steps. Defaults are two retries per failed step, three per attempt, with approximately one then two seconds plus jitter; a provider wait hint cannot extend the original deadline. Either retry count set to zero disables technical recovery. Authentication, balance, invalid configuration, permission, cancellation and deadline failures do not trigger automatic recovery. A model request that has delivered visible content cannot be retried automatically. Retry waits are cancellable, and every new request rechecks current authorization and admission limits while preserving the attempt's selected model, input/output constraints and deadline. Foreground attempts retain their original model, credentials and recovery settings across configuration changes; current authority is still required. Background attempts retain their existing model/credential revision checks. Global HTTP capacity is always checked at each send.

Model correction has a separate two-round bound. Only malformed arguments for a registered tool or explicit invalid validation results can receive safe correction feedback; a repeated invalid request stops, and unknown/out-of-scope tools are rejected. Tools explicitly declare trusted read-only or reliable idempotent safety. Unknown safety permits one controlled call, records that the task cannot be replayed before entering the tool, and requires outcome verification instead of automatic or manual blind replay. Legacy persisted attempts without a trusted safety fact are also not replayable.

Transient progress failures re-read the same execution and cursor at most three times within ten seconds. Exhaustion displays an unreachable read state, preserving the last authoritative task status and partial output; it never synthesizes a server `FAILED` state or submits new model work. Explicit re-read starts another bounded read cycle. Temporary offline events use this recovery path. Confirmed session endings and identity changes follow the editor rules above for ending the old session and displaying its history.

Safe projections include task/attempt/source-attempt/execution identifiers, current step kind/id, technical retry and correction counts and a bounded safe reason. `AiExecutionLink` and the attempt-scoped recovery observer provide explicit lifecycle coordinates for execution auditing; neither ordinary API results nor these hooks expose audit request bodies or credentials.

Recovery policy is captured when a new background attempt is accepted as `QUEUED`, including an explicit manual retry. Changing the settings while it waits does not replace that policy. The actual model retains its existing first-execution selection boundary. Legacy rows without an acceptance snapshot receive no automatic technical retries; they are not backfilled with an invented historical configuration. Their first safe progress snapshot is marked `LEGACY`, while newly accepted policies are marked `ACCEPTED`. Current HTTP admission revisions/capacities continue to be rechecked independently.

## Declared background resource exclusion

Ordinary SQL assistance and foreground conversations declare no table lock. The controlled structure scene is server-declared `backgroundOnly`; foreground open/invoke/execution routes cannot select it or substitute its capability. A trusted `AiConversationScene.resourceClaims` declaration identifies an operation class, DE datasource ID and exact canonical physical table name. It is prepared with current resource authorization outside metadata transactions. Different DE datasource IDs remain independent, even when their connections point at the same database. Canonical names come from DE metadata; quoted/case-sensitive names are never blindly lowercased.

The background capability `structure-mutex.assist` accepts up to 32 authorized physical tables through `POST /ai/tasks`. It shares the datasource READ authorization and metadata projection with the SQL scene. Its result describes the selected structure.

Each resource can have only one current owner across all nodes. Under the existing scheduling coordinator, duplicate submission/retry keys return their original task/attempt before checking conflicts or capacity. New overlapping requests are rejected immediately as `i18n_ai_task_resource_busy`, without a queue row. A batch either claims all resources and creates its attempt in the same short transaction, or claims nothing. Queue-capacity failures cannot leave partial claims. Same-owner conflicts may contain only a string `data.taskId` for locating the current task; other actors, workspaces or proxy contexts receive no task identifier or content. The conflict response only retains this locator after checking the original task snapshot outside the acceptance transaction; stale or inaccessible snapshots receive no locator. Every subsequent task read still requires current authorization.

Occupancy begins at acceptance and lasts through QUEUED, RUNNING, tool work and automatic retry waits. Cancellation, wait/execute timeout, completion, failure and node interruption first flush the attempt's revoked execution fence, then release claims matching that exact task and attempt in the same terminal transaction. Late old results cannot overwrite terminal state or release a newer owner's claims. Completed results and pending application do not retain occupancy. The structure scene rechecks datasource and selected field snapshots at dispatch, model/tool, result and delivery boundaries; a newer resource version requires a new request. All nodes must run the matching code and ordered migrations; migration does not invent declarations for historical tasks.

## Execution audit

持久后台任务从受理起为每次尝试分配执行编号。管理员可从「AI 服务 → 调用记录」查看排队、运行及最终结果。排队超时和首次模型发送前的错误也有执行记录。模型请求和工具步骤按实际发生次数记录。自动重试保留每次调用证据，手动重试产生单独的执行记录。

列表展示简要原因。详情展示可确认的阶段、安全错误码、执行编号，以及已采集的上游 HTTP 状态和可识别的供应商错误码。批量语义补全有部分结果时，审计可显示「部分完成」，列出已记录的失败表和各自原因。权限检查失败、用户取消和执行节点中断按已知事实分别展示。

Actual model sends and tool invocations produce administrator audit evidence associated with the existing execution, task, attempt and recovery step identifiers. Each technical resend has a separate entry and predecessor, while model correction remains a separate count. Payload capture includes server-built system/context/history/tool definitions and consumed vendor output, including process fields and partial failed/cancelled responses. Only actual provider usage is stored; absent usage remains null. Authentication headers and known connection keys, including keys echoed across response frames, are excluded.

`GET /ai/audit/{executionId}` is a bounded detail contract, separate from owner-only tasks, events, results and completion notices. Authorization targets the persisted execution workspace and rechecks current authority before delivery. The internal, unmapped `InteractiveAuthApi.checkAiAuditAccess(...)` returns explicit Boolean permission; false, null, missing or old extensions deny licensed audit access. Configuration-menu access does not grant audit permission. Community mode has no workspace administrator role. Deploy the matching public SDK/core and extension implementation together to enable the additional licensed capability; older extensions paired with this core fail closed for AI usage and configuration as well as audit. The new extension adapter requires the matching SDK common scope contract; the earlier audit-only old-SDK source-compatibility evidence does not cover this adapter.

Audit persistence uses short independent transactions with at most two writes per boundary attempt. After failure, execution continues and a bounded queue retains gap metadata, never failed request/response bodies. Recovery persists `incomplete` and the known gap count. Pending/dropped marker counts and safe gap logs make degradation observable. A process loss while storage is unavailable may lose in-memory gap metadata; no missing body is reconstructed. Closing a chat preserves audit evidence without restoring its history. Audit start/end and retention expiry are separate from the background result/notice expiry; the default audit retention is 30 days. Task/result commit failures retain their existing failure path and never become audit-only success.

### 可配置留存与正式清理

既有 AI 服务设置接口与调用限制抽屉提供独立的 `retention.auditDays`（默认 30）和 `retention.deliveryDays`（默认 7），均为 1–3650 的整数天数。沿用配置管理权限与 `expectedVersion` CAS；旧客户端省略 `retention` 时保留当前值，不改变模型配置、密钥或同步 SDK 契约。

持久后台任务在受理时固定审计留存天数，其他执行在开始时固定。审计以执行结束时间计算到期日；后台结果及待投递完成通知使用尝试进入终态时的配置计算到期日。已经写入的到期时间保持不变，调长期限不能恢复过期正文，调短期限不追溯删除既有结果。读取端按到期时间立即拒绝，过期交付使用 `result_expired` / `NOT_FOUND`（契约 2 为 HTTP 404，旧消费者沿用业务码 50001 的 HTTP 409），独立于物理清理进度；不会从管理员审计重建用户交付结果。

清理作业为已清理的尝试写入标记，为已清理的审计保留仅含执行 ID 的墓碑。`AiRetentionCleanup` 在应用就绪后每分钟分批执行，单轮最多处理 100 个交付尝试与 100 个审计执行。公开 Java `clean()` 是运维/隔离验收使用的正式作业入口，没有新增普通用户 HTTP 清理接口或历史列表。

审计记录保存执行期限、冻结的留存天数和补记标记。清理作业分批核对持久任务尝试，在可验证的身份、执行关联及留存范围内补建记录、校正终态和已知原因。对升级前没有审计记录的终态尝试，仅补建失败、取消、中断以及有错误码或有效业务摘要能证明部分失败的记录。缺少历史留存依据时，可补建的期限为任务结束后 1 天。升级后受理的任务按冻结的留存天数补记，包括成功任务。

后台使用尝试实际的结束时间计算有效期，其他未结束的执行在固定期限到达后才补记中断；仍在排队或运行的后台尝试不被审计作业终止。普通终态留出五秒给正常回调完成写入。补记终态、确认缺口或将未结束步骤标为中断时，执行记录同步标为不完整。已采集正文和已完成条目保留；带补记标记的执行拒绝迟到写入覆盖终态、到期时间或已结束条目，也不能新增条目。普通同步 SDK 的完成记录不带此标记，同一上下文后续合法调用仍逐次记录审计。该过程不恢复聊天、重放模型或生成缺失结果。

升级时，旧审计缺失的留存天数按当时的配置补齐。未结束记录缺失执行期限时，以开始时间加 300 秒计算。如果开始时间也缺失，则从升级时间起算。既有终态和到期时间不变，部分迁移重试不覆盖已补字段。新执行始终采用自身原始快照。

交付清理仅对明确终态且到期的尝试，通过事务内显式更新清空结果正文并确认过期通知。只有同一任务的所有尝试均已结束且交付到期，才清除任务输入、上下文和持久身份 JSON；保留归属绑定、提交指纹及终态事实作为最小幂等墓碑，使旧提交键不能重新触发模型。混合的新排队/运行/未到期尝试继续保留所需输入、身份、状态和资源占用；通知确认不会提前清除结果或审计。

审计按自身期限独立清理，每个执行在同一事务中先删除条目，再删除执行记录并写入无正文/身份/资源的退休 ID。审计写入与清理对同一执行加锁，退休 ID 阻止迟到条目及五秒间隔的元数据缺口修复重新插入过期审计。交付与审计每项独立提交；中途失败保留已完成项，失败项回滚并在后续作业重试，不留下孤立正文。幂等与退休墓碑不属于用户历史记录，也不用于恢复聊天。

## 动态开关与可信身份

关闭全局或当前组织的 AI 功能时，服务端在配置事务中处理受影响的持久后台任务。对排队中和运行中的尝试，服务端使原 `fence` 失效，按原任务和尝试释放资源，并记录终止原因 `disabled` 或 `organization_disabled`。后台巡检、模型调用、工具执行、提交和交付时，仍需检查账号、原组织成员关系、资源权限及上下文。停用期间拒绝新建、重试和普通交付，独立管理员审计及有权限的系统设置仍可访问。调整容量、恢复和留存配置会保留已受理队列。

全局和组织使用策略各自维护 `usage_epoch`，只在对应策略由开启转为关闭时递增。`GET /ai/availability` 返回当前身份和组织的使用状态及版本。排查停用后已有操作能否继续时，分别查看[编辑器会话](#编辑器会话)和[同步 SDK 的上下文边界](sdk-handoff.md#动态关闭的上下文边界)。

持久后台任务从任务记录恢复身份。只有经过验证的服务端身份作用域才能安装 SDK 的 `AiOwnerContext` 原组织投影。账号必须严格匹配，嵌套、异常和线程结束时都要恢复原状态。HTTP 参数和请求头不能选择该投影。它不授予权限、不模拟管理员代理，也不改变普通非 AI 请求的当前组织。操作前后仍需复核原账号、成员关系和资源授权。用户退出登录、离开页面或切换组织本身不会取消后台任务。

动态开关与身份授权的交付必须提供匹配的 SDK common / permissions、授权扩展适配和核心/前端，并先由单节点按顺序完成数据库迁移。先提供新 SDK，再准备依赖该 SDK 的授权扩展，最后联合切换匹配的核心及扩展。新核心与旧扩展混用时，内部 Boolean 授权缺失、默认 false 或返回 null 都拒绝，可能使 AI 使用和配置入口均不可用；不能把此组合描述为仅缺少新增审计能力。新扩展对新增公共身份投影存在依赖，不宣称整个适配兼容旧 SDK。两个仓库的交付并非原子操作，应在发布时明确此限制；本地源码实现不表示已发布 SDK 或扩展。

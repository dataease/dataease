# AI 服务配置与原生 Spring AI 接入

本文提供模型管理、使用设置、调用记录、同步 SDK 和对话助手的验证入口。接入同步模型调用时先读[基础 AI SDK](../../docs/ai/sdk-handoff.md)。验证两个编辑器的引用、追问或增量输出时，按[对话助手回归](#对话助手回归)选择用例。

需求：[AI 服务配置与统一调用基础](https://www.tapd.cn/tapd_fe/40899682/story/detail/1140899682001022747)。原型：[模型管理](https://dataease-ai-studio-20261010.reaperww.chatgpt.site/ai-service/?tab=models)、[使用设置](https://dataease-ai-studio-20261010.reaperww.chatgpt.site/ai-service/?tab=usage)。实施范围采用本轮确认的设计收敛结果，覆盖需求中的配置部分。

## 代码与边界

| 位置                                                          | 职责                                                          |
| ------------------------------------------------------------- | ------------------------------------------------------------- |
| `sdk/api/api-base/.../api/ai/config`                          | 管理 HTTP 契约、安全 DTO                                      |
| `sdk/api/api-base/.../api/ai/runtime`                         | 原生 Spring AI 模型提供器、可信上下文、业务数据范围与授权 SPI |
| [AI 后端目录与扩展位置](../../docs/ai/conversation.md#目录与扩展位置) | 按职责定位配置、安全、运行时、HTTP 入口与持久化实现 |
| [AiConfigurationInit.java](../../core/core-backend/src/main/java/io/dataease/listener/sql/AiConfigurationInit.java) | `2.45` 创建配置表 |
| [AiConfigurationMenuInit.java](../../core/core-backend/src/main/java/io/dataease/listener/sql/AiConfigurationMenuInit.java) | `2.46` 注册菜单并处理兼容迁移 |
| `core/core-frontend/src/views/system/ai-service`              | 实际配置页面、模型抽屉、组织及限制抽屉                        |
| `tests/browser/fixtures/ai-service`                           | 加载上述真实组件的隔离浏览器夹具                              |

Spring AI 锁定 `1.1.8`，沿 Java 21 / Spring Boot 3.5.15，不升级 Boot。公开 AI Java 契约直接使用 Spring AI 类型；管理 HTTP DTO 不含 Spring AI 对象。只引入所需的 ChatClient 和 OpenAI 模型库，没有增加默认提供商自动配置或工具执行入口。Apache HttpClient 5 沿 Boot 管理版本，用于受控传输、DNS 解析及硬超时；模型协议、消息和响应仍由 Spring AI 处理。

既有 `AiBaseService` 属于旧集成，保持其契约，未自动迁移或删除它的业务调用方。

原 `dev-v3` 的 `2.44` 用于存储加密迁移，旧 AI 分支也使用过 `2.44`–`2.60`。启动器通过脚本名区分重叠的版本号。读到旧编号时从新版 `2.45` 补齐，中途失败时从失败处重试，保留既有记录。菜单迁移 `2.46` 接受已有的 AI 配置或模型管理菜单。若 ID 140 属于其他功能，会保留该菜单并报告冲突。验证升级顺序和重试时，见[任务迁移升级回归](#任务迁移升级回归)。

## 部署参数

在服务端外置配置或对应环境变量中设置；不要将真实值提交到仓库。

| 参数                     | 规则                                                                                       |
| ------------------------ | ------------------------------------------------------------------------------------------ |
| `dataease.ai.keys`       | 可选的外置 key ring：`keyId:Base64编码的32字节密钥`，多项逗号分隔                          |
| `dataease.ai.active-key` | 使用外置 key ring 时必填，当前写入/签名使用的 keyId                                        |
| `dataease.ai.namespace`  | Redis 准入必填；同部署所有节点一致，不同部署不同；字母、数字、下划线或短横线，最长 64 字符 |

未提供上述两个密钥参数时，全新部署在迁移完成后自动生成独立的 32 字节随机 AI 密钥，保存在现有 `core_ai_setting` 行，不增加表、不复用 RSA/AES 密钥。`key_source`、`key_ring`、`active_key_id`、`key_revision` 和 `key_fingerprint` 是内部字段，不通过设置 DTO、实体 JSON 或配置接口读写。数据库模式的密钥与模型密文同库，完整数据库备份也包含解密材料；需要存储分离的部署继续使用外置 Secret。

`2.48` 仅幂等补列，不生成密钥。`AiKeyringStarter` 在 `InitSqlListener` 之后执行首次初始化：各节点在独立短事务中锁定同一设置行，只有第一个节点生成，其他节点等待提交并读取。事务提交前不会发布候选密钥；重启、扩容不重新生成。当前迁移框架没有集群迁移锁，首次安装/升级应先由单节点完成全部迁移，再启动其余节点；不能把密钥初始化并发安全当作所有 DDL 并发安全。

已有手工 key ring 的部署升级时，必须保留原 keyId、密钥和 active-key，并让所有节点一致。首次登记逐一校验存量模型密文；外置模式只在设置行登记来源、active-key、版本和摘要，不复制密钥原文到数据库。显式配置不完整、格式错误或与已登记来源/摘要不一致时拒绝 AI 密钥操作，不自动回退数据库模式。有历史密文但没有原密钥，或初始化标记存在而密钥损坏/丢失时，必须恢复原配置或配套备份，禁止重新生成覆盖。启动初始化失败仅记录安全提示，原有非 AI 功能不依赖该密钥；修复后重启节点重试初始化。

密钥按用途派生加密、连接指纹和签名子密钥。密文格式和模型 ID 绑定的 AES-GCM 保持兼容。每次加解密、指纹或签名操作直接查询共享密钥字段，绕过实体一级缓存；不进入 Redis/JCache，也不使用长期 JVM 密钥快照。来源、active-key、内容摘要或记录异常、数据库不可读时拒绝操作，不使用明文或固定密钥回退。

轮换不自动执行，也不新增 HTTP 管理入口。内部维护方法 `AiKeyringManage.replace(expectedRevision, ring, active)` 使用设置行锁和密钥版本校验，要求 AI 已停用/排空、完成备份，且新 ring 保留全部旧 keyId 及原始密钥；它不允许删除旧密钥。数据库模式在事务中整体切换，新节点下一次操作读取新版本；外置模式先将完整新旧 Secret 分发到待启用节点，再由持有旧配置的维护进程登记新摘要和 active-key，随后启用新配置节点，旧配置节点此后拒绝操作。该方法是内部维护原语，本次未提供运维脚本或界面，不能通过普通设置保存触发。轮换不与旧版节点混跑；首次滚动升级全部完成前保留原外置 key ring 和 active-key。

新密钥用于后续写入，旧模型保存时仍可按原逻辑重包装；旧密文及短期证明仍依赖旧密钥，不能删掉。数据库密钥字段最多容纳 4000 个 ASCII 字符，超长轮换会安全拒绝；外置模式不新增密钥数量限制。本次不提供退役密钥删除工具。备份和恢复必须同时覆盖模型密文、设置行密钥字段及全部旧密钥；外置模式还需独立备份 Secret。数据库模式与外置模式之间不自动切换。

模型地址由有配置权限的用户在页面维护，支持有效的 HTTP/HTTPS 基础地址、公网或内网域名、IPv4/IPv6、本机服务和 1–65535 自定义端口，保留 `/gateway/v1` 等路径。地址不允许夹带用户名、密码、查询参数或片段；API Key 通过专用字段配置。格式校验不执行 DNS，请求连接时才按服务器 DNS 解析；不因内网或代理 Fake-IP 结果拒绝，不再使用 `dataease.ai.allowed-hosts` / `dataease.ai.allowed-ports`，已有同名配置不再参与判断。新增服务无需修改后端配置或重启。

保留系统默认 HTTPS 证书及主机名校验，禁用重定向与自动重试。错误区分地址格式、DNS 解析、连接、TLS、认证和超时，不透传上游异常正文。SDK 仅使用已配置的模型连接，不能通过业务参数覆盖 URL 或认证头；已有部署网络策略仍由部署环境执行。

缓存选用 Redis 或运行 distributed profile 时，前台通过 Redis 协调尝试的 FIFO 等待、运行及租约。缺失协调依赖时拒绝新业务受理，既有许可结构丢失时按租约安全恢复。管理列模型和测连接只受各自的资源上限、权限及固定 60 秒总期限约束。后台运行名额由独立的持久调度协调。

Redis 主从异步复制发生故障切换时，不能承诺任何故障下的绝对上游物理并发上限。关闭本地传输也不能证明供应商停止计算或计费。

## 数据与保存

管理写接口沿用 DE 当前认证与网关支持的方法：设置保存 `POST /ai/settings`、模型编辑 `POST /ai/models/{id}`、启停 `POST /ai/models/{id}/enabled`。不使用会被现有认证过滤器提前拒绝的 PUT，也不为 AI 功能放宽全局方法规则；既有参数校验、权限、配置加密、版本及影响确认保持生效。

仅有三张新表：

- `core_ai_setting`：总开关、默认模型、样本开关、调用限制、策略 revision 和 JPA 行版本。
- `core_ai_model`：稳定 ID、规范化唯一名称、连接信息、信封密文（有界字符串 8192 字符，不使用 PostgreSQL OID LOB）、连接/凭据/测试资格版本、最近测试摘要及删除占位。
- `core_ai_org_policy`：真实组织 ID、INHERIT / SPECIFIED / DISABLED、指定模型及行版本；物理策略列名使用 `policy_mode` 避免数据库保留字。没有记录等同继承系统默认。

新增抽屉先取得绑定身份和期限的签名草稿句柄及稳定 ID。模型发现只返回候选标识；基础生成和结构化测试均成功后才签发 10 分钟 testProof。证明绑定当前身份及组织/代理、目标 ID、连接基线、候选连接 HMAC、测试契约和输出参数能力，可在有效期内复用，不建设 receipt 表或一次性消费机制。

基础测试仅在上游 400/422 有界错误结构明确给出 `code=unsupported_parameter`、`param=max_tokens` 时，最多使用 `max_completion_tokens` 协商一次。普通 400、认证、限流、网络或超时不触发；基础及结构化两项合计最多 3 次实际 HTTP，每次重新鉴权，所有探测共用操作名额与截止时间。结构化项使用已确定参数和 `response_format.type=json_object`，提示词包含 JSON 示例。DE 严格检查响应仅为 `{"ok":true}`：不接受错误类型、false、额外字段、非法 JSON 或尾随内容；不因 HTTP 200 放行，不通过取消结构化检查回避失败。不要求所有 OpenAI 兼容服务都实现原生 `json_schema`，不对任意 400 进行格式降级重试。测试证明契约更新为 3，旧的短期证明需重新测试，已保存的模型配置保持不变。SDK 显式传入的结构化格式仍按业务参数执行，不自动转换或宣称测试通过即支持所有 JSON Schema。

正式新增使用 `EntityManager.persist`，重复 ID 不覆盖原模型；编辑检查预期行版本；必填项完整且格式合法即可保存，不要求先发现模型或测试通过。testProof 为可选项，提供时仍验证身份、期限、连接基线及指纹；无证明的新增或连接变更保存为 UNTESTED，并清空当前验证资格、测试时间和错误码。仅改名称或处理位置声明保留状态。抽屉内失败结果不作为可信持久化摘要，保存后可在列表重新测试；成功时始终登记当前验证版本，包括输出参数未变化的情况。未验证配置不能作为可用模型，已有引用保留并在重测成功前不可用。名称 trim 后采用 NFKC + Locale.ROOT 小写规范化唯一键。数据库约束、版本冲突和清空均在短事务中处理，不依赖 Repository 非空合并切面完成 PATCH 或并发控制。

删除先检查默认及全部组织引用，保留不可复用的 ID、最后的名称和模型标识，清除密钥与接口地址，释放名称唯一键。调用记录的模型筛选仅在仍有可见留存记录时展示已删除配置。旧新增请求不能在删除后复活同一 ID。这里提供防重复创建及防陈旧覆盖，不承诺历史响应重放或 exactly-once。保存结果未知时前端查询原 ID 并保留候选；当前查到模型不等于已证明本次所有字段保存成功。

配置写入通过同一 setting 行 CAS 协调引用、删除和组织批量变更。外部模型调用不占元数据库事务。设置发布先建立运行屏障，再进入自有短事务，提交后发布实际数据库 revision；外层已有事务时拒绝该配置入口，避免在外层提交前发布。发布失败返回已持久化/已生效版本及运行状态，恢复前保持阻断。

组织删除通过权限 SDK 内部契约 `AiOrganizationLifecycle.beforeDelete` 加入原删除事务，使用相同协调顺序并移除组织策略。批量保存只处理明确 ID，不展开子组织；单批最多 2000 项，任一目标、资格或版本失败整批回滚。组织目录与策略批量读取，影响确认同时绑定配置版本及完整组织目录指纹，组织新增/重命名也使陈旧确认失效。

## 权限

`2.47` 迁移在系统设置下建立 `AI 服务` 目录（ID141），下设模型管理（保留 ID140）和调用记录（ID142）。配置页面保留“模型管理”“使用设置”两个页签。调用记录使用独立的 `/ai/audit` API。两个叶子菜单独立参与现有权限矩阵，未将旧配置授权复制为记录授权；目录没有独立功能授权。已有配置权限仍绑定 ID140。旧 `/sys-setting/ai-service` 入口跳转当前身份可访问的首个子菜单，两个子菜单的路径分别为 `/sys-setting/ai-service/models`、`/sys-setting/ai-service/records`。无可见子菜单时目录隐藏。

既有菜单只有“使用”权重 1 与“授权”权重 9；配置页全部功能复用配置菜单使用权，没有新增只读配置档位或独立 AI 授权表。权限扩展同步识别 AI 目录下的叶子菜单属于系统设置，保留系统菜单的用户授权边界及组织菜单过滤，不因多一层目录自动授予普通业务身份。

登录认证完全复用 DE 原有机制，不增加登录流程。AI 使用后端统一能力判定：

- 有效许可：保留已有菜单使用权、组织和代理资格校验；排队后的维护请求仍检查捕获身份。
- 社区模式：涵盖未安装 XPack 的真实替补部署，以及已安装 XPack 但许可管理源明确返回无记录、无效或过期的环境。核心复用现有认证建立的内置 admin 身份（ID 为 1），不再调用 AI 专属 XPack 社区账号检查，也不读企业菜单矩阵或组织。拒绝匿名、分享身份、历史企业普通账号和代理身份。后台任务通过现有受信身份作用域恢复 admin；已受理问题的内部使用证明可跨线程传递，但不能覆盖另一登录用户。纯替补部署仍须由部署模式服务确认真实替补认证，不能仅凭权限 Bean 缺失推断为社区。
- 状态未知、许可源异常或扩展缺失：拒绝操作，不能推断为社区。模式读取来自现有 `F2CLicManage`，不把工作线程空的 `LicenseUtil` / `CommunityUtils` ThreadLocal 当作许可状态。

私有权限扩展仅实现公共身份校验和最小组织目录契约，不向主仓库复制实现。社区路径不依赖扩展的 AI 身份能力；旧社区检查契约保留兼容，其 XPack 入口不再排除许可证拦截。有有效许可证时仍要求企业 AI 授权能力明确允许；能力缺失或异常拒绝，不降级为社区。

有效许可模式的 AI 配置授权能管理全局 AI 组织策略，因此内部目录返回全部真实组织的 ID、名称和父 ID；它不授予组织管理或业务数据权限。普通业务用户调用 AI 不需要配置菜单权，但其已注册功能必须校验当前资源、数据与行列权限。

社区模式只应用系统默认模型、全局开关、数据范围和调用限制。`Settings.organizationPolicyAvailable=false`，前端隐藏整个组织配置卡片并停止请求组织目录；组织读取返回明确的不可用能力，组织写入拒绝。能力字段缺失或状态不可确认时显示加载失败。社区身份和任务不接受组织/代理参数，不把企业代理身份转换成社区管理员。

三表保持不变；历史企业组织策略冻结保留，不参与社区调用路由或当前影响组织统计。模型列表通过 `historicalOrganizationReferences` 标识冻结引用，当前组织引用计为 0；删除仍受历史引用保护并说明原因，避免恢复许可后出现悬空引用。恢复有效许可后，按现有组织、权限和模型可用性重新解析策略。

已创建的 SDK 执行上下文、维护调用、草稿、测试证明和影响确认绑定当前部署模式及许可记录状态指纹。每次实际发送前及配置操作边界复查同一快照，发生变化拒绝旧上下文。读取许可记录前后摘要不同或验证结果不明确时拒绝，不在同一次多步骤测试中接受新的模式。该指纹描述现有许可管理源的当前记录版本和验证状态，不新增许可变更历史或承诺检测每一个中间切换；更新与缓存传播沿用现有许可管理机制。

## 原生 SDK 接入

业务注册 `AiFeature` Bean，提供固定功能码及以下检查：

- `authorize(context)`：当前资源、组织及权限版本。
- `authorizeInput(context, finalPrompt)`：模板及 Advisor 增补后的最终输入是否符合该业务的授权数据范围；收到的是深拷贝校验副本。
- `checkSampleConfirmation(context)`：含样本时验证当次确认、身份、资源/权限版本、输入摘要与期限。
- 后台功能实现 `taskIdentity(taskId)`，恢复可信执行人、有效组织、代理组织及身份版本；不接受前端后台标记。

使用 `ChatClient` 验证无样本调用时，把调用和结果校验放在同一[执行上下文](../../docs/ai/sdk-handoff.md#22-aiexecutioncontext)内。

```java
AiDataScope scope = new AiDataScope(
    "dataset:123@resource-v5", "permissions-v8", null, false, null
);
try (AiExecutionContext context = contextFactory.current("registered-sql-feature", scope)) {
    ChatModel model = modelProvider.current(context);
    ChatResponse response = ChatClient.builder(model).build()
        .prompt(new Prompt("由业务准备并授权的必要上下文"))
        .call()
        .chatResponse();
    // 在此转换并校验业务结果。用户确认、应用和保存走原有流程。
}
```

无样本可选绑定 `AiPromptFingerprint.of(finalPrompt)`；样本必须先完成业务确认并绑定该摘要和资源/权限依据。不能把前端传入的“已授权”或“含样本=false”直接当作证据。SDK 不声称可从任意文本自动识别其业务权限；授权 SPI 必须由可信后端功能实现。

检查同一操作内的请求是否复用上下文，用户重新发起操作时是否创建新的上下文和模型。排队和运行分别计时。运行期间复用名额和执行期限，发送与交付时复核身份及资源权限。配置变更按[受理前后的规则](../../docs/ai/sdk-handoff.md#动态关闭的上下文边界)验证。后台调用拒绝样本。

只支持同步 `ChatModel.call`；`stream` 明确返回不支持。参数从白名单重新构造，固定已解析模型、n=1 及文本输出；拒绝媒体、工具、认证头、extraBody 和未知扩展。maxTokens / maxCompletionTokens 统一受输出上限约束，不同时发送两者；业务可请求更小值。模型内 `output_token_parameter` 由成功测试和已签名证明确定，运行时把通用预算映射到该字段；显式提供商参数须与能力一致。旧记录迁移默认 MAX_TOKENS，能力变化增加连接版本；业务调用使用已确认的参数，技术重试按执行策略和重放安全条件判断。最终消息、结构化 schema 和 stop 文本按 Unicode code point 计数，另有序列化/响应字节上限。上游未遵守输出参数时不能保证其物理生成量；空、截断或非法响应不作为完整结果返回。

AI 传输组件共享一个 Apache HttpClient 5 连接池，总连接数及单目标连接数均为 204，分别为最多 200 个业务工作线程和 4 个管理工作线程提供连接；超过 5 分钟的连接停止复用，正在进行的读取仍受本次时限约束，空闲 60 秒清理，复用前检查闲置连接。每个请求独立设置租借/响应超时，截止时间和调用方中断只取消该请求，不关闭共享客户端；组件销毁时统一关闭连接池。禁用共享 Cookie、重定向和自动重试，认证头仍按本次模型配置传入。池容量只约束本进程传输资源，前台和后台的运行名额分别由交互准入及数据库调度负责。默认回归验证跨凭据 TCP 复用、Cookie 隔离、超时与中断仅影响对应请求，以及单个业务请求未结束时仍能完成模型发现与连接探测。

运行 `uv run python tests/ai-service/run.py --pool-capacity` 可单独验证满载下的管理请求。该专项要求本机能同时维持 200 个到同一受控模型的业务连接，验证范围限于单进程传输池。

网络使用有界执行器。同一尝试的多次 HTTP 共享运行名额和执行期限，框架和传输层均关闭自动重试。仅传不可变身份/范围，finally 清理线程上下文，不传播事务、EntityManager、连接或受管实体。SDK 拒绝在已有元数据库事务内调用模型；业务保存仍由业务自己的短事务负责。

Spring AI 1.1.8 的 OpenAiChatModel 特定空响应分支会 WARN 完整 Prompt。本实现精确关闭该类 logger，以底座安全错误代替，且有合成敏感标记回归；不要重新启用其正文日志。供应商认证、限流、余额、超时、并发和格式错误采用安全错误，不回传未经处理的上游正文。

## 原型复刻与范围差异

前端逐项核对模型列表、新增/编辑、发现与手动标识、测试反馈、默认切换/清空、停用/删除确认、组织选择及批量、数据范围和「调用限制」抽屉。600px 抽屉、底栏位置、表格主次文字、主题变量及本期文案沿原型和现有 Element Plus Secondary 组件实现。

AI 服务导航分组包含模型管理及调用记录两个独立菜单。调用记录支持筛选、按排查编号回查以及查看执行摘要和步骤证据。产品不保留原型专用的“请勿填写真实密钥”演示提示；处理位置提示说明连接声明用途。保存结果未知、真实安全失败原因及运行策略未生效有相应状态反馈。

## 验证

从仓库根目录运行。Java 回归需要已有的 `core/core-backend/target/CoreApplication.jar`。确认本地 Maven 仓库已安装与根 `pom.xml` 中 `dataease.version` 匹配的 `dataease-license-sdk`。脚本默认从同级目录 `../dataease-license-sdk` 编译身份策略。源码在其他位置时，给 `run.py` 传 `--license-source <源码根目录>`。以下命令只解析测试依赖并运行隔离验证。

```sh
mvn -f tests/ai-service/dependencies.xml dependency:build-classpath \
  -Dmdep.outputFile=/absolute/path/ai-dependencies.txt
uv run python tests/ai-service/run.py --xpack \
  --ai-classpath /absolute/path/ai-dependencies.txt \
  --redis-server /absolute/path/to/existing/redis-server
npm --prefix tests/browser test -- --config=playwright.ai-service.config.mjs
```

Java 夹具使用现有 CoreApplication.jar 读取基线依赖，重新编译本次源码，使用内存 H2 及仅绑定本机的合成模型 HTTP；可选 Redis 参数启动本次任务独占实例并在结束后关闭。没有该参数时不宣称 Redis 动态回归通过。`--xpack` 仅定向编译修改的私有扩展源码，不启动应用或连接产品数据库。跨仓库 AI 授权夹具位于私有仓库的 `tests/ai-service/`，由本入口显式编译当前核心及私有源码；不放入权限模块默认的 `src/test/java`，避免模块测试编译依赖核心实现。入口也兼容旧版私有仓库的夹具路径。所有模型、密钥和业务数据均为合成数据。

免测试保存的定向回归使用 `uv run python tests/ai-service/run.py --model-save`（复用已安装依赖）。使用内存 H2 检查未测试保存、编辑失效、列表重测恢复、密钥保留与替换、草稿和测试证明的期限/身份/配置绑定，以及无权限和版本冲突拒绝；不向模型发请求。浏览器回归包含未测试及测试失败后保存、必填格式、测试证明到期后保存、未验证模型编辑和连接变更提示。

运行页面用例前，按[浏览器回归的安装与自检说明](../browser/README.md#安装与自检)核对 Node.js 和测试依赖。

浏览器夹具加载真实 Vue 页面、API 封装和 Element Plus Secondary，仅替换 axios、身份 Store 和国际化边界。覆盖新增/编辑、旧响应、失败反馈、未知保存核对、组织隐藏选择及批量、两种尺寸和主题，以及社区组织卡片隐藏、历史引用删除保护和未知能力拒绝。调用记录用例覆盖旧入口按菜单权限跳转、筛选、编号回查和按需加载步骤证据，并校验仅有调用记录菜单时只请求审计 API。它不替代完整产品登录、真实权限矩阵或网关加解密联调。

Java 回归独立于项目 Surefire。核对 `run.py` 的实际执行结果，Maven 跳过测试不能作为回归通过的依据。

上述隔离回归不启动完整产品。下述真实页面回归需要可用的开发环境。实际元数据库、权限与代理、网关加密通道、集群进程崩溃、Redis 故障切换及供应商参数兼容性需在相应环境单独验收。

### 真实开发环境页面回归

使用 Playwright CLI 的独立有头会话，手动登录后将状态保存到私有临时文件，再运行：

```sh
AI_SERVICE_LIVE_URL=http://localhost:7070 \
PLAYWRIGHT_STORAGE_STATE=/absolute/private/path/review-auth.json \
npm --prefix tests/browser test -- --config=playwright.ai-service-live.config.mjs
```

该配置不启动产品、不替换网关或后端响应，检查真实菜单和路由、新增签名草稿、手动标识、密钥显隐、放弃修改、组织及批量配置，以及数据范围和「调用限制」抽屉。取消操作检查没有提交配置；历史回归曾用合成凭据配合被禁止的回环地址验证真实加密通道和失败提示；当前地址策略已允许回环地址，该用例需更新后再用于当前版本验收，不访问真实供应商。不保存模型或全局策略，不能替代新增/编辑成功保存及真实供应商验收。临时认证文件完成后删除。

测试账号的登录有效期可能很短。登录后及时保存状态并运行用例。认证快照过期时，重新登录后再测，避免把登录跳转误判为页面回归。

实际联调发现早期菜单 ID130 与既有菜单冲突，导致插件加载路径错误。AI 菜单采用独立 ID140；由 2.46 兼容迁移处理，仅移除旧 AI 菜单，不转移属于其他菜单的 130 授权。AI 中文 properties 使用 Unicode 转义，兼容既有消息加载器的默认编码。

## AI 密钥初始化回归

上述带 `--ai-classpath` 的回归命令包含 `KeyringRegression`：使用仅绑定回环地址的临时 H2 TCP 数据库，4 个独立 JVM 同时首次初始化，再启动第 5 个 JVM 验证重启/扩容。覆盖提交失败不发布、跨节点解密/验签、普通设置保存和 JSON 隔离、迁移重试、旧手工密钥登记、轮换保留旧密文/证明、版本冲突、节点配置不一致、材料丢失及数据库不可用时拒绝。HTTP/H2 端口均为隔离测试端口，不启动 DataEase，不连接业务库或真实模型。

H2 证明事务和跨 JVM 回归，不代表 MySQL/GreatSQL、PostgreSQL、SQL Server、Oracle、达梦及 Kingbase 已验收；生产数据库方言、实际安装/滚动升级、网络分区和备份恢复仍需对应环境验证。

## 对话助手回归

`uv run python tests/ai-service/run.py --identity-scope --ai-classpath <既有依赖classpath文件>` 使用合成许可源和真实 `AiIdentityScope` / `LicenseUtil`，验证无请求线程中的许可业务分派、嵌套与异常清理、社区隔离，以及源异常、验证竞态和许可续期对旧身份的拒绝。其他替换部署/身份的夹具通过 `SyntheticAccess` 隔离许可源；这条定向回归使用实际许可作用域，不连接产品数据库或真实模型。

修改开发验收入口、会话生命周期、工具、协议或资源预算前，读取 [对话助手开发说明](../../docs/ai/conversation.md)。本文保留回归命令、覆盖范围和环境限制。

运行 `uv run python tests/ai-service/run.py --conversation-socket --ai-classpath <依赖类路径文件>`，在本机临时 Tomcat 和 H2 上核对 HTTP 受理、STOMP 增量、工具状态、标签页隔离、不同用户及资源撤权。设置 `AI_SOCKET_BROWSER=1` 时，回归在同一服务运行两个真实编辑器的 Playwright 用例，核对约十秒的受控模型调用、正常进度 GET 数、游标补读、首次握手失败、受理回执丢失，以及收起、停止、新对话和关闭编辑器后的连接归属与迟到消息。会话回收边界使用可控时钟，另在编辑器夹具检查回收后的只读历史和未发输入。另覆盖助手传输故障期间的导出、报表通知与普通连接重连。回归使用独立 JVM 启动第二个 HTTP/STOMP 节点，覆盖跨节点误路由及原节点补偿。受控社区与多组织身份分别核对用户、组织和代理拒绝。18 秒、31 秒实际断线和 5 秒调用期限使用真实时钟，并按受理和显式重答核对模型请求数。浏览器夹具使用已安装的前端依赖和 Chrome，可用 `DATASET_CALC_ASSISTANT_PORT` 选择空闲端口。

默认的 `--recovery-tools` 通过计算字段会话提交超过历史预算的长文本，核对较早内容中段被省略、首尾保留，近期澄清、选项与数字回复仍可对应。

多轮引用回归使用 `AI_EDITOR_COMPRESSION_BROWSER=1 uv run python tests/ai-service/run.py --recovery-tools --ai-classpath <依赖类路径文件>`。Chrome 从两个正式编辑器提交问题到本机 Tomcat，实际 SQL 和计算字段场景使用合成元数据、权限及预览适配器与受控 HTTP 模型。用例检查多轮追问中的原步骤、选定建议、手工草稿、语言要求原文、清空草稿后的自动判断、跨组织续问被拒和新建对话后的历史隔离。受控模型可核对请求中是否保留双方原文和来源。自然追问与语言偏好的实际理解需另用真实模型验证。`AI_EDITOR_COMPRESSION_EVIDENCE` 可指定写入合成上游摘录的本地 JSON 文件。

编辑器回答语言回归使用 `AI_EDITOR_LANGUAGE_BROWSER=1 uv run python tests/ai-service/run.py --conversation-socket --ai-classpath <依赖类路径文件>`。独立 Chrome 在真实 SQL 编辑器和计算字段抽屉分别使用简体中文、繁体中文、英文界面，经本机 Tomcat 和受控上游核对提问当轮的界面语言、明确要求和连续对话原文。受控上游按固定对话返回可区分的三语回复。实际场景的提示词、工具校验和续调通过 `--recovery-tools` 验证。

`--recovery-tools` 同时检查表与字段说明的读取和写入规则。SQL 用例验证 AI 生成的说明可检索、可按整表或字段名读取，建议只引用实际用到的依据，并排除失效字段和撤权后的读取。关联用例验证 AI 生成的有效路径、角色歧义和旧状态的历史回读。计算字段用例分别保留或清空草稿中的表说明和字段说明，核对四种组合发给受控模型的实际内容，以及隐藏字段、脱敏字段和同名 SQL 节点的隔离。[说明刷新回归](../datasource-semantic-refresh/SemanticRefreshRegression.java) 检查 AI 可以更新生成内容，并保护人工保存的内容，包括用户主动清空的说明。

`--recovery-tools` 包含[单行预览回归](AssistantSqlQueryRegression.java)和[方言与助手场景回归](DatasetSqlDialectRegression.java)。用例遍历可查询的内置数据源，检查单源和跨源模式、导入源的数据引擎选择、外层限行及排序取列。H2 实际执行日期差、类型转换、数组、可选筛选和 Calcite 下推，贯通建议提交、单行预览和建议卡。手动与助手均覆盖含 `SYMMETRIC` 的表名和常量、`WITH` 重排时仅连续空格不同的两张表、两种参数语法中的反引号常量和无 `FROM` 的跨源查询。SQL Server 分页用 H2 兼容模式验证。回归同时检查助手保留连接异常、手动运行沿用原错误及 100 行上限。多源用两条连接模拟只读事务，检查成功和第二个源拒绝时的异常分类、回滚及归还。其余方言使用受控结果或模拟事务指令。ES 使用本机回环 HTTP 服务区分认证和权限拒绝，插件通过注册的测试 Provider 验证分页模板和候选查询的错误归因、参数绑定、单行结果、空结果、异常投影、旧权限码、次级 JDBC 异常和超时。上述验证覆盖调用路径，厂商数据库的语法和驱动行为仍以对应实库结果为准。

[会话预览回归](DatasetSqlPreviewRegression.java)检查受控模型在收到查询错误类别后能重新提交 SQL。该用例只交付纠正后通过预览的候选，另核对手动跨源读行失败时凭据保留的错误类别。测试同时核对建议卡、回读、执行审计及参数与预览行的隔离。物理表范围与字段依据分开验证，未预读的列由执行引擎判断。[计算字段预览回归](CalcFieldPreviewRegression.java) 在 H2 和 Calcite 上核对手写与助手预览的条件表达式、金额换算、空值处理和舍入。行权限、自定义筛选和外部筛选分别执行方言转换后的查询，核对布尔公式的分组与实际返回行。H2 另测 `bitCount` 实际执行和 `COUNT` 聚合占位。普通零参、错参及未知函数交给查询引擎处理。危险管理调用只验证执行前拒绝，覆盖 SQL 建议、候选公式、同画布公式和已保存的 SQL 节点。

正式编辑器的单轮交付回归使用 `--recovery-tools`。受控模型从正式会话入口返回解释、完整代码示例、仅卡片或随卡说明，检查工具拒绝后正文无法授予应用资格、模型密钥跨帧回显与推理字段隔离、就绪卡片在停止前可见、中断和游标补读后的候选身份、撤权及重答。该夹具验证交付契约。模型能否按自然提问自主解释、选表和提交建议，需要单独通过真实模型核对。

同一入口覆盖 SQL 候选检索和选表续问。在空登记目录和隔离 H2 上，受控模型分次查找中英文线索并比较候选字段。用例执行建议 SQL，核对每个用户只出现一次，并用执行编号回查模型和工具步骤。另一组用例在两轮之间改列名，分别提交手输编号和快捷选项，核对建议使用当前字段，选项中未经查证的附带表名仍被拒绝。

验收真实模型的编号回复时，在本机测试数据源准备两种歧义：多张表能回答同一业务问题，或同一张表有多个合理的统计口径。分别在新会话中手输编号和使用前端生成的快捷选项，按当次显示的文字核对选择。用执行编号检查第二轮读取的表、统计字段、检索次数和最终建议的引用校验状态。额外核对未选源时的生成请求，以及选源后可直接提交的无表查询。

正式 SQL 编辑器的历史字段回归使用 `--recovery-tools`。受控数据源在第一步返回 80 个独立标记字段，第二步中途停止。用步骤号追问其中两列时，首个模型请求没有历史字段明细，工具续调只收到所问的两列。回归另行计数业务元数据读取、数据源 READ 权限检查和从会话中选取的步骤快照。设置 `AI_SQL_HISTORY_BROWSER=1` 可让 Chrome 的正式编辑器通过同一服务执行该场景，`DATASET_SQL_ASSISTANT_PORT` 可指定夹具端口。设置 `AI_SQL_HISTORY_EVIDENCE` 为已有的临时目录，可保存该合成场景的完整上游请求体及计数。

连续对话回归：`--conversation` 检查首次绑定、切换、清空数据源和修改 SQL 后的真实模型请求历史、原始有效期、幂等续接及运行中拒绝续接；`--recovery-tools` 检查实际 SQL 场景的历史来源标注、切库后仅操作当前库、清空目标后保留工具历史但不开放工具、开头 system 消息中的 NONE 状态且状态提示不累积入历史、历史资源撤权后拒绝新请求和结果交付。`--recovery-tools` 还重放“有工具历史 → 清空选择 → 再查询 → 重新选择 → 再试试”，检查无工具时的 `tool_choice: none`、最新问题绑定当前目标、实际元数据调用目标、原始用户历史保留，以及伪造选择 JSON 只能作为用户文本。两条 Java 回归的受控模型均以 HTTP 400 拒绝历史中间的 system 消息，覆盖未选数据源提问后选择数据源追问、同步 turns 和工具续调的消息顺序兼容性。模型使用本机受控 HTTP 夹具，不代表真实模型回答质量验收。

`--conversation` 同时保留未执行会话、多轮完成及退役上下文、已完成的一次性结果，观察真实会话定时器跨越两次扫描的 2.2 秒空闲窗口，断言隔离 Hibernate SQL 和身份校验次数均为零；用户停用后仍能读取已受理结果，但新提问拒绝；资源撤权后读取仍被拒绝，已检测资源撤权的会话不能在恢复权限后复活。

活动读取回归使用真实 `AiAccess` 和受控授权 SPI：合成模型保持连接未结束时，连续三次增量读取的用户使用资格查询均为 0，2.2 秒活动巡检窗口也为 0。读取中途停用账号，本轮继续完成；下一次提问及手动重试拒绝，恢复启用后的新提问仅检查一次，同次受理/重试的幂等重发不重复查。自动重试跨停用继续执行。`--identity-scope`（也包含于 `--task-contracts`）覆盖服务端准入凭据、精确身份/组织/代理匹配、配置权限不复用、新准入不继承旧资格、嵌套及异常清理、显式线程传递和部署版本变化。查询计数是隔离夹具的授权 SPI 调用数，不代表完整产品所有 SQL；普通接口认证、资源权限、页面可用性和后台任务仍可能查库。

`uv run python tests/ai-service/run.py --metadata-tasks --ai-classpath <已有依赖类路径文件>` 使用本机 Chrome、已有的前端与 Playwright 依赖和隔离 H2。从英文 SQL 助手面板发出对话级语言要求，保持该对话打开，再从真实数据源「表与字段说明」和「表关联」组件提交后台任务。上游 HTTP 逐条核对系统指令和物理元数据，业务接口回读表、字段、关联的生成来源、人工保存保护和写回统计。身份、物理目录与模型答复受控，此项不评估真实供应商模型质量。可用 `AI_BROWSER_TEST_PORT` 选择 Vite 端口，默认 15494。

配置读取通过 Hibernate StatementInspector 按线程统计实际 SQL：`--conversation` 断言每次增量读取和活动巡检均为 0 次全局配置查询，空闲仍为零；在资源鉴权过程中关闭 AI 或完成关闭/重开，已受理回答继续完成，新提问在关闭期间拒绝，重新开启后保留聊天历史。自动重试同样跨越关闭继续使用原请求；`--recovery-tools` 在真实工具调用间修改模型、凭据、预算和超时并关闭 AI，验证本轮保持原快照、下轮使用新值；该工具夹具使用真实 AiAccess，断言中途用户停用不增加使用资格查询，恢复后的完整新工具问题只检查一次。`--runtime` 验证每次使用策略版本校验只查询一次全局配置和一次组织策略，下一次校验立即观察组织禁用/新版本、缺失策略继承全局，以及社区身份不查询组织策略。使用隔离 H2，不代表生产查询计划或多用户负载结果。

`ConversationRegression.java` runs actual dialogue MVC routes and real controlled loopback model HTTP, replacing only approved scene/identity/model boundaries. It covers multiround isolation and aggregate budgets, a first SSE increment while upstream is still blocked, fast private/token bursts under a five-second deadline with a deliberately slow scene READ boundary, cursor/terminal behavior, same-session and interactive admission, stop before/after the first delta, healthy parallel-stream isolation, cancellation history exclusion, protocol/output/UTF-8 failures, finite timeout, buffered-delivery permission revocation/configuration snapshots, active close/shutdown, and capacity recovery after an abandoned client. The same runner verifies one-shot capability submission without chat history, refusal of one-shot continuation, repeated-button capacity release, typed suggestions and fresh application authorization. It includes ToolConversationRegression through the actual SQL scene and the approved external DatasourceApi seam: actual table/field tool roundtrips, invalid candidate → model correction → PASS revalidation, split arguments, correlation/follow-up transcript, safe projection, invalid/out-of-scope calls, whole-round token reservations, definitions/results input budgets, repeat bounds, stop/late results and mid-tool READ revocation. `SqlStaticValidationRegression` independently covers the public pure validation boundary with the declared syntax/reference/security corpus and cancellation/deadline refusal. It also keeps the native synchronous SDK, original controlled transport/pool, community permission parity and keyring regressions. It starts neither DataEase nor a business database and calls no real model.

```sh
uv run python tests/ai-service/run.py --ai-classpath /path/to/current-runtime-classpath.txt
npm --prefix tests/browser test -- --config=playwright.dataset-sql-assistant.config.cjs
npm --prefix tests/browser test -- --config=playwright.dataset-calc-assistant.config.cjs
```

两组浏览器回归加载实际数据集 SQL 编辑器和计算字段抽屉，验证追问、工具明细、建议应用、停止、重答与重连。SQL 配置中的编辑器用例核对 `table_outside_task` 的步骤说明、旧结果兼容和整轮失败提示。共享面板用例覆盖增量回答跟随、上翻暂停、回到底部恢复和展开详情时的阅读位置。独立后台任务的幂等提交、撤销、结果读取、通知确认和原会话导入由下文的任务接口回归覆盖。

按[助手回归范围](../../docs/development/validation.md#助手回归范围)选择用例，核对[编辑器引用与生成依据](../../docs/ai/conversation.md#编辑器引用与生成依据)。

- [SQL 引用用例](../browser/specs/dataset-sql-assistant-reference.spec.cjs)同时检查两个编辑器。核对「引用到助手」位于代码区下方，收起助手或确认 AI 停用后按钮消失，多行原文可展开。SQL 用例还核对发送时固定的版本，以及修改草稿后排除旧预览。
- [计算字段引用用例](../browser/specs/dataset-calc-assistant-reference.spec.cjs)检查切换引用、定位原提问和保留待发追问。[计算字段多轮对话用例](../browser/specs/dataset-calc-assistant-turns.spec.cjs)检查取消指定后能否自动沿用仍适用的建议。

计算字段的定向后端入口为 `uv run python tests/ai-service/run.py --recovery-tools --ai-classpath /path/to/current-runtime-classpath.txt`。受控模型覆盖正文示例与建议卡、同名字段澄清和本轮纠正、参数归属、候选顺序校验、失败反馈、建议应用、方言及画布限制。实际模型能否按自然提问选择解释、生成或修正，需要在编辑器中另行核对。脚本随后运行 `CalcFieldPreviewRegression`，用合成数据在 H2 的 MySQL 兼容模式和 Calcite 上区分一行 SQL `NULL`、一行空文本、零行和执行错误，并核对文本公式的实际预览值。上面的 `playwright.dataset-calc-assistant.config.cjs` 覆盖入口可见性、明细预览、零行建议的应用以及三种界面语言的无样本提示。

原生函数参数回归先手写 `TIMESTAMPDIFF(HOUR, [开始时间], [结束时间])`，再由另一个计算字段引用它并用 `/ 24.0` 换算为天。直连和跨源预览都要从 23:00 到次日 01:00 算出 2 小时，保存前校验通过后，助手预览应返回 `DETAIL_PASS`。这里用常量构造时间列，未覆盖 Calcite 将计算下推到物理表的行为。另用 [CalcFieldValidatorTest](../../core/core-backend/src/test/java/io/dataease/engine/calc/CalcFieldValidatorTest.java) 检查原文保留、嵌套引用、图表独立保存、隐藏列重名以及无法确认查询输出范围时的拒绝行为。

输出列名回归应同时覆盖直接输出物理列和使用别名的查询。用 ES 验证 `CONVERT([金额], INTEGER)`，用插件比较自动别名和保留的同名别名。将同名列分别设为未选、内层已输出、仅在外层隐藏。后两种情况即使引用字段列表里没有这列，也必须在查询前拒绝。

关闭 AI 后，在图表中新建计算字段 A，再用 B 引用 A，C 引用 B。保存、清空持久化会话后重读并实际取数。修改 A 的时间单位，核对 B、C 的结果、参数覆盖和无关存量公式。再让内层输出列与单位重名，分别验证直接保存、引用保存、编辑及引用数据集计算字段均被拒绝，重读确认未写入。检查重复引用只编译一次，无独立参数时不编译。表目录查询应在写事务外，写入失败后应能回滚。

用[受控会话](CalcFieldCorrectionBatchRegression.java)一次提交两个候选。首条自身与输出列重名时应返回 `INVALID / invalid_formula`，同批第二条通过后仅有一条建议。将同样的冲突放到其他字段或引用链中，预期首条 `PREVIEW_FAILED / dataset_preview_failed`、第二条 `DEFERRED`，没有可应用建议。[未保存的 SQL 节点](CalcFieldRegression.java)复用已核验的输出列，检查预览保留原 SQL 和参数、应用成功建议不重复查询、失败候选不可应用，以及凭据失效或调用危险函数时拒绝预览。

在[列权限回归](CalcFieldRegression.java)中同时隐藏同名列和包含冲突参数的存量计算字段。候选即使只引用可见列，也应返回 `dataset_preview_failed`，不执行查询、不给出建议。另用[实际编译器](CalcFieldPreviewRegression.java)验证草稿省略已保存的别名时，手动预览与保存校验都在查询前拒绝重名参数，每次只读取一次对应字段。

用真实模型核对纠错时，分别验证正确公式、错误单位 `HOURR`、自主选择函数和目标参数与输出列重名。以 MySQL 或 MariaDB 为例，保留两个可见时间字段，让第三列以 `hour` 输出并保持勾选，分别设置禁用和脱敏。草稿中省略第三列的别名。按编辑器当前草稿传入 `TIMESTAMPDIFF(HOUR, [开始时间], [结束时间])`，只要求复核、计算完整小时数并在需要时修正和验证。提问中不指定替代函数、单位或引号。

检查下一次模型请求。目标参数冲突和无法确认输出列的独立参数应收到相同的 `invalid_formula` 和等价改写提示，拼写错误应收到可披露的数据库诊断。检查受限字段没有进入模型上下文或助手预览 SQL。建议通过后，将同一条预览 SQL 放到不同样本上核对。09:50 到 14:10 应得 4，反向应得 -4。09:50 到 10:10 正反向均应得 0，23:25 到次日 01:26 应得 2。记录建议、应用检查和回填原画布后的手动预览及保存校验结果。用未勾选列和已更名的输出列作为对照。H2 的带引号时间单位写法仅适用于支持该语法的引擎。

When reusing an older `CoreApplication.jar`, `--ai-classpath` may include current compiled SDK/dependency directories as well as jars. The runner prioritizes the compiled test/source overlay and those current directories before the packaged baseline. The installed license SDK must match the current parent version. No product Maven lifecycle or dependency download is performed by the runner.

## 独立后台任务回归

```sh
uv run python tests/ai-service/run.py --task-contracts
uv run python tests/ai-service/run.py --only-tasks
uv run python tests/ai-service/run.py --task-idle
```

沿同一 runner 的既有依赖前提，`--task-contracts` 是公开 MVC/JSON 的快速红绿入口：幂等受理、改输入拒绝、重试键绑定原尝试、字符串 ID、有界准入、后台整次任务名额及工具、撤权读取与安全取消、连续终态提交失败恢复。测试身份和业务场景受控，传输调用真实本机合成模型 HTTP，元数据库为隔离 H2。离线 Hibernate 检查 PostgreSQL/MySQL/H2 的字符字段 DDL/JDBC 映射，不等于这些数据库全部实测。

`--only-tasks` 还运行 TaskClusterRegression：拥有随机 loopback 端口的 H2 TCP 与独立 JVM 后端节点，通过真实 HTTP 访问实际 MVC/API/runtime/JPA。覆盖同时受理/只领取一次、跨节点取消、超过前台租期无轮询完成、QUEUED 跨进程恢复、进程 STOP/CONT 与过期归属 fencing、禁止自动续跑、全部节点重启后的持久结果，以及本人/撤权拒绝与仅进行中列表。进程、数据库和临时目录均由夹具创建并清理，不启动完整 DataEase，不使用产品登录凭据或业务数据库；不冒称 XPack 多组织权限、真实模型或 Redis 交互全局限额验收。完整默认回归包含本组测试并保留原前台/SDK 回归。

`--task-idle` 是空闲调度的独立红绿入口：通过隔离 H2 的实际执行统计，观察全空、仅历史终态、AI 关闭三种状态各 4 秒的任务 SQL、调度行锁及正文查询；心跳单独计数并断言为零。断言每窗口任务 SQL 不超过 8 次且仍存在兜底探测、无调度锁或正文读取。实际 HTTP 提交分别覆盖本机唤醒、无调度器的另一 JVM 受理后被工作节点发现、重新启用后继续处理新任务；记录受理到领取耗时，正常隔离环境上限为 2 秒加 500ms 测试调度容差。该容差不扩大产品承诺。`--task-contracts` 同时覆盖受理提交失败回滚后，超过兜底间隔仍没有任务或模型请求。性能统计只代表此隔离库与实际运行版本，不代表所有生产数据库的查询计划或容量。

`--task-idle` 还检查单节点慢速初始资源读取期间，另一空位可以独立完成任务。它在领取提交前设置受控屏障，验证已有执行的心跳不被领取事务阻塞；验证超过 15 秒的活动任务持续续约、空闲超过租期后仍可用新身份领取且清理旧租约，并暂停一个受控工作 JVM：租约有效时另一空闲节点只做轻量探测，租约过期后即使没有排队任务也会恢复 INTERRUPTED，旧节点继续运行后的迟到结果不能提交。终态提交失败时的运行槽和心跳保持由 `--task-contracts` 覆盖。

`--task-scheduling` 在原公平性/容量回归后连续执行 12 轮“领取后立即降低容量”，覆盖模型初始化与配置发布的竞态；不以等待模型已开始来跳过该窗口。

### 后台解析进度时序

```sh
uv run python tests/ai-service/run.py --task-progress
# 最小合法响应：真实loopback任务HTTP、一个1KiB private帧、短回答、5秒期限、隔离JDBC每执行2ms延迟
uv run python tests/ai-service/run.py --task-progress --progress-case text-burst --progress-frames 1 --progress-private-chars 1024 --progress-delay-ms 2
```

入口使用实际任务 MVC/API、JPA 迁移/存储、runtime/transport 和真实 SQL scene；模型与 DatasourceApi 身份/元数据边界受控。`--task-progress` 比较 text/sql 两种路径的普通短文本与 512 个合法 private 帧（共 4096 字符），SQL 路径实际调用 list_tables 并续轮。断言上游已结束的合法短响应在原 5 秒允许期限内持久 COMPLETED，private 内容不输出，也不靠超限制造失败。fixture 只为自己的 H2 连接增加有限 JDBC 时延；可选 `--progress-delay-scope state|other` 隔离 attempt/node SELECT 与其他 SQL 的时序，不连接产品库。此断言检验用户可见完成/超时及结果，不以私有方法次数代替行为。默认完整和 `--only-tasks` 回归包含这组时序；快速 `--task-contracts` 可排除它。

后台私有解析/校验热循环只检查本地 run、停止和 deadline；调度器仍周期检查持久状态，并在模型发送、工具边界、最终结果与用户交付前复核完整授权/归属。持久取消/节点失效以数据库 fence 裁决，不能因为减少逐字符数据库往返而放宽迟到提交。

## 任务迁移升级回归

`uv run python tests/ai-service/run.py --task-upgrade --ai-classpath <已有依赖 classpath 文件>` 使用真实启动监听器与隔离 H2（关闭 ddl-auto），覆盖原 dev-v3 已完成 2.44、旧 2.45 失败重试和已有 AI 配置、任务及菜单的升级。另覆盖已完成旧 2.60 的库。检查升级后版本记录、配置和已有任务是否保留，再次启动是否跳过已完成迁移。预期版本序列见[迁移用例](TaskMigrationRegression.java)。

## Declared resource mutex regressions

```sh
uv run python tests/ai-service/run.py --task-mutex --ai-classpath /path/to/existing-classpath.txt
uv run python tests/ai-service/run.py --task-structure --ai-classpath /path/to/existing-classpath.txt
uv run python tests/ai-service/run.py --task-structure-nodes --ai-classpath /path/to/existing-classpath.txt
uv run python tests/ai-service/run.py --task-upgrade --ai-classpath /path/to/existing-classpath.txt
```

`--task-mutex` uses independent real HTTP/MVC/runtime/JPA JVMs sharing an owned H2 TCP database and controlled scene, identity and loopback-model boundaries. It covers overlapping batches and races, queue rejection without residue, task/retry replay, own-task location and cross-owner privacy, different datasources/operations, undeclared SQL, accepted queue expiry, complete/cancel/execute-timeout release, held automatic-backoff claims and cancellation, node lease fencing and late old results against a replacement owner. It observes public responses rather than treating local executor state as the lock.

`--task-structure` uses the actual controlled structure scene and SQL scene with an approved external DatasourceApi/permission fixture. It verifies authoritative canonical names, metadata reads outside metadata transactions, a changed field snapshot refused before model send, and an explanation-only result. No candidate SQL, data row read or source business write is allowed by the datasource fixture. `--task-upgrade` exercises the real startup/version boundary through ordered resource migration `2.54` and repeat startup.

`--task-structure-nodes` persists actual SQL/structure scene contexts and reads them in 12 independent JVMs, requiring different immutable-map iteration orders. Unchanged metadata authorizes both current contexts and legacy raw-JSON fingerprints; changed field names, types, comments, column order/count, table names, datasource revision and revoked READ remain rejected. Legacy compatibility requires the exact instruction prefix, matching original raw projection hash and strict complete JSON object parsing. The fixture uses only the DatasourceApi/identity seams and temporary context files, with no model or database access. It also runs in `--task-structure`, default and `--only-tasks` suites.

These fixtures use synthetic identities and models, owned H2 and loopback ports. They do not establish real XPack licensing/workspace authorization, live database dialect compatibility, current configured-model behavior or product Redis cluster admission; record those independently. The controlled scene is resource-mutex acceptance and read-only structure explanation, not semantic generation or business delivery.

## 留存配置与正式清理回归

`uv run python tests/ai-service/run.py --retention --ai-classpath <既有依赖classpath文件>` 在独立 H2 样本上，通过公开设置/任务/审计 HTTP 与正式 `AiRetentionCleanup.clean()` 验证：默认值与管理员配置、旧请求兼容及 CAS、结果到期前后读取、通知确认、过期旧提交/重试/会话投递拒绝、混合尝试及运行/排队资源保护、交付分项提交失败、审计条目与父记录原子清理失败重跑、并发清理、晚到审计写入及定时缺口修复防复活。审计及清理结果只在隔离库读取观察。

同一入口执行 2.56/2.58 的 MySQL/PostgreSQL/H2 方言注册表迁移及部分迁移重试，并验证审计期限补记、运行中任务保护、已完成条目保留和迟到写入隔离；承载数据库均为隔离 H2，不代表真实 MySQL/PostgreSQL 迁移。验证旧版本升级后是否保留已有期限、配置和任务记录，见[任务迁移升级回归](#任务迁移升级回归)。已安装的真实 Vue/Playwright 配置回归中含独立留存字段及保存校验；这些隔离入口均不代替真实登录、配置模型或许可环境验收。

`uv run python tests/ai-service/run.py --audit-recovery --ai-classpath <既有依赖classpath文件>` 通过独立 JVM、共享隔离 H2 和本机合成模型验证实际工作进程被强制结束后，其他节点补记中断审计。覆盖执行开始后修改留存配置仍采用原快照、保留已采集请求、缺失结果不伪造、不重发模型，以及到期清理重复执行。运行期不连接产品数据库或已配置模型。

`uv run python tests/ai-service/run.py --audit --ai-classpath <既有依赖classpath文件>` 的原生 SDK 回归在同一可信上下文中连续调用本机合成模型，并通过公开审计 HTTP 确认两次请求与响应都保留；普通完成记录允许后续合法调用，只有清理补记标记会阻止迟到条目。

`uv run python tests/ai-service/run.py --metadata-audit --ai-classpath <既有依赖classpath文件>` 使用隔离 H2 和回环模型，通过真实数据源语义补全接口提交任务，再用调用记录接口核对两表的模型步骤、任务终态、重试、留存和历史编号。该回归只调用后端 HTTP 接口。

## Dynamic AI policy closure

`--runtime` additionally verifies that a native model context cannot revive after a complete public HTTP off/on cycle and a fresh context may run.

`uv run python tests/ai-service/run.py --task-policy --ai-classpath <existing-classpath-file>` exercises the public configuration/task/usage APIs across independent JVMs on owned shared H2. It covers queue/run cancellation, exact resource release, late output, full-capacity revocation, technical backoff and tool shutdown. Pausing one JVM for the complete off/on interval verifies that a valid foreground session still accepts a manual follow-up. Background tasks cancelled by shutdown stay cancelled.

`uv run python tests/ai-service/run.py --disabled-errors --ai-classpath <existing-classpath-file>` checks refusal responses through the task and conversation MVC controllers and `GlobalExceptionHandler` using loopback HTTP and isolated H2.

- Disabling AI globally or for an organization blocks new tasks, retries and existing task reads with HTTP 403 and code `70001`. Contract 2 returns `FORBIDDEN` with `i18n_ai_disabled` or `i18n_ai_organization_disabled`. Legacy responses omit this metadata. The test also checks administrator settings access, unaffected organizations, cancellation reasons, refusal of new questions and conversation context after re-enabling AI. The task read uses a cancelled queued attempt. Separate tests cover completed results and administrator audits.
- Disabling the selected model blocks a new question without calling the model. Contract 2 returns HTTP 409, `CONFLICT` and `i18n_ai_model_disabled`. The legacy contract returns HTTP 500. Both retain business code `500`. After re-enabling the model, the test manually submits a different question in the same session with the original submission key. Only that question reaches the local test model, exactly once.

`--conflict-errors` uses the same actual MVC advice and isolated database to verify changed-input submissions, mismatched retry attempts, queue/user/resource admission conflicts and an active origin conversation delaying background-result import. Each uses existing business code50005/CONFLICT (HTTP409 under both contracts) and its original safe message key; literal business code409 is not an HTTP status. A controlled loopback model holds the original turn busy; failed imports preserve delivery, and later repeated imports append the completed result once without rerunning the task.

Migration 2.57 adds monotonic `usage_epoch` fences to global and organization AI policy. Only shutdown increments the affected epoch; capacity, recovery and retention changes preserve valid work. Background tasks and native SDK model contexts bind the current epoch. Foreground conversations check current policy for each new attempt and keep the accepted configuration through tool calls, automatic retries and corrections. `/ai/availability` exposes only the current authenticated usage state and revision.

The licensed AI authorization SPI requires explicit `Boolean.TRUE` (`checkAiAllowed`). Defaults, missing implementations and intercepted null results deny licensed AI usage and configuration, not only the audit endpoint. Community access reuses the authenticated built-in admin in core and does not call `checkAiCommunityAllowed` or `checkAiCommunityAccess`; their SDK contracts remain for compatibility. The adapter requires the new SDK common scope class; previous audit-only old-SDK compilation does not establish compatibility for it. Deploy the matching public SDK, extension adapter and core together; an old extension cannot silently authorize the new capability. `io.dataease.ai.security.identity.AiOwnerContext` owns the SDK identity state with a package-private installer used only by the verified server-owned identity scope. The old package and compatibility entry have been removed; SDK, core and extension consumers must be built and delivered together. Identity-scope regressions verify scoped readers, cleanup after exceptions and the absence of a public installer; private authorization regressions exercise the shared identity class and current cache rules. It cannot be selected by an HTTP argument/header and never grants permissions. Current account, real membership and resource authorization still apply before and after work; changing the current browser space does not rewrite a background owner.

## 模型默认长度与截断提示回归

`uv run python tests/ai-service/run.py --model-limits --ai-classpath <已解析的依赖类路径文件>` 验证默认跟随模型、0/64K/1M 设置、真实本机模型 HTTP 参数省略、普通/工具增量响应，以及与模型发送相关的配置权限、非法输入、版本冲突和旧客户端省略字段。2.62 为每次提问的模型请求上限补入默认值 12。回归也覆盖 2.59 修复 Hibernate 隐式 0 值后的配置保存前提。2.59 修复任务容量、重试等待和留存天数的不合法值；保留合法的 0 次重试、已有自定义长度及历史执行快照。`--conversation` 验证完整对话协议（含同步/增量截断专用错误），`--recovery-tools` 验证工具协议、实际模型请求次数、每次请求的输出上限，以及两个编辑器失败事件与授权审计的对应关系。设置 `AI_EDITOR_BUDGET_BROWSER=1` 后，该回归还会通过浏览器连接同一个隔离服务，检查请求次数耗尽和模型认证失败的页面提示。

页面定向回归使用 `npm --prefix tests/browser test -- --config=playwright.ai-service.config.mjs --grep '长度保留编辑文本和单位'`。正式 SQL 编辑器的截断提示由 `playwright.dataset-sql-assistant.config.cjs --grep 'truncated response'` 覆盖。

## 社区 AI 身份分流回归（2026-12-02）

社区 AI 使用与配置在核心复用已认证 admin，不调用 XPack 专属社区检查。以下定向入口均重新编译当前源码，使用合成许可证和身份、隔离 H2，不改变产品许可证或业务数据：

```sh
uv run python tests/ai-service/run.py --identity-scope --xpack --ai-classpath /tmp/ai-dependencies
uv run python tests/ai-service/run.py --community --ai-classpath /tmp/ai-dependencies
uv run python tests/ai-service/run.py --task-contracts --xpack --ai-classpath /tmp/ai-dependencies
```

`--community` 验证 admin 使用系统默认模型、历史企业组织策略冻结、组织写入拒绝，以及普通账号、匿名、分享身份、代理不能复用 admin 模型。`--identity-scope` 验证真实替补部署、加载 XPack 但无有效许可证、未建立身份的线程拒绝、受信后台作用域与已受理问题跨线程、许可证源故障和身份清理。合成 XPack 社区检查一旦被调用立即抛出断言；企业授权仍要求显式允许。旧 SDK 社区方法保留兼容，但不再处于 XPack 许可证排除列表。

未覆盖真实模型、完整产品浏览器联调、部署混淆产物及生产数据库。核心与 XPack 配套交付时先更新核心社区分流，再收紧旧 XPack 社区接口许可证边界；不自动提交或部署。

本次结果：修改前身份专项触发 `community AI must not query XPack authorization`；修改后 identity-scope/xpack、community 模型专项及 task-contracts/xpack 均通过。扩展回归包含 SQL 静态边界 77 项断言、AI 基础回归 50 项断言，以及 SQL 助手实际 MVC 允许/拒绝、后台任务、本地合成模型请求和企业真实 H2 账号/角色/成员关系回归。未进行完整产品部署验证。

## 社区 admin 与企业权限重点回归（2026-12-03）

本轮重新编译当前源码，分别执行 `--identity-scope --xpack`、`--community`、`--task-contracts --xpack`。新增企业配置权限独立性断言：允许使用模型不授予配置菜单权限，配置拒绝不能降级为社区放行；恢复配置授权后允许。

社区模型专项覆盖已认证 admin 成功调用系统默认模型，历史企业普通账号、匿名、分享凭证和代理身份拒绝；核心社区路径一旦调用 XPack 社区检查，夹具直接抛出断言。身份专项覆盖已受理问题跨线程、受信后台身份恢复、不同用户隔离、许可证变更及异常清理。企业扩展专项使用内存 H2 的真实账号、角色和成员关系检查，覆盖跨组织、代理范围、禁用账号及成员撤销；SQL 助手 MVC 另覆盖企业 READ 允许/拒绝和权限提供方缺失拒绝。

这些是隔离回归，未登录产品环境、修改真实许可证或调用真实模型，不代表完整部署、网关和浏览器端到端验收。

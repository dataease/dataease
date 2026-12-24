# 资源移动交付拆分清单

后续范围调整：普通权限读取已取消全局版本比较、自动重试及非 RC 事务的冲突拒绝，保留绕过权限缓存的数据库查询和原事务。移动结构锁、写入与移动的必要协调、权限和业务数据的原子更新及保存版本保护继续保留。数据源普通编辑取消完整预检配置快照拒绝，扩展表单普通编辑取消名称及时间戳冲突；本轮进一步取消全局权限版本读写；普通修改、重命名采用当前目录并在锁内验权，不因旧 pid 拒绝。创建、移动、首次归档和复制的必要目录保护及独立保存版本校验保留。下文是原资源移动提交的历史拆分记录。

下文记录资源移动初始实现阶段的历史拆分与审计，不代表本轮提交范围；本轮以顶部范围调整和实际 PR 差异为准。

## 单元与依赖

- A 为六类移动本体，包括 API 选项、业务所属、快照、ACL 移动和共用弹窗。企业移动依赖 B 的完整权限一致性契约及迁移。
- B 为一致性基础设施，包括协调锁、权限版本、fresh 读取、参与写方以及默认 RR 的入口兼容。迁移先行，参与服务配套升级后启用企业移动。B 不得只删除缓存旁路或个别 RR 检查。
- C 为数据源新建执行状态、补偿归属和错误提示修复。当前实现使用 B 的公共锁契约，按该依赖构建；A/C 重叠的最终目标和重名检查属于移动的必要集成。
- 原型 work/ 不纳入产品交付。各单元的回归随代码保留，跨单元场景作为组合验收，不以删除测试压缩文件数。

## 重叠文件的差异块归属

| 文件或方法                                                                                              | A 差异块                                           | B 差异块                                        | C 差异块                                             |
| ------------------------------------------------------------------------------------------------------- | -------------------------------------------------- | ----------------------------------------------- | ---------------------------------------------------- |
| DatasetGroupManage                                                                                      | move/业务所属/旧 pid 校验                          | guard 调用、tree 与 preview 的 RC               | 无                                                   |
| CoreVisualizationManage、DataVisualizationServer                                                        | move、首次归档、主表与已有快照定向更新             | 创建/改名/删除/发布的协调、tree RC              | 无                                                   |
| CoreResourceMoveStore、LocalResourceMoveCoordinator                                                     | pid/组织核对、同父无操作、业务移动及 provider 调用 | 先取纯锁、实际更新后 markChanged                | 无                                                   |
| DataSourceManage、DatasourceServer、DatasourceSaveOrchestrator                                          | 最终目标/旧 pid/重名复核及删除边界                 | 结构协调、实际/保守变更标记；失败结果确认只取锁 | 新建执行记录 CAS、配置与终态同事务、失败解析及补偿   |
| DatasourceMetadataAccess、EngineManage                                                                  | 删除/重建与移动的结构排他                          | lockForChange 保守推进                          | 无                                                   |
| DatasourceSyncManage、四个 WriteStrategy、DatasourceTaskServer、CalciteProvider、执行记录 Repository    | 无                                                 | 沿其业务提交者取得协调锁                        | 新建回执、严格创建、专属清理、条件确认、重复主键提示 |
| MaterialImportAspect、VisualizationLinkJumpService、DatasetTableFieldManage、ExportCenterDownLoadManage | 无                                                 | 对应普通入口局部 RC，完整授权读取块             | 无                                                   |
| share/manage 三个文件                                                                                   | 分享绑定及原身份语义依旧                           | 一致性读取与事务边界                            | 无                                                   |
| SDK API/DTO、前端六入口及共用组件                                                                       | 移动契约及交互                                     | 无                                              | 无                                                   |
| SDK resource/move                                                                                       | 移动 command/options/plan/provider/coordinator     | guard/read/scope 公共契约                       | C 使用 guard                                         |
| 实体/Repository/索引迁移                                                                                | 精确 pid 分页及主表/快照定向写                     | guard 初始化及权限投影索引配套                  | 执行记录的条件状态更新                               |
| i18n/core\*                                                                                             | 后代拒绝文案                                       | 无                                              | Excel 重复主键业务提示                               |

## 主仓产品文件清单

- core/core-backend/src/main/java/io/dataease/config/MaterialImportAspect.java
- core/core-backend/src/main/java/io/dataease/dataset/manage/DatasetGroupManage.java
- core/core-backend/src/main/java/io/dataease/dataset/manage/DatasetTableFieldManage.java
- core/core-backend/src/main/java/io/dataease/dataset/server/DatasetTreeServer.java
- core/core-backend/src/main/java/io/dataease/datasource/dao/auto/repository/CoreDatasourceRepository.java
- core/core-backend/src/main/java/io/dataease/datasource/dao/auto/repository/CoreDatasourceSaveExecutionRepository.java
- core/core-backend/src/main/java/io/dataease/datasource/manage/DataSourceManage.java
- core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceMetadataAccess.java
- core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceSaveOrchestrator.java
- core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceSyncManage.java
- core/core-backend/src/main/java/io/dataease/datasource/manage/EngineManage.java
- core/core-backend/src/main/java/io/dataease/datasource/provider/CalciteProvider.java
- core/core-backend/src/main/java/io/dataease/datasource/server/DatasourceServer.java
- core/core-backend/src/main/java/io/dataease/datasource/server/DatasourceTaskServer.java
- core/core-backend/src/main/java/io/dataease/datasource/strategy/ApiWriteStrategy.java
- core/core-backend/src/main/java/io/dataease/datasource/strategy/DatasourceCreateReceipt.java
- core/core-backend/src/main/java/io/dataease/datasource/strategy/DatasourceWriteStrategy.java
- core/core-backend/src/main/java/io/dataease/datasource/strategy/ExcelRemoteWriteStrategy.java
- core/core-backend/src/main/java/io/dataease/datasource/strategy/ExcelWriteStrategy.java
- core/core-backend/src/main/java/io/dataease/datasource/strategy/NormalDbWriteStrategy.java
- core/core-backend/src/main/java/io/dataease/exportCenter/manage/ExportCenterDownLoadManage.java
- core/core-backend/src/main/java/io/dataease/listener/sql/ResourceMoveGuardInit.java
- core/core-backend/src/main/java/io/dataease/resource/CoreResourceMoveStore.java
- core/core-backend/src/main/java/io/dataease/resource/LocalResourceMoveCoordinator.java
- core/core-backend/src/main/java/io/dataease/share/manage/ShareAuthorizationManage.java
- core/core-backend/src/main/java/io/dataease/share/manage/ShareTicketManage.java
- core/core-backend/src/main/java/io/dataease/share/manage/XpackShareManage.java
- core/core-backend/src/main/java/io/dataease/visualization/dao/auto/mapper/DataVisualizationInfoRepository.java
- core/core-backend/src/main/java/io/dataease/visualization/manage/CoreVisualizationManage.java
- core/core-backend/src/main/java/io/dataease/visualization/server/DataVisualizationServer.java
- core/core-backend/src/main/java/io/dataease/visualization/server/VisualizationLinkJumpService.java
- core/core-backend/src/main/resources/i18n/core.properties
- core/core-backend/src/main/resources/i18n/core_en_US.properties
- core/core-backend/src/main/resources/i18n/core_zh_CN.properties
- core/core-backend/src/main/resources/i18n/core_zh_TW.properties
- core/core-frontend/src/components/handle-more/src/DvHandleMore.vue
- core/core-frontend/src/locales/en.ts
- core/core-frontend/src/locales/tw.ts
- core/core-frontend/src/locales/zh-CN.ts
- core/core-frontend/src/views/common/DeResourceTree.vue
- core/core-frontend/src/views/common/ResourceMoveDialog.vue
- core/core-frontend/src/views/common/resourceMove.ts
- core/core-frontend/src/views/pages/menu/data/data-filling/manage/index.vue
- core/core-frontend/src/views/pages/menu/spreadsheet/index.vue
- core/core-frontend/src/views/pages/visualized/data/dataset/index.vue
- core/core-frontend/src/views/pages/visualized/data/datasource/index.vue
- sdk/api/api-base/src/main/java/io/dataease/api/dataset/DatasetTreeApi.java
- sdk/api/api-base/src/main/java/io/dataease/api/dataset/union/DatasetGroupInfoDTO.java
- sdk/api/api-base/src/main/java/io/dataease/api/ds/DatasourceApi.java
- sdk/api/api-base/src/main/java/io/dataease/api/ds/vo/BusiCreateFolderRequest.java
- sdk/api/api-base/src/main/java/io/dataease/api/spreadsheet/SpreadsheetApi.java
- sdk/api/api-base/src/main/java/io/dataease/api/spreadsheet/dto/SpreadsheetEditor.java
- sdk/api/api-base/src/main/java/io/dataease/api/spreadsheet/vo/SpreadsheetTreeVO.java
- sdk/api/api-base/src/main/java/io/dataease/api/visualization/DataVisualizationApi.java
- sdk/api/api-base/src/main/java/io/dataease/api/visualization/request/DataVisualizationBaseRequest.java
- sdk/api/api-base/src/main/java/io/dataease/api/xpack/dataFilling/DataFillingApi.java
- sdk/api/api-base/src/main/java/io/dataease/api/xpack/dataFilling/dto/DataFillingDTO.java
- sdk/common/src/main/java/io/dataease/dao/auto/entity/CoreDatasetGroup.java
- sdk/common/src/main/java/io/dataease/dao/auto/entity/CoreDatasource.java
- sdk/common/src/main/java/io/dataease/dao/auto/entity/DataVisualizationInfo.java
- sdk/common/src/main/java/io/dataease/dao/auto/entity/PerBusiResource.java
- sdk/common/src/main/java/io/dataease/dao/auto/repo/PerBusiResourceRepository.java
- sdk/common/src/main/java/io/dataease/initSql/SqlIndexSupport.java
- sdk/common/src/main/java/io/dataease/model/BusiNodeVO.java
- sdk/common/src/main/java/io/dataease/resource/ConsistentResourcePermissionRead.java
- sdk/common/src/main/java/io/dataease/resource/DatabaseResourceMoveGuard.java
- sdk/common/src/main/java/io/dataease/resource/move/ResourceMoveCommand.java
- sdk/common/src/main/java/io/dataease/resource/move/ResourceMoveCoordinator.java
- sdk/common/src/main/java/io/dataease/resource/move/ResourceMoveGuard.java
- sdk/common/src/main/java/io/dataease/resource/move/ResourceMoveOptions.java
- sdk/common/src/main/java/io/dataease/resource/move/ResourceMovePermissionProvider.java
- sdk/common/src/main/java/io/dataease/resource/move/ResourceMovePlan.java
- sdk/common/src/main/java/io/dataease/resource/move/ResourcePermissionRead.java
- sdk/common/src/main/java/io/dataease/resource/move/ResourcePermissionScope.java

## 本轮收窄的准确范围

锁与版本推进已分离，只有同父移动、空授权/空复制、失败结果确认和角色改名等已列明路径精确避免版本推进。其他原写入口仍保守标记潜在变更，可能包括等值写或零行更新。本清单不声称工作区文件数已经减少，也不声称所有语义无操作都被精确识别。

## 写方审计

下表由本轮最终源码中的锁调用、显式标记及 Write 注解生成。相邻同名方法按源码行号区别重载。

- core/core-backend/src/main/java/io/dataease/dataset/manage/DatasetGroupManage.java 第 139 行，save，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/dataset/manage/DatasetGroupManage.java 第 182 行，innerEdit，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/dataset/manage/DatasetGroupManage.java 第 204 行，innerSave，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/dataset/manage/DatasetGroupManage.java 第 232 行，delete，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/manage/DataSourceManage.java 第 134 行，innerSave，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/manage/DataSourceManage.java 第 184 行，checkEditForCommit，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/manage/DataSourceManage.java 第 208 行，innerEdit，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/manage/DataSourceManage.java 第 219 行，innerEditName，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceMetadataAccess.java 第 37 行，deleteDatasource，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceSaveOrchestrator.java 第 68 行，commitPlannedCreate，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceSaveOrchestrator.java 第 83 行，commitCreate，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceSaveOrchestrator.java 第 111 行，resolveCreateFailure，resourceMoveGuard.lock();
- core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceSaveOrchestrator.java 第 128 行，commitStatus，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/manage/EngineManage.java 第 304 行，saveDemoDatasource，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/server/DatasourceServer.java 第 296 行，reName，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/server/DatasourceServer.java 第 322 行，createFolder，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/datasource/server/DatasourceServer.java 第 668 行，delete，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/resource/CoreResourceMoveStore.java 第 164 行，move，guard.markChanged();
- core/core-backend/src/main/java/io/dataease/resource/LocalResourceMoveCoordinator.java 第 36 行，execute，guard.lock();
- core/core-backend/src/main/java/io/dataease/resource/LocalResourceMoveCoordinator.java 第 49 行，execute，guard.markChanged();
- core/core-backend/src/main/java/io/dataease/visualization/manage/CoreVisualizationManage.java 第 143 行，delete，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/visualization/manage/CoreVisualizationManage.java 第 200 行，preInnerSave，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/visualization/server/DataVisualizationServer.java 第 453 行，saveCanvas，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/visualization/server/DataVisualizationServer.java 第 611 行，saveCanvas，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/visualization/server/DataVisualizationServer.java 第 768 行，updateCanvas，if (!contentOnly) resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/visualization/server/DataVisualizationServer.java 第 874 行，updatePublishStatus，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/visualization/server/DataVisualizationServer.java 第 905 行，recoverToPublished，resourceMoveGuard.lockForChange();
- core/core-backend/src/main/java/io/dataease/visualization/server/DataVisualizationServer.java 第 928 行，updateBase，resourceMoveGuard.lockForChange();

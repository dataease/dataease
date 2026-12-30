package io.dataease.api.ds;

import com.github.xiaoymin.knife4j.annotations.ApiSupport;
import io.dataease.api.ds.vo.*;
import io.dataease.auth.DeApiPath;
import io.dataease.auth.ConfigurationSecurity;
import io.dataease.auth.DePermit;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.*;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.model.BusiNodeRequest;
import io.dataease.model.BusiNodeVO;
import io.dataease.model.ResourceDeleteRequest;
import io.dataease.result.PageResult;
import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static io.dataease.constant.AuthResourceEnum.DATASOURCE;

@Tag(name = "数据源管理:基础")
@ApiSupport(order = 969)
@DeApiPath(value = "/datasource", rt = DATASOURCE)
public interface DatasourceApi {
    /**
     * 查询数据源树
     *
     * @param keyWord 过滤关键字
     * @return
     */
    @GetMapping("/query/{keyWord}")
    @Operation(summary = "查询")
    @ConfigurationSecurity(maskedResponse = {"configuration", "paramsStr", "apiConfigurationStr"})
    List<DatasourceDTO> query(@PathVariable("keyWord") String keyWord);

    @PostMapping("/save")
    @Operation(summary = "保存")
    @ConfigurationSecurity(encryptedRequest = true, maskedResponse = {"configuration", "paramsStr", "apiConfigurationStr"})
    DatasourceDTO save(@RequestBody BusiDsRequest dataSourceDTO) throws DEException;

    @DePermit({"#p0.id+':manage'"})
    @PostMapping("/update")
    @Operation(summary = "更新")
    @ConfigurationSecurity(encryptedRequest = true, maskedResponse = {"configuration", "paramsStr", "apiConfigurationStr"})
    DatasourceDTO update(@RequestBody BusiDsRequest dataSourceDTO) throws DEException;

    @DePermit({"#p0.id+':auth'", "#p0.pid+':manage'"})
    @PostMapping("/move")
    @Operation(summary = "移动")
    DatasourceDTO move(@RequestBody BusiCreateFolderRequest dataSourceDTO) throws DEException;

    @PostMapping("/reName")
    @Operation(summary = "重命名")
    DatasourceDTO reName(@RequestBody BusiRenameRequest dataSourceDTO) throws DEException;

    @PostMapping("/createFolder")
    @Operation(summary = "新建文件夹")
    DatasourceDTO createFolder(@RequestBody BusiCreateFolderRequest dataSourceDTO) throws DEException;

    @PostMapping("/checkRepeat")
    @Operation(summary = "校验重复")
    @ConfigurationSecurity(encryptedRequest = true)
    boolean checkRepeat(@RequestBody BusiDsRequest dataSourceDTO) throws DEException;

    @GetMapping("/types")
    @Operation(summary = "数据源类型")
    List<DatasourceConfiguration.DatasourceType> datasourceTypes() throws DEException;

    @DePermit
    @PostMapping("/validate")
    @Operation(summary = "校验")
    @ConfigurationSecurity(encryptedRequest = true, maskedResponse = {"configuration", "paramsStr", "apiConfigurationStr"})
    DatasourceDTO validate(@RequestBody BusiDsRequest dataSourceDTO) throws DEException;

    @PostMapping("/getSchema")
    @Operation(summary = "获取 schema")
    @ConfigurationSecurity(encryptedRequest = true)
    List<String> getSchema(@RequestBody BusiDsRequest dataSourceDTO) throws DEException;

    @PostMapping("/cronNextTimes")
    @Operation(summary = "获取 cron 下次执行时间")
    List<Long> cronNextTimes(@RequestBody TaskDTO syncSetting) throws DEException;

    @DePermit({"#p0+':manage'"})
    @GetMapping("/validate/{datasourceId}")
    @Operation(summary = "校验")
    @ConfigurationSecurity(maskedResponse = {"configuration", "paramsStr", "apiConfigurationStr"})
    DatasourceDTO validate(@PathVariable("datasourceId") Long datasourceId) throws DEException;

    @DePermit({"#p0+':manage'"})
    @PostMapping("/perDelete/{datasourceId}")
    @Operation(summary = "是否有数据集正在使用此数据源")
    boolean perDelete(@PathVariable("datasourceId") Long datasourceId);

    @DePermit({"#p0.id+':manage'"})
    @PostMapping("/deleteDs")
    @Operation(summary = "删除")
    void deleteDs(@RequestBody ResourceDeleteRequest request) throws DEException;

    @DePermit({"#p0+':manage'"})
    @GetMapping("/get/{datasourceId}")
    @Operation(summary = "数据源详情")
    @ConfigurationSecurity(maskedResponse = {"configuration", "paramsStr", "apiConfigurationStr"})
    DatasourceDTO get(@PathVariable("datasourceId") Long datasourceId) throws DEException;

    @DePermit({"#p0+':manage'"})
    @GetMapping("/hidePw/{datasourceId}")
    @Operation(summary = "数据源详情")
    @ConfigurationSecurity(maskedResponse = {"configuration", "paramsStr", "apiConfigurationStr"})
    DatasourceDTO hidePw(@PathVariable("datasourceId") Long datasourceId) throws DEException;

    @DePermit({"#p0+':read'"})
    @GetMapping("/getSimpleDs/{datasourceId}")
    @Operation(summary = "数据源详情")
    @ConfigurationSecurity(maskedResponse = {"configuration", "paramsStr", "apiConfigurationStr"})
    DatasourceDTO getSimpleDs(@PathVariable("datasourceId") Long datasourceId) throws DEException;


    @DePermit({"#p0.datasourceId+':read'"})
    @PostMapping("/getTableField")
    @Operation(summary = "获取表字段")
    List<TableField> getTableField(@RequestBody DatasetTableFieldRequest req) throws DEException;

    @PostMapping("/syncApiTable")
    @Operation(summary = "同步API数据表")
    void syncApiTable(@RequestBody Map<String, String> req) throws DEException;

    @PostMapping("/syncApiDs")
    @Operation(summary = "同步API数据源")
    void syncApiDs(@RequestBody Map<String, String> req) throws Exception;

    @PostMapping("tree")
    @Operation(summary = "数据源列表")
    List<BusiNodeVO> tree(@RequestBody BusiNodeRequest request) throws DEException;


    @DePermit({"#p0.datasourceId+':read'"})
    @PostMapping("getTables")
    @Operation(summary = "获取表")
    List<DatasetTableDTO> getTables(@RequestBody DatasetTableDTO datasetTableDTO) throws DEException;

    @DePermit({"#p0.datasourceId+':read'"})
    @PostMapping("getTableStatus")
    @Operation(summary = "获取数据表更新状态")
    List<DatasetTableDTO> getTableStatus(@RequestBody DatasetTableDTO datasetTableDTO) throws DEException;

    @PostMapping("/checkApiDatasource")
    @Operation(summary = "校验API数据源")
    @ConfigurationSecurity(encryptedRequest = true, maskedResponse = {"request", "url", "token"})
    ApiDefinition checkApiDatasource(@RequestBody Map<String, String> data) throws DEException;

    @PostMapping("/uploadFile")
    @Operation(summary = "上传文件")
    ExcelFileData uploadFile(@RequestParam("file") MultipartFile file, @RequestParam("id") long datasourceId, @RequestParam("editType") Integer editType) throws DEException;

    @DePermit({"#p0.id+':read'"})
    @PostMapping("/previewData")
    @Operation(summary = "预览数据")
    Map<String, Object> previewDataWithLimit(@RequestBody PreviewDataRequest req) throws DEException;

    @PostMapping("/latestUse")
    @Operation(summary = "最近常用")
    public List<String> latestUse();

    @GetMapping("showFinishPage")
    @Operation(summary = "是否显示完成页面")
    public boolean showFinishPage() throws DEException;

    @PostMapping("setShowFinishPage")
    @Operation(summary = "是否显示完成页面")
    public void setShowFinishPage() throws DEException;

    @PostMapping("/listSyncRecord/{dsId}/{goPage}/{pageSize}")
    @Operation(summary = "更新日志")
    PageResult<CoreDatasourceTaskLogDTO> listSyncRecord(@PathVariable("goPage") int goPage, @PathVariable("pageSize") int pageSize, @PathVariable("dsId") Long dsId);

    DatasourceDTO innerGet(Long datasourceId) throws DEException;

    String getName(Long datasourceId) throws DEException;

    List<DatasourceDTO> innerList(List<Long> ids, List<String> types) throws DEException;

    @GetMapping("/simple/{id}")
    DsSimpleVO simple(@PathVariable("id") Long id);

    @PostMapping("/multidimensionalTables")
    @Operation(summary = "获取多维表格列表")
    @ConfigurationSecurity(encryptedRequest = true)
    List<Map<String, String>> multidimensionalTables(@RequestBody Map<String, String> data) throws DEException;

    @PostMapping("/loadRemoteFile")
    @Operation(summary = "加载文件")
    @ConfigurationSecurity(encryptedRequest = true)
    ExcelFileData loadRemoteFile(@RequestBody RemoteExcelRequest remoteExcelRequeste) throws DEException, IOException;

    @PostMapping("/append/preview")
    @Operation(summary = "Excel 追加预览")
    @DePermit({"#p0.datasourceId+':read'"})
    ExcelAppendPreviewVO previewAppend(@RequestBody ExcelAppendPreviewRequest request) throws DEException;

    @PostMapping("/append/confirm")
    @Operation(summary = "Excel 追加确认")
    @DePermit({"#p0.datasourceId+':manage'"})
    ExcelAppendBatchResult confirmAppend(@RequestBody ExcelAppendConfirmRequest request) throws DEException;

    @PostMapping("/append/validate")
    @Operation(summary = "Excel 追加完整校验（不写入）")
    @DePermit({"#p0.datasourceId+':read'"})
    ExcelAppendBatchResult validateAppend(@RequestBody ExcelAppendConfirmRequest request) throws DEException;

    @PostMapping("/append/validate/source")
    @Operation(summary = "远程 Excel 源文件基础预检（类型/长度/重复列名，全量不写入）")
    @DePermit
    ExcelAppendBatchResult validateSourceFile(@RequestBody ExcelSourceValidateRequest request) throws DEException;

    @GetMapping("/append/errors/{batchId}")
    @Operation(summary = "Excel 追加错误明细下载")
    @DePermit
    void exportAppendErrors(@PathVariable("batchId") Long batchId, HttpServletResponse response) throws Exception;

    @PostMapping("/append/rule/save")
    @Operation(summary = "保存远程 Excel 追加规则")
    @DePermit({"#p0.datasourceId+':manage'"})
    ExcelAppendRuleSaveRequest saveAppendRule(@RequestBody ExcelAppendRuleSaveRequest request) throws DEException;

    @GetMapping("/append/rule/{datasourceId}")
    @Operation(summary = "读取远程 Excel 追加规则")
    @DePermit({"#p0+':read'"})
    ExcelAppendRuleSaveRequest getAppendRule(@PathVariable("datasourceId") Long datasourceId) throws DEException;

    @GetMapping("/append/notifications/{datasourceId}")
    @Operation(summary = "Excel 追加失败通知（合并）")
    @DePermit({"#p0+':read'"})
    List<ExcelAppendNotification> appendNotifications(@PathVariable("datasourceId") Long datasourceId) throws DEException;

    @Hidden
    DatasourceDTO getById(@PathVariable("datasourceId") Long datasourceId) throws DEException;
}

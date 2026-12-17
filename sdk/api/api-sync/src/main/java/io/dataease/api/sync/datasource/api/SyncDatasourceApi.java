package io.dataease.api.sync.datasource.api;

import io.dataease.api.sync.datasource.dto.DBTableDTO;
import io.dataease.api.sync.datasource.dto.DatasourceGridRequest;
import io.dataease.auth.DeApiPath;
import io.dataease.auth.DePermit;
import io.dataease.auth.ConfigurationSecurity;
import io.dataease.exception.DEException;
import io.dataease.extensions.sync.model.datasource.DatasourceDTO;
import io.dataease.extensions.sync.model.datasource.DatasourceRequest;
import io.dataease.result.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

import static io.dataease.constant.AuthResourceEnum.SYNC_DATASOURCE;

/**
 * @author fit2cloud
 * @date 2023/11/20 10:14
 **/
@DeApiPath(value = "/sync/datasource", rt = SYNC_DATASOURCE)
public interface SyncDatasourceApi {

    @PostMapping("/source/pager/{goPage}/{pageSize}")
    @DePermit("m:read")
    @ConfigurationSecurity(maskedResponse = {"configuration"})
    PageResult<DatasourceRequest> sourcePager(@PathVariable("goPage") int goPage, @PathVariable("pageSize") int pageSize, @RequestBody DatasourceGridRequest request);

    @PostMapping("/target/pager/{goPage}/{pageSize}")
    @DePermit("m:read")
    @ConfigurationSecurity(maskedResponse = {"configuration"})
    PageResult<DatasourceRequest> targetPager(@PathVariable("goPage") int goPage, @PathVariable("pageSize") int pageSize, @RequestBody DatasourceGridRequest request);

    @PostMapping("/save")
    @DePermit("m:read")
    @ConfigurationSecurity(encryptedRequest = true)
    void save(@RequestBody DatasourceRequest datasourceRequest) throws DEException;

    @PostMapping("/update")
    @DePermit("m:read")
    @ConfigurationSecurity(encryptedRequest = true)
    Map<String, Object> update(@RequestBody DatasourceRequest datasourceRequest) throws DEException;

    @PostMapping("/delete/{datasourceId}")
    @DePermit("m:read")
    void delete(@PathVariable("datasourceId") String datasourceId) throws DEException;

    @GetMapping("/types")
    @DePermit(value = "m:read", busiFlag = "SYNC_DATASOURCE|TASK")
    Object datasourceTypes() throws DEException;

    @PostMapping("/validate")
    @DePermit("m:read")
    @ConfigurationSecurity(encryptedRequest = true, maskedResponse = {"configuration"})
    String validate(@RequestBody DatasourceRequest datasourceRequest) throws DEException;

    @PostMapping("/getSchema")
    @DePermit("m:read")
    @ConfigurationSecurity(encryptedRequest = true)
    List<String> getSchema(@RequestBody DatasourceRequest datasourceRequest) throws DEException;

    @GetMapping("/validate/{datasourceId}")
    @DePermit(value = "m:read", busiFlag = "SYNC_DATASOURCE|TASK")
    @ConfigurationSecurity(maskedResponse = {"configuration"})
    DatasourceDTO validate(@PathVariable("datasourceId") String datasourceId) throws DEException;

    @PostMapping("/latestUse/{sourceType}")
    @DePermit("m:read")
    List<String> latestUse(@PathVariable("sourceType") String sourceType);

    @GetMapping("/get/{datasourceId}")
    @DePermit("m:read")
    @ConfigurationSecurity(maskedResponse = {"configuration"})
    DatasourceDTO get(@PathVariable("datasourceId") String datasourceId) throws DEException;

    @PostMapping("/batchDel")
    @DePermit("m:read")
    void batchDel(@RequestBody List<String> ids) throws DEException;

    @PostMapping("/fields")
    @DePermit(value = "m:read", busiFlag = "TASK")
    @ConfigurationSecurity(encryptedRequest = true)
    Map<String, Object> getFields(@RequestBody DatasourceRequest getDsRequest) throws DEException;

    /**
     * 按类型和角色查询同步任务可用的数据源
     *
     * <p>网关鉴权子请求可能不携带原始查询参数，因此绑定时允许角色为空，避免在菜单鉴权前报错
     *
     * @param datasourceRole 业务请求必填，业务层校验源端或目标端角色，避免同类型数据源混用
     */
    @GetMapping("/list/{type}")
    @DePermit(value = "m:read", busiFlag = "TASK")
    @ConfigurationSecurity(maskedResponse = {"configuration"})
    List<DatasourceDTO> listByType(
            @PathVariable("type") String type,
            @RequestParam(value = "datasourceRole", required = false) Integer datasourceRole) throws DEException;

    @GetMapping("/table/list/{dsId}")
    @DePermit(value = "m:read", busiFlag = "TASK")
    List<DBTableDTO> getTableList(@PathVariable("dsId") String dsId) throws DEException;

    @GetMapping("/query2Root/{id}")
    @DePermit("m:read")
    String query2Root(@PathVariable("id") Long id);

    @GetMapping("/getLogResourceId/{id}")
    @DePermit("m:read")
    Long getLogResourceId(@PathVariable("id") String id);

}

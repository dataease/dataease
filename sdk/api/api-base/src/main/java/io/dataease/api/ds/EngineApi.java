package io.dataease.api.ds;

import com.github.xiaoymin.knife4j.annotations.ApiSupport;
import io.dataease.auth.DeApiPath;
import io.dataease.auth.ConfigurationSecurity;
import io.dataease.auth.DePermit;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static io.dataease.constant.AuthResourceEnum.SYS_PARAM;

@Tag(name = "引擎管理:基础")
@ApiSupport(order = 970)
@DeApiPath(value = "/engine", rt = SYS_PARAM)
public interface EngineApi {

    @Operation(summary = "查询")
    @DePermit("m:read")
    @GetMapping("/getEngine")
    @ConfigurationSecurity(maskedResponse = {"configuration", "paramsStr", "apiConfigurationStr"})
    DatasourceDTO getEngine();

    @Operation(summary = "保存")
    @DePermit("m:manage")
    @PostMapping("/save")
    @ConfigurationSecurity(encryptedRequest = true)
    void save(@RequestBody DatasourceDTO datasourceDTO);

    @Operation(summary = "获取 schema")
    @DePermit("m:manage")
    @PostMapping("/getSchema")
    @ConfigurationSecurity(encryptedRequest = true)
    List<String> getSchema(@RequestBody DatasourceDTO datasourceDTO) throws Exception;

    @Operation(summary = "校验")
    @DePermit("m:manage")
    @PostMapping("/validate")
    @ConfigurationSecurity(encryptedRequest = true)
    void validate(@RequestBody DatasourceDTO datasourceDTO) throws Exception;

    @Operation(summary = "根据ID校验")
    @DePermit("m:manage")
    @PostMapping("/validate/{id}")
    void validateById(@PathVariable Long id) throws Exception;

    @Operation(summary = "是否支持设置主键")
    @GetMapping("/supportSetKey")
    boolean supportSetKey() throws Exception;
}

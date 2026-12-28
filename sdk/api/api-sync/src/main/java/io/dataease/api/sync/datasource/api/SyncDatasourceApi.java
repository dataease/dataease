package io.dataease.api.sync.datasource.api;

import com.baomidou.mybatisplus.core.metadata.IPage;
import io.dataease.api.sync.datasource.dto.DBTableDTO;
import io.dataease.api.sync.datasource.dto.DatasourceGridRequest;
import io.dataease.api.sync.datasource.dto.GetDatasourceRequest;
import io.dataease.api.sync.datasource.dto.SyncDatasourceDTO;
import io.dataease.api.sync.datasource.vo.SyncDatasourceVO;
import io.dataease.auth.DeApiPath;
import io.dataease.auth.DePermit;
import io.dataease.exception.DEException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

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
    IPage<SyncDatasourceVO> sourcePager(@PathVariable("goPage") int goPage, @PathVariable("pageSize") int pageSize, @RequestBody DatasourceGridRequest request);

    @PostMapping("/target/pager/{goPage}/{pageSize}")
    @DePermit("m:read")
    IPage<SyncDatasourceVO> targetPager(@PathVariable("goPage") int goPage, @PathVariable("pageSize") int pageSize, @RequestBody DatasourceGridRequest request);

    @PostMapping("/save")
    @DePermit("m:read")
    void save(@RequestBody SyncDatasourceDTO dataSourceDTO) throws DEException;

    @PostMapping("/update")
    @DePermit("m:read")
    Map<String, Object> update(@RequestBody SyncDatasourceDTO dataSourceDTO) throws DEException;

    @PostMapping("/delete/{datasourceId}")
    @DePermit("m:read")
    void delete(@PathVariable("datasourceId") String datasourceId) throws DEException;

    @GetMapping("/types")
    @DePermit("m:read")
    Object datasourceTypes() throws DEException;

    @PostMapping("/validate")
    @DePermit("m:read")
    String validate(@RequestBody SyncDatasourceDTO dataSourceDTO) throws DEException;

    @PostMapping("/getSchema")
    @DePermit("m:read")
    List<String> getSchema(@RequestBody SyncDatasourceDTO dataSourceDTO) throws DEException;

    @GetMapping("/validate/{datasourceId}")
    @DePermit("m:read")
    SyncDatasourceDTO validate(@PathVariable("datasourceId") String datasourceId) throws DEException;

    @PostMapping("/latestUse/{sourceType}")
    @DePermit("m:read")
    List<String> latestUse(@PathVariable("sourceType") String sourceType);

    @GetMapping("/get/{datasourceId}")
    @DePermit("m:read")
    SyncDatasourceDTO get(@PathVariable("datasourceId") String datasourceId) throws DEException;

    @PostMapping("/batchDel")
    @DePermit("m:read")
    void batchDel(@RequestBody List<String> ids) throws DEException;

    @PostMapping("/fields")
    @DePermit("m:read")
    Map<String, Object> getFields(@RequestBody GetDatasourceRequest getDsRequest) throws DEException;

    @GetMapping("/list/{type}")
    @DePermit("m:read")
    List<SyncDatasourceDTO> listByType(@PathVariable("type") String type) throws DEException;

    @GetMapping("/table/list/{dsId}")
    @DePermit("m:read")
    List<DBTableDTO> getTableList(@PathVariable("dsId") String dsId) throws DEException;

    @GetMapping("/query2Root/{id}")
    @DePermit("m:read")
    String query2Root(@PathVariable("id") Long id);

    @GetMapping("/getLogResourceId/{id}")
    @DePermit("m:read")
    Long getLogResourceId(@PathVariable("id") String id);
}

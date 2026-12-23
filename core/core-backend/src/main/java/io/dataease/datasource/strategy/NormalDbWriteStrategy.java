package io.dataease.datasource.strategy;

import java.util.Locale;

import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.datasource.manage.DatasourceSaveOrchestrator;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.utils.LogUtil;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.sql.SQLInvalidAuthorizationSpecException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLRecoverableException;
import java.sql.SQLTransientConnectionException;

/**
 * 普通数据库新建先注册独占的 Calcite 连接池；元数据提交结果决定是否释放本次注册。
 */
@Component
public class NormalDbWriteStrategy implements DatasourceWriteStrategy {

    @Resource
    private CalciteProvider calciteProvider;
    @Resource
    private DatasourceSaveOrchestrator orchestrator;

    @Override
    public boolean supports(String type) {
        return !type.equals(DatasourceConfiguration.DatasourceType.Excel.name())
                && !type.contains(DatasourceConfiguration.DatasourceType.API.name())
                && !type.contains(DatasourceConfiguration.DatasourceType.ExcelRemote.name());
    }

    @Override
    public void executeCreate(DatasourceDTO dto, CoreDatasource coreDatasource, Long executionId, DatasourceCreateReceipt receipt) throws Exception {
        if (ProviderFactory.isCalciteDatasource(dto.getType())) {
            try {
                Runnable release = calciteProvider.registerForCreate(dto);
                receipt.record(release::run);
            } catch (Exception e) {
                if (isExpectedConnectionFailure(e)) {
                    // 预期的连接/认证失败不阻止元数据落库，但必须保存为 Error 状态。
                    dto.setStatus("Error");
                    LogUtil.error("registerForCreate failed, save datasource with error status: " + e.getMessage(), e);
                } else {
                    throw e;
                }
            }
        }
        orchestrator.mark(executionId, "CALCITE_UPDATE", DatasourceSaveOrchestrator.STATUS_PENDING, null);
    }

    @Override
    public void executeUpdate(DatasourceDTO dto, DatasourceDTO sourceData, CoreDatasource requestDatasource,
                              DatasourceSaveOrchestrator.EditExecution execution) throws Exception {
        Long executionId = execution.id();
        if (!ProviderFactory.isCalciteDatasource(dto.getType())) {
            // 插件数据源由其 Provider 自行管理连接与方言，无需更新 Calcite schema。
            orchestrator.mark(executionId, "CALCITE_UPDATE", DatasourceSaveOrchestrator.STATUS_PENDING, null);
            return;
        }
        try {
            calciteProvider.update(dto);
        } catch (Exception e) {
            if (isExpectedConnectionFailure(e)) {
                // 预期的连接/认证失败不阻止元数据提交，但必须保存为 Error 状态。
                dto.setStatus("Error");
                requestDatasource.setStatus("Error");
                LogUtil.error("calcite update failed, save datasource with error status: " + e.getMessage(), e);
            } else {
                throw DatasourceSaveOrchestrator.EditFailure.calciteUpdate(e);
            }
        }
        orchestrator.mark(executionId, "CALCITE_UPDATE", DatasourceSaveOrchestrator.STATUS_PENDING, null);
    }

    private boolean isExpectedConnectionFailure(Throwable e) {
        Throwable current = e;
        while (current != null) {
            if (current instanceof SQLInvalidAuthorizationSpecException
                    || current instanceof SQLNonTransientConnectionException
                    || current instanceof SQLTransientConnectionException
                    || current instanceof SQLRecoverableException
                    || current instanceof ConnectException
                    || current instanceof SocketTimeoutException
                    || current instanceof UnknownHostException) {
                return true;
            }
            String message = current.getMessage();
            if (message != null) {
                String lower = message.toLowerCase(Locale.ROOT);
                if (lower.contains("access denied")
                        || lower.contains("connection refused")
                        || lower.contains("timeout")
                        || lower.contains("cannot create poolableconnectionfactory")
                        || lower.contains("communications link failure")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

}

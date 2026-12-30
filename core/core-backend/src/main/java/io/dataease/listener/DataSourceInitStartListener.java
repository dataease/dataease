package io.dataease.listener;
import io.dataease.utils.HttpClientUtil;
import io.dataease.utils.LogUtil;

import io.dataease.datasource.manage.EngineManage;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.datasource.server.DatasourceTaskServer;
import io.dataease.system.dao.auto.entity.CoreSysSetting;
import io.dataease.system.manage.SysParameterManage;
import jakarta.annotation.Resource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;


@Component
@Order(value = 3)
public class DataSourceInitStartListener implements ApplicationRunner {
    @Resource
    private DatasourceServer datasourceServer;
    @Resource
    private DatasourceTaskServer datasourceTaskServer;
    @Resource
    private CalciteProvider calciteProvider;
    @Resource
    private EngineManage engineManage;
    @Resource
    private SysParameterManage sysParameterManage;

    @Override
    public void run(ApplicationArguments args) {
        try {
            engineManage.initSimpleEngine();
        } catch (Exception e) {
            LogUtil.error(e);
        }
        try {
            calciteProvider.initConnectionPool();
        } catch (Exception e) {
            LogUtil.error(e);
        }
        datasourceTaskServer.restoreSchedules();

        try {
            HttpClientUtil.setIgnoreSslVerify(sysParameterManage.ignoreSslVerify());
        } catch (Exception e) {
            LogUtil.error(e);
        }

        try {
            List<CoreSysSetting> coreSysSettings = sysParameterManage.groupList("basic.");
            datasourceServer.addJob(coreSysSettings);
        } catch (Exception e) {
            LogUtil.error(e);
        }
    }

}

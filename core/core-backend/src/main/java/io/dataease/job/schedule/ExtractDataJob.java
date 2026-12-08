package io.dataease.job.schedule;


import io.dataease.datasource.manage.DatasourceSaveOrchestrator;
import io.dataease.datasource.manage.DatasourceSyncManage;
import io.dataease.utils.CommonBeanFactory;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Component;

@Component
public class ExtractDataJob extends DeScheduleJob {
    public static final String UPDATE_EXECUTION_ID = "datasourceUpdateExecutionId";
    private DatasourceSyncManage datasourceSyncManage;

    public ExtractDataJob() {
        datasourceSyncManage = (DatasourceSyncManage) CommonBeanFactory.getBean(DatasourceSyncManage.class);
    }

    @Override
    public void execute(JobExecutionContext context) throws JobExecutionException {
        var data = context.getMergedJobDataMap();
        var executionId = data.getString(UPDATE_EXECUTION_ID);
        if (executionId != null) {
            var saves = CommonBeanFactory.getBean(DatasourceSaveOrchestrator.class);
            try {
                if (!saves.awaitCommittedEdit(data.getLong("datasetTableId"), Long.valueOf(executionId))) {
                    return;
                }
            } catch (ConcurrencyFailureException exception) {
                throw new JobExecutionException("Could not read the datasource update execution",
                        exception, context.getRefireCount() < 2);
            }
        }
        super.execute(context);
    }

    @Override
    void businessExecute(JobExecutionContext context) {
        datasourceSyncManage.extractData(datasetTableId, taskId, context);
    }

}

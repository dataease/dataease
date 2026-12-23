import io.dataease.api.ds.vo.BusiDsRequest;
import io.dataease.datasource.dao.auto.entity.CoreDatasourceTaskLog;
import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.datasource.manage.*;
import io.dataease.datasource.provider.*;
import io.dataease.datasource.server.DatasourceServer;
import io.dataease.datasource.server.DatasourceTaskServer;
import io.dataease.datasource.strategy.ExcelWriteStrategy;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.dto.ConnectionObj;
import io.dataease.extensions.datasource.factory.ProviderFactory;
import io.dataease.extensions.datasource.provider.Provider;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.DriverManager;
import java.util.*;
import static org.mockito.Mockito.*;

/** Preserve a user-readable primary key error across workbook parsing and new-datasource compensation. */
class ExcelDuplicateKeyRegression {
    static void run(DatasourceServer endpoint, DatasourceSaveOrchestrator writer, JdbcTemplate meta,
                    MockedStatic<ProviderFactory> providers) throws Exception {
        classifier();
        runFile(endpoint, writer, meta, providers, "xlsx");
        runFile(endpoint, writer, meta, providers, "csv");
    }

    static void classifier() {
        var failure = new java.sql.SQLException("synthetic", "23000", 1062);
        if (!Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(DatasourceSyncManage.class, "isDuplicateImportKey", failure, "mysql"))
                || !Boolean.FALSE.equals(ReflectionTestUtils.invokeMethod(DatasourceSyncManage.class, "isDuplicateImportKey", failure, "oracle"))
                || !Boolean.FALSE.equals(ReflectionTestUtils.invokeMethod(DatasourceSyncManage.class, "isDuplicateImportKey", new java.sql.SQLException("not null", "23502"), "h2")))
            throw new AssertionError("duplicate key classification");
        var wrapper = new java.sql.SQLException("batch");
        wrapper.setNextException(new java.sql.SQLException("unique", "23505"));
        if (!Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(DatasourceSyncManage.class, "isDuplicateImportKey", new RuntimeException(wrapper), "pg")))
            throw new AssertionError("nested duplicate key classification");
    }

    static void runFile(DatasourceServer endpoint, DatasourceSaveOrchestrator writer, JdbcTemplate meta,
                        MockedStatic<ProviderFactory> providers, String extension) throws Exception {
        var messages = new org.springframework.context.support.ReloadableResourceBundleMessageSource();
        messages.setBasename(Path.of("core/core-backend/src/main/resources/i18n/core").toAbsolutePath().toUri().toString());
        new io.dataease.i18n.Translator().setMessageSource(messages);
        var previousLocale = org.springframework.context.i18n.LocaleContextHolder.getLocale();
        org.springframework.context.i18n.LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        new io.dataease.utils.LocalModelUtils().setModelValue("standalone");
        Path root = Files.createTempDirectory("excel-duplicate-");
        Path owner = ExcelFileGuard.uploadDirectory(root, "7");
        Path file = owner.resolve(UUID.randomUUID() + "." + extension);
        String previousRoot = (String) ReflectionTestUtils.getField(ExcelUtils.class, "path");
        String url = "jdbc:h2:mem:excel_duplicate;MODE=MySQL";
        String marker = "synthetic-key-16";
        try (var connection = DriverManager.getConnection(url);
             var files = mockStatic(ExcelUtils.class, CALLS_REAL_METHODS);
             var dialect = mockStatic(ProviderUtil.class)) {
            files.when(ExcelUtils::getExcelPath).thenReturn(root.toString());
            ReflectionTestUtils.setField(ExcelUtils.class, "path", root.toString());
            try (var workbook = new XSSFWorkbook(); var out = Files.newOutputStream(file)) {
                var sheet = workbook.createSheet("Orders");
                sheet.createRow(0).createCell(0).setCellValue("id");
                for (int row = 1; row <= 2; row++) sheet.createRow(row).createCell(0).setCellValue(marker);
                workbook.write(out);
            }
            if ("csv".equals(extension)) Files.writeString(file, "id\n" + marker + "\n" + marker + "\n");
            var config = new CoreDeEngine();
            config.setType("h2"); config.setId(1L); config.setConfiguration("{\"queryTimeout\":5}");
            var engines = mock(EngineConfigManage.class);
            when(engines.info()).thenReturn(config);
            var provider = mock(Provider.class);
            when(provider.getConnection(any())).thenAnswer(call -> {
                var result = new ConnectionObj();
                result.setConnection(DriverManager.getConnection(url));
                return result;
            });
            providers.when(() -> ProviderFactory.getProvider("h2")).thenReturn(provider);
            dialect.when(() -> ProviderUtil.getEngineProvider("h2")).thenReturn(new H2EngineProvider());
            var tasks = mock(DatasourceTaskServer.class);
            var log = new CoreDatasourceTaskLog();
            when(tasks.initTaskLog(anyLong(), isNull(), eq("orders"), anyString())).thenReturn(log);
            var sync = new DatasourceSyncManage();
            ReflectionTestUtils.setField(sync, "engineConfigManage", engines);
            ReflectionTestUtils.setField(sync, "datasourceTaskServer", tasks);
            var strategy = new ExcelWriteStrategy();
            ReflectionTestUtils.setField(strategy, "datasourceSyncManage", sync);
            ReflectionTestUtils.setField(strategy, "orchestrator", writer);
            ReflectionTestUtils.setField(endpoint, "datasourceWriteStrategies", List.of(strategy));
            doReturn(List.of(DatasourceConfiguration.DatasourceType.Excel)).when(endpoint).datasourceTypes();

            var request = new BusiDsRequest();
            request.setName("duplicate workbook"); request.setPid(1L); request.setType("Excel"); request.setNodeType("leaf");
            String sheets = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(List.of(Map.of(
                    "tableName", "Orders", "deTableName", "orders", "path", file.toString(),
                    "fields", List.of(Map.of("name", "id", "checked", true, "primaryKey", true, "deExtractType", 1)))));
            request.setConfiguration(Base64.getEncoder().encodeToString(sheets.getBytes(StandardCharsets.UTF_8)));
            var id = org.mockito.ArgumentCaptor.forClass(Long.class);
            try {
                endpoint.save(request);
                throw new AssertionError("workbook with duplicate primary key unexpectedly imported");
            } catch (DEException failure) {
                verify(tasks).initTaskLog(id.capture(), isNull(), eq("orders"), anyString());
                verify(tasks).saveLog(log);
                if (!"Error".equals(log.getTaskStatus())
                        || meta.queryForObject("select count(*) from core_datasource where id=?", Integer.class, id.getValue()) != 0
                        || meta.queryForObject("select count(*) from core_datasource_save_execution where ds_id=? and status='FAILED' and step='EXECUTE'", Integer.class, id.getValue()) != 1
                        || connection.getMetaData().getTables(null, "PUBLIC", "orders", null).next())
                    throw new AssertionError("failed import was not compensated", failure);
                Throwable cause = failure;
                while (cause != null && !(cause instanceof java.sql.SQLException)) cause = cause.getCause();
                if (!(cause instanceof java.sql.SQLException sql) || !"23505".equals(sql.getSQLState()))
                    throw new AssertionError("expected a database duplicate-key violation", failure);
                var response = new io.dataease.exception.GlobalExceptionHandler().deExceptionHandler(failure);
                if (failure.getCategory() != io.dataease.exception.ErrorCategory.VALIDATION
                        || !"i18n_excel_duplicate_primary_key".equals(failure.getMessageKey()))
                    throw new AssertionError("expected explicit validation metadata");
                String message = Objects.requireNonNull(response.getBody()).getMsg();
                if (message == null || !message.contains("主键") || message.contains(marker) || message.contains("INSERT INTO"))
                    throw new AssertionError("expected a localized primary-key hint without row data or SQL, got HTTP " + response.getStatusCode().value() + ": " + message, failure);
            }
        } finally {
            org.springframework.context.i18n.LocaleContextHolder.setLocale(previousLocale);
            ReflectionTestUtils.setField(ExcelUtils.class, "path", previousRoot);
            Files.deleteIfExists(file); Files.deleteIfExists(owner); Files.deleteIfExists(root);
        }
        System.out.println("PASS Excel " + extension + " create reports duplicate primary key and compensates failed import");
    }
}

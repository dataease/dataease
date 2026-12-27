package io.dataease.datasource.provider;


import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.ds.vo.ExcelFileData;
import io.dataease.api.ds.vo.ExcelSheetData;
import io.dataease.api.ds.vo.RemoteExcelRequest;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.excel.ExcelCell;
import io.dataease.excel.ExcelCellType;
import io.dataease.excel.ExcelIO;
import io.dataease.excel.ExcelReadHandler;
import io.dataease.excel.ExcelReadOptions;
import io.dataease.excel.ExcelReadSession;
import io.dataease.excel.ExcelReadStopException;
import io.dataease.excel.ExcelSheetInfo;
import io.dataease.extensions.datasource.dto.DatasetTableDTO;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import io.dataease.extensions.datasource.dto.TableField;
import io.dataease.api.ds.vo.ExcelConfiguration;
import io.dataease.i18n.Translator;
import io.dataease.utils.*;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.hssf.eventusermodel.HSSFEventFactory;
import org.apache.poi.hssf.eventusermodel.HSSFListener;
import org.apache.poi.hssf.eventusermodel.HSSFRequest;
import org.apache.poi.hssf.record.*;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.poifs.filesystem.POIFSFileSystem;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.AreaReference;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.springframework.util.CollectionUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;

import java.io.*;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;


public class ExcelUtils {
    public static final String UFEFF = "\uFEFF";
    // Worksheet XML can be much larger than the compressed XLSX, even at ordinary compression ratios.
    private static final long REMOTE_WORKBOOK_ENTRY_BYTES = 256L * 1024 * 1024;
    private static final long REMOTE_WORKBOOK_TOTAL_BYTES = 512L * 1024 * 1024;
    private static final int CSV_ROW_LENGTH_LIMIT = 1024 * 1024;
    private static final int CSV_COLUMN_LIMIT = 16384;
    private static final int CSV_CELL_LENGTH_LIMIT = 32767;
    private static final int MAX_REMOTE_URL_LENGTH = 4096;
    private static String path = getExcelPath();
    private static ObjectMapper objectMapper = new ObjectMapper();

    public static String getExcelPath() {
        if (LocalModelUtils.isDesktop()) {
            return ConfigUtils.getConfig("dataease.path.excel", "/opt/dataease3.0/data/excel/");
        } else {
            return "/opt/dataease3.0/data/excel/";
        }
    }

    private static TypeReference<List<TableField>> TableFieldListTypeReference = new TypeReference<List<TableField>>() {
    };

    private static TypeReference<List<ExcelSheetData>> sheets = new TypeReference<List<ExcelSheetData>>() {
    };

    public static void mergeSheets(CoreDatasource requestDatasource, DatasourceDTO sourceData) {
        if (requestDatasource.getType().equalsIgnoreCase("Excel")) {
            List<ExcelSheetData> newSheets = JsonUtil.parseList(requestDatasource.getConfiguration(), sheets);
            List<String> tableNames = newSheets.stream().map(ExcelSheetData::getDeTableName).collect(Collectors.toList());
            List<ExcelSheetData> oldSheets = JsonUtil.parseList(sourceData.getConfiguration(), sheets);
            for (ExcelSheetData oldSheet : oldSheets) {
                if (!tableNames.contains(oldSheet.getDeTableName())) {
                    newSheets.add(oldSheet);
                }
            }
            requestDatasource.setConfiguration(JsonUtil.toJSONString(newSheets).toString());
        } else {
            ExcelConfiguration excelConfiguration = JsonUtil.parseObject(requestDatasource.getConfiguration(), ExcelConfiguration.class);
            List<ExcelSheetData> newSheets = excelConfiguration.getSheets();
            List<String> tableNames = newSheets.stream().map(ExcelSheetData::getDeTableName).collect(Collectors.toList());
            List<ExcelSheetData> oldSheets = JsonUtil.parseObject(sourceData.getConfiguration(), ExcelConfiguration.class).getSheets();
            for (ExcelSheetData oldSheet : oldSheets) {
                if (!tableNames.contains(oldSheet.getDeTableName())) {
                    newSheets.add(oldSheet);
                }
            }
            excelConfiguration.setSheets(newSheets);
            requestDatasource.setConfiguration(JsonUtil.toJSONString(excelConfiguration).toString());
        }

    }

    public static List<DatasetTableDTO> getTables(DatasourceRequest datasourceRequest) throws DEException {
        List<DatasetTableDTO> tableDescs = new ArrayList<>();
        try {
            String sheets = "";
            if (datasourceRequest.getDatasource().getType().equalsIgnoreCase("Excel")) {
                sheets = datasourceRequest.getDatasource().getConfiguration();
            } else {
                sheets = objectMapper.readTree(datasourceRequest.getDatasource().getConfiguration()).get("sheets").toString();
            }
            JsonNode rootNode = objectMapper.readTree(sheets);
            for (int i = 0; i < rootNode.size(); i++) {
                DatasetTableDTO datasetTableDTO = new DatasetTableDTO();
                datasetTableDTO.setTableName(rootNode.get(i).get("deTableName").asText());
                datasetTableDTO.setName(rootNode.get(i).get("deTableName").asText());
                datasetTableDTO.setDatasourceId(datasourceRequest.getDatasource().getId());
                datasetTableDTO.setLastUpdateTime(rootNode.get(i).get("lastUpdateTime") == null ? datasourceRequest.getDatasource().getCreateTime() : rootNode.get(i).get("lastUpdateTime").asLong(0L));
                tableDescs.add(datasetTableDTO);
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }

        return tableDescs;
    }

    private static String excelConfigurationJson(String configuration) {
        // JPA 已解密的配置和历史明文均为 JSON，只有原始密文需要解密。
        if (configuration == null) {
            return null;
        }
        String value = configuration.stripLeading();
        if (value.startsWith("[") || value.startsWith("{")) {
            return configuration;
        }
        return (String) EncryptUtils.aesDecrypt(configuration);
    }

    public static Map<String, String> getTableNamesMap(String type, String configuration) throws DEException {
        Map<String, String> result = new HashMap<>();
        JsonNode rootNode = null;
        String json = excelConfigurationJson(configuration);
        try {
            rootNode = objectMapper.readTree(json);
            if (type.equalsIgnoreCase("ExcelRemote") && rootNode.isObject()) {
                rootNode = rootNode.required("sheets");
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }
        if (rootNode != null) {
            for (int i = 0; i < rootNode.size(); i++) {
                result.put(rootNode.get(i).get("tableName").asText(), rootNode.get(i).get("deTableName").asText());
            }
        }
        return result;
    }

    public static String getFileName(CoreDatasource datasource) throws DEException {
        String configuration = excelConfigurationJson(datasource.getConfiguration());
        if (datasource.getType().equalsIgnoreCase("ExcelRemote")) {
            ExcelConfiguration excelConfiguration = JsonUtil.parseObject(configuration, ExcelConfiguration.class);
            for (ExcelSheetData sheet : excelConfiguration.getSheets()) {
                return sheet.getFileName();
            }
        }
        JsonNode rootNode = null;
        try {
            rootNode = objectMapper.readTree(configuration);
        } catch (Exception e) {
            DEException.throwException(e);
        }
        if (rootNode != null) {
            for (int i = 0; i < rootNode.size(); i++) {
                return rootNode.get(i).get("fileName").asText();
            }
        }
        return "";
    }

    public static String getSize(CoreDatasource datasource) throws DEException {
        if (datasource.getType().equalsIgnoreCase("ExcelRemote")) {
            ExcelConfiguration excelConfiguration = JsonUtil.parseObject(datasource.getConfiguration(), ExcelConfiguration.class);
            for (ExcelSheetData sheet : excelConfiguration.getSheets()) {
                return sheet.getSize();
            }
        }
        try {
            JsonNode rootNode = objectMapper.readTree(datasource.getConfiguration());
            for (int i = 0; i < rootNode.size(); i++) {
                return rootNode.get(i).get("size").asText();
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }
        return "0 B";
    }

    public List<String[]> fetchDataList(DatasourceRequest datasourceRequest) throws DEException, IOException {
        List<String[]> dataList = new ArrayList<>();
        if (datasourceRequest.getDatasource().getType().equalsIgnoreCase("ExcelRemote")) {
            ExcelConfiguration excelConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), ExcelConfiguration.class);
            Map<String, String> fileNames = downLoadRemoteExcel(excelConfiguration);
            try {
                for (ExcelSheetData sheet : excelConfiguration.getSheets()) {
                    if (sheet.getDeTableName().equalsIgnoreCase(datasourceRequest.getTable())) {
                        List<TableField> tableFields = sheet.getFields();
                        String suffix = fileNames.get("fileName").substring(fileNames.get("fileName").lastIndexOf(".") + 1);
                        try (InputStream inputStream = new FileInputStream(Path.of(path, fileNames.get("tranName")).toFile())) {
                            if (StringUtils.equalsIgnoreCase(suffix, "csv")) {
                                BufferedReader reader = csvReader(inputStream);
                                readCsvRecord(reader);//去掉表头
                                dataList = csvData(reader, false, tableFields.size());
                            } else {
                                dataList = fetchExcelDataList(sheet.getTableName(), inputStream);
                            }
                        }
                    }
                }
            } finally {
                if (StringUtils.isNotEmpty(fileNames.get("tranName"))) {
                    FileUtils.deleteRegularFile(path, fileNames.get("tranName"));
                }
            }
        } else {
            try {
                JsonNode rootNode = objectMapper.readTree(datasourceRequest.getDatasource().getConfiguration());
                for (int i = 0; i < rootNode.size(); i++) {
                    if (rootNode.get(i).get("deTableName").asText().equalsIgnoreCase(datasourceRequest.getTable())) {
                        List<TableField> tableFields = JsonUtil.parseList(rootNode.get(i).get("fields").toString(), TableFieldListTypeReference);
                        String suffix = rootNode.get(i).get("path").asText().substring(rootNode.get(i).get("path").asText().lastIndexOf(".") + 1);
                        try (InputStream inputStream = ExcelFileGuard.open(java.nio.file.Path.of(path), rootNode.get(i).get("path").asText())) {
                            if (StringUtils.equalsIgnoreCase(suffix, "csv")) {
                                BufferedReader reader = csvReader(inputStream);
                                readCsvRecord(reader);//去掉表头
                                dataList = csvData(reader, false, tableFields.size());
                            } else {
                                dataList = fetchExcelDataList(rootNode.get(i).get("tableName").asText(), inputStream);
                            }
                        }
                    }
                }
            } catch (Exception e) {
                DEException.throwException(e);
            }
        }
        return dataList;
    }

    private List<String[]> fetchExcelDataList(String sheetName, InputStream inputStream) {
        SheetDataCollector collector = new SheetDataCollector();
        try (ExcelReadSession session = ExcelIO.openRead(inputStream, new ExcelReadOptions())) {
            for (ExcelSheetInfo sheet : session.getSheets()) {
                if (!sheetName.equalsIgnoreCase(sheet.getSheetName())) {
                    continue;
                }
                collector.clear();
                session.read(sheet, collector);
            }
        }
        return collector.getData();
    }

    /**
     * 正式导入按批读取回调：每攒满一批就交给调用方写入，返回后本方法会清空该批数据。
     */
    @FunctionalInterface
    public interface ExcelBatchConsumer {
        void accept(List<String[]> batch) throws Exception;
    }

    /**
     * 按批读取目标 Sheet/CSV，不累计完整 Sheet 数据。CSV 按 columnCount 截断多余列，
     * 与既有全量读取行为保持一致。
     */
    public void consumeDataByBatch(DatasourceRequest datasourceRequest, int columnCount, int batchSize, ExcelBatchConsumer consumer) throws Exception {
        consumeDataByBatch(datasourceRequest, columnCount, batchSize, null, consumer);
    }

    /**
     * 按批读取目标 Sheet/CSV，不累计完整 Sheet 数据。
     * includeColumnIndexes 为需要读取的原始列索引（0 基，按全量字段顺序）；null/空表示读取全部列。
     */
    private InputStream prepareExcelStream(Path file, String suffix) throws IOException {
        if (StringUtils.equalsIgnoreCase(suffix, "xlsx") || StringUtils.equalsIgnoreCase(suffix, "xls")) {
            validateFirstRowMergedCells(file, suffix);
        }
        return Files.newInputStream(file);
    }

    public void consumeDataByBatch(DatasourceRequest datasourceRequest, int columnCount, int batchSize, List<Integer> includeColumnIndexes, ExcelBatchConsumer consumer) throws Exception {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be positive");
        }
        if (datasourceRequest.getDatasource().getType().equalsIgnoreCase("ExcelRemote")) {
            ExcelConfiguration excelConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), ExcelConfiguration.class);
            Map<String, String> fileNames = downLoadRemoteExcel(excelConfiguration);
            try {
                for (ExcelSheetData sheet : excelConfiguration.getSheets()) {
                    if (sheet.getDeTableName().equalsIgnoreCase(datasourceRequest.getTable())) {
                        String suffix = fileNames.get("fileName").substring(fileNames.get("fileName").lastIndexOf(".") + 1);
                        List<String> expectedColumns = checkedFieldNames(sheet.getFields());
                        Path localFile = Path.of(path, fileNames.get("tranName"));
                        try (InputStream inputStream = prepareExcelStream(localFile, suffix)) {
                            consumeSheetBatches(sheet.getTableName(), suffix, inputStream, columnCount, batchSize, includeColumnIndexes, expectedColumns, consumer);
                        }
                    }
                }
            } finally {
                if (StringUtils.isNotEmpty(fileNames.get("tranName"))) {
                    FileUtils.deleteRegularFile(path, fileNames.get("tranName"));
                }
            }
        } else {
            JsonNode rootNode = objectMapper.readTree(datasourceRequest.getDatasource().getConfiguration());
            for (int i = 0; i < rootNode.size(); i++) {
                if (rootNode.get(i).get("deTableName").asText().equalsIgnoreCase(datasourceRequest.getTable())) {
                    String suffix = rootNode.get(i).get("path").asText().substring(rootNode.get(i).get("path").asText().lastIndexOf(".") + 1);
                    List<TableField> tableFields = JsonUtil.parseList(rootNode.get(i).get("fields").toString(), TableFieldListTypeReference);
                    List<String> expectedColumns = checkedFieldNames(tableFields);
                    Path localFile = ExcelFileGuard.resolve(Path.of(path), rootNode.get(i).get("path").asText());
                    try (InputStream inputStream = prepareExcelStream(localFile, suffix)) {
                        consumeSheetBatches(rootNode.get(i).get("tableName").asText(), suffix, inputStream, columnCount, batchSize, includeColumnIndexes, expectedColumns, consumer);
                    }
                }
            }
        }
    }

    private List<String> checkedFieldNames(List<TableField> tableFields) {
        if (tableFields == null || tableFields.isEmpty()) {
            return null;
        }
        List<String> names = tableFields.stream()
                .filter(TableField::isChecked)
                .map(TableField::getName)
                .collect(Collectors.toList());
        return names.isEmpty() ? null : names;
    }

    private static String normalizeHeaderValue(String value) {
        return StringUtils.defaultString(value).replace(UFEFF, "");
    }

    private void consumeSheetBatches(String sheetName, String suffix, InputStream inputStream, int columnCount, int batchSize, List<Integer> includeColumnIndexes, List<String> expectedColumns, ExcelBatchConsumer consumer) throws Exception {
        if (StringUtils.equalsIgnoreCase(suffix, "csv")) {
            BufferedReader reader = csvReader(inputStream);
            String headerLine = readCsvRecord(reader);
            if (expectedColumns != null) {
                validateCsvHeader(headerLine, expectedColumns, includeColumnIndexes);
            }
            consumeCsvBatches(reader, columnCount, batchSize, consumer);
        } else {
            consumeExcelBatches(sheetName, inputStream, columnCount, batchSize, includeColumnIndexes, expectedColumns, consumer);
        }
    }

    private void validateCsvHeader(String headerLine, List<String> expectedColumns, List<Integer> includeColumnIndexes) throws IOException {
        List<String> sourceColumns = parseCsvRecord(headerLine);
        if (!sourceColumns.isEmpty() && sourceColumns.get(0).startsWith(UFEFF)) {
            sourceColumns.set(0, sourceColumns.get(0).replace(UFEFF, ""));
        }
        Set<String> seenColumns = new HashSet<>();
        for (String sourceColumn : sourceColumns) {
            String normalized = normalizeHeaderValue(sourceColumn);
            if (StringUtils.isNotBlank(normalized) && !seenColumns.add(normalized)) {
                throw new IllegalArgumentException(Translator.get("i18n_excel_duplicate_source_column", normalized));
            }
        }
        List<String> comparedColumns = sourceColumns;
        if (includeColumnIndexes != null && !includeColumnIndexes.isEmpty()) {
            comparedColumns = new ArrayList<>();
            for (Integer originalIndex : includeColumnIndexes) {
                if (originalIndex == null || originalIndex < 0 || originalIndex >= sourceColumns.size()) {
                    comparedColumns.add("");
                } else {
                    comparedColumns.add(sourceColumns.get(originalIndex));
                }
            }
        }
        for (int i = 0; i < expectedColumns.size(); i++) {
            String expected = normalizeHeaderValue(expectedColumns.get(i));
            String actual = i < comparedColumns.size() ? normalizeHeaderValue(comparedColumns.get(i)) : "";
            if (!expected.equals(actual)) {
                String missing = StringUtils.isNotBlank(expected) ? expected : actual;
                throw new IllegalArgumentException(Translator.get("i18n_excel_source_column_not_found", missing));
            }
        }
        if (includeColumnIndexes == null || includeColumnIndexes.isEmpty()) {
            for (int i = expectedColumns.size(); i < sourceColumns.size(); i++) {
                if (StringUtils.isNotBlank(sourceColumns.get(i))) {
                    throw new IllegalArgumentException(Translator.get("i18n_excel_source_column_not_found", sourceColumns.get(i)));
                }
            }
        }
    }

    private void consumeExcelBatches(String sheetName, InputStream inputStream, int columnCount, int batchSize, List<Integer> includeColumnIndexes, List<String> expectedColumns, ExcelBatchConsumer consumer) throws Exception {
        BatchSheetHandler handler = new BatchSheetHandler(batchSize, columnCount, includeColumnIndexes, expectedColumns, consumer);
        ExcelReadOptions readOptions = new ExcelReadOptions();
        if (includeColumnIndexes != null && !includeColumnIndexes.isEmpty()) {
            readOptions.setIncludeColumnIndexes(includeColumnIndexes);
        }
        boolean matched = false;
        try (ExcelReadSession session = ExcelIO.openRead(inputStream, readOptions)) {
            for (ExcelSheetInfo sheet : session.getSheets()) {
                if (!sheetName.equalsIgnoreCase(sheet.getSheetName())) {
                    continue;
                }
                matched = true;
                session.read(sheet, handler);
                handler.throwIfEmptyHeaderHasData(sheet.getSheetName());
                break;
            }
        }
        if (!matched) {
            throw new IllegalArgumentException(Translator.get("i18n_excel_sheet_match_failed", sheetName));
        }
        if (expectedColumns != null && !handler.headerSeen()) {
            throw new IllegalArgumentException(Translator.get("i18n_excel_first_row_empty"));
        }
        handler.flush();
    }

    private void consumeCsvBatches(BufferedReader reader, int columnCount, int batchSize, ExcelBatchConsumer consumer) throws Exception {
        List<String[]> batch = new ArrayList<>(batchSize);
        String line;
        while ((line = readCsvRecord(reader)) != null) {
            List<String> cells = parseCsvRecord(line);
            if (isEmpty(cells)) {
                continue;
            }
            if (cells.size() > columnCount) {
                cells = cells.subList(0, columnCount);
            }
            batch.add(cells.toArray(new String[0]));
            if (batch.size() >= batchSize) {
                consumer.accept(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) {
            consumer.accept(batch);
            batch.clear();
        }
    }

    private static class BatchSheetHandler implements ExcelReadHandler {
        private final int batchSize;
        private final int columnCount;
        private final List<Integer> includeColumnIndexes;
        private final List<String> expectedColumns;
        private final ExcelBatchConsumer consumer;
        private final List<String> header = new ArrayList<>();
        private final List<Integer> headerKey = new ArrayList<>();
        private final List<Integer> emptyHeaderKeys = new ArrayList<>();
        private final Set<Integer> emptyHeaderColumnsWithData = new LinkedHashSet<>();
        private final List<String[]> batch = new ArrayList<>();
        private boolean headerSeen = false;

        BatchSheetHandler(int batchSize, int columnCount, List<Integer> includeColumnIndexes,
                          List<String> expectedColumns, ExcelBatchConsumer consumer) {
            this.batchSize = batchSize;
            this.columnCount = columnCount;
            this.includeColumnIndexes = includeColumnIndexes == null || includeColumnIndexes.isEmpty() ? null : includeColumnIndexes;
            this.expectedColumns = expectedColumns == null || expectedColumns.isEmpty() ? null : expectedColumns;
            this.consumer = consumer;
        }

        @Override
        public void onHeader(Map<Integer, ExcelCell> headMap) {
            headerSeen = true;
            List<Integer> keys = new ArrayList<>(headMap.keySet());
            Collections.sort(keys);
            List<String> sourceHeader = new ArrayList<>();
            for (Integer key : keys) {
                ExcelCell cellData = headMap.get(key);
                String value = cellValue(cellData);
                if (StringUtils.isEmpty(value)) {
                    if (includeColumnIndexes == null) {
                        emptyHeaderKeys.add(key);
                    }
                    continue;
                }
                sourceHeader.add(value);
                if (includeColumnIndexes == null) {
                    headerKey.add(key);
                    header.add(value);
                }
            }
            validateSourceHeader(sourceHeader);
            if (includeColumnIndexes != null) {
                return;
            }
        }

        private String cellValue(ExcelCell cellData) {
            if (cellData == null) {
                return null;
            }
            if (cellData.getType() == ExcelCellType.STRING) {
                return cellData.getStringValue();
            }
            if (cellData.getType() == ExcelCellType.NUMBER) {
                return cellData.getNumberValue() == null ? null : cellData.getNumberValue().toString();
            }
            return cellData.getStringValue();
        }

        private String normalizeHeader(String value) {
            return StringUtils.defaultString(value).replace(UFEFF, "");
        }

        private boolean headerSeen() {
            return headerSeen;
        }

        private void validateSourceHeader(List<String> sourceHeader) {
            if (expectedColumns == null) {
                return;
            }
            Set<String> seenColumns = new HashSet<>();
            for (String sourceColumn : sourceHeader) {
                String normalized = normalizeHeaderValue(sourceColumn);
                if (StringUtils.isNotBlank(normalized) && !seenColumns.add(normalized)) {
                    throw new IllegalArgumentException(Translator.get("i18n_excel_duplicate_source_column", normalized));
                }
            }
            if (sourceHeader.size() != expectedColumns.size()) {
                String missing;
                if (sourceHeader.size() < expectedColumns.size()) {
                    missing = expectedColumns.get(sourceHeader.size());
                } else {
                    missing = sourceHeader.get(expectedColumns.size());
                }
                throw new IllegalArgumentException(Translator.get("i18n_excel_source_column_not_found", missing));
            }
            for (int i = 0; i < expectedColumns.size(); i++) {
                String expected = normalizeHeaderValue(expectedColumns.get(i));
                String actual = normalizeHeaderValue(sourceHeader.get(i));
                if (!expected.equals(actual)) {
                    String missing = StringUtils.isNotBlank(expected) ? expected : actual;
                    throw new IllegalArgumentException(Translator.get("i18n_excel_source_column_not_found", missing));
                }
            }
        }

        @Override
        public void onRow(int rowIndex, Map<Integer, ExcelCell> dataMap) {
            if (includeColumnIndexes != null) {
                addSelectedRow(dataMap);
            } else {
                addFullRow(dataMap);
            }
            if (batch.size() >= batchSize) {
                flush();
            }
        }

        private void addSelectedRow(Map<Integer, ExcelCell> dataMap) {
            String[] row = new String[columnCount];
            for (int relativeIndex = 0; relativeIndex < includeColumnIndexes.size(); relativeIndex++) {
                Integer originalIndex = includeColumnIndexes.get(relativeIndex);
                if (originalIndex == null || originalIndex < 0 || originalIndex >= columnCount) {
                    continue;
                }
                ExcelCell cellData = dataMap.get(relativeIndex);
                String value = cellData == null ? null : cellData.getStringValue();
                if (StringUtils.isEmpty(value)) {
                    value = null;
                }
                row[originalIndex] = value;
            }
            batch.add(row);
        }

        private void addFullRow(Map<Integer, ExcelCell> dataMap) {
            for (Integer key : emptyHeaderKeys) {
                ExcelCell cellData = dataMap.get(key);
                if (cellData != null && StringUtils.isNotEmpty(cellData.getStringValue())) {
                    emptyHeaderColumnsWithData.add(key);
                }
            }
            List<String> line = new ArrayList<>();
            for (Integer key : headerKey) {
                ExcelCell cellData = dataMap.get(key);
                String value = cellData == null ? null : cellData.getStringValue();
                if (StringUtils.isEmpty(value)) {
                    value = null;
                }
                line.add(value);
            }
            int size = line.size();
            if (size < header.size()) {
                for (int i = 0; i < header.size() - size; i++) {
                    line.add(null);
                }
            }
            batch.add(line.toArray(new String[line.size()]));
        }

        private void throwIfEmptyHeaderHasData(String sheetName) {
            if (!emptyHeaderColumnsWithData.isEmpty()) {
                Integer emptyHeaderColumn = emptyHeaderColumnsWithData.iterator().next();
                DEException.throwException(Translator.get("i18n_excel_empty_header_with_data", sheetName, emptyHeaderColumn + 1));
            }
        }

        private void flush() {
            if (batch.isEmpty()) {
                return;
            }
            try {
                consumer.accept(new ArrayList<>(batch));
            } catch (Exception e) {
                DEException.throwException(e);
            } finally {
                batch.clear();
            }
        }
    }

    public static List<TableField> getTableFields(DatasourceRequest datasourceRequest) throws DEException {
        List<TableField> tableFields = new ArrayList<>();
        TypeReference<List<TableField>> listTypeReference = new TypeReference<List<TableField>>() {
        };
        try {
            String sheets = "";
            if (datasourceRequest.getDatasource().getType().equalsIgnoreCase("Excel")) {
                sheets = datasourceRequest.getDatasource().getConfiguration();
            } else {
                sheets = objectMapper.readTree(datasourceRequest.getDatasource().getConfiguration()).get("sheets").toString();
            }
            JsonNode rootNode = objectMapper.readTree(sheets);
            for (int i = 0; i < rootNode.size(); i++) {
                if (rootNode.get(i).get("deTableName").asText().equalsIgnoreCase(datasourceRequest.getTable())) {
                    tableFields = JsonUtil.parseList(rootNode.get(i).get("fields").toString(), listTypeReference);
                }
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }
        return tableFields;
    }

    public ExcelFileData parseSavedExcel(String filePath, String fileName) throws DEException {
        return parseSavedExcel(filePath, fileName, fileName);
    }

    public ExcelFileData parseSavedExcel(String filePath, String fileName, String originalFileName) throws DEException {
        try {
            ExcelFileGuard.resolve(java.nio.file.Path.of(path), filePath);
        } catch (IOException e) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        File file = new File(filePath);
        if (!file.exists() || !file.isFile()) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        String parseFileName = StringUtils.isNotBlank(originalFileName) ? originalFileName : fileName;
        if (StringUtils.isNotBlank(parseFileName) && parseFileName.lastIndexOf('.') < 0
                && StringUtils.isNotBlank(fileName) && fileName.lastIndexOf('.') >= 0) {
            parseFileName = parseFileName + fileName.substring(fileName.lastIndexOf('.'));
        }
        List<ExcelSheetData> parsed;
        try (InputStream inputStream = new FileInputStream(file)) {
            parsed = parseExcel(parseFileName, inputStream, false, parseFileName);
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            throw io.dataease.exception.RemoteFileErrors.parse(e);
        }
        List<ExcelSheetData> sheets = parsed.stream()
                .filter(excelSheetData -> !CollectionUtils.isEmpty(excelSheetData.getFields()))
                .collect(Collectors.toList());
        for (ExcelSheetData sheet : sheets) {
            sheet.setFileName(parseFileName);
            sheet.setPath(filePath);
            sheet.setTableName(sheet.getExcelLabel());
            sheet.setDeTableName("excel_" + sheet.getExcelLabel() + "_"
                    + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
            for (TableField field : sheet.getFields()) {
                if (field.getFieldType().equalsIgnoreCase("TEXT")) {
                    field.setDeType(0);
                    field.setDeExtractType(0);
                }
                if (field.getFieldType().equalsIgnoreCase("DATETIME")) {
                    field.setDeType(1);
                    field.setDeExtractType(1);
                }
                if (field.getFieldType().equalsIgnoreCase("LONG")) {
                    field.setDeType(2);
                    field.setDeExtractType(2);
                }
                if (field.getFieldType().equalsIgnoreCase("DOUBLE")) {
                    field.setDeType(3);
                    field.setDeExtractType(3);
                }
            }
        }
        ExcelFileData excelFileData = new ExcelFileData();
        excelFileData.setExcelLabel(StringUtils.substringBeforeLast(fileName, "."));
        excelFileData.setPath(filePath);
        excelFileData.setSheets(sheets);
        return excelFileData;
    }

    public ExcelFileData excelSaveAndParse(MultipartFile file, String createBy) throws DEException {
        String filename = file.getOriginalFilename();
        FileUtils.validateUploadFilename(filename);
        List<ExcelSheetData> excelSheetDataList = null;
        try (InputStream inputStream = file.getInputStream()) {
            excelSheetDataList = parseExcel(filename, inputStream, true, filename);
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            throw io.dataease.exception.RemoteFileErrors.parse(e);
        }
        List<ExcelSheetData> returnSheetDataList = excelSheetDataList.stream()
                .filter(excelSheetData -> !CollectionUtils.isEmpty(excelSheetData.getFields()))
                .collect(Collectors.toList());
        // save file
        String excelId = UUID.randomUUID().toString();
        String filePath = saveFile(file, excelId, createBy);
        long fileSize = file.getSize();

        for (ExcelSheetData excelSheetData : returnSheetDataList) {
            excelSheetData.setLastUpdateTime(System.currentTimeMillis());
            excelSheetData.setTableName(excelSheetData.getExcelLabel());
            excelSheetData.setDeTableName("excel_" + excelSheetData.getExcelLabel() + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
            excelSheetData.setPath(filePath);
            excelSheetData.setSheetId(UUID.randomUUID().toString());
            excelSheetData.setSheetExcelId(excelId);
            excelSheetData.setFileName(filename);
            /**
             * dataease字段类型：0-文本，1-时间，2-整型数值，3-浮点数值，4-布尔，5-地理位置，6-二进制
             */
            for (TableField field : excelSheetData.getFields()) {
                //TEXT LONG DATETIME DOUBLE
                if (field.getFieldType().equalsIgnoreCase("TEXT")) {
                    field.setDeType(0);
                    field.setDeExtractType(0);
                }
                if (field.getFieldType().equalsIgnoreCase("DATETIME")) {
                    field.setDeType(1);
                    field.setDeExtractType(1);
                }
                if (field.getFieldType().equalsIgnoreCase("LONG")) {
                    field.setDeType(2);
                    field.setDeExtractType(2);
                }
                if (field.getFieldType().equalsIgnoreCase("DOUBLE")) {
                    field.setDeType(3);
                    field.setDeExtractType(3);
                }

            }
            long size = 0;
            String unit = "B";
            if (fileSize / 1024 == 0) {
                size = fileSize;
            }
            if (0 < fileSize / 1024 && fileSize / 1024 < 1024) {
                size = fileSize / 1024;
                unit = "KB";
            }
            if (1024 <= fileSize / 1024) {
                size = fileSize / 1024 / 1024;
                unit = "MB";
            }
            excelSheetData.setSize(size + " " + unit);
        }
        ExcelFileData excelFileData = new ExcelFileData();
        excelFileData.setExcelLabel(filename.substring(0, filename.lastIndexOf('.')));
        excelFileData.setId(excelId);
        excelFileData.setPath(filePath);
        excelFileData.setSheets(returnSheetDataList);
        return excelFileData;
    }

    public static String checkStatus(DatasourceRequest datasourceRequest) throws FileNotFoundException {
        ExcelConfiguration excelConfiguration = JsonUtil.parseObject(datasourceRequest.getDatasource().getConfiguration(), ExcelConfiguration.class);
        Map<String, String> fileNames = new HashMap<>();
        try {
            fileNames = downLoadRemoteExcel(excelConfiguration);
            return "Success";
        } catch (Exception e) {
            throw e;
        } finally {
            if (StringUtils.isNotEmpty(fileNames.get("tranName"))) {
                FileUtils.deleteRegularFile(path, fileNames.get("tranName"));
            }
        }
    }

    public ExcelFileData parseRemoteExcel(RemoteExcelRequest remoteExcelRequest) throws DEException, FileNotFoundException {
        return parseRemoteExcel(remoteExcelRequest, true);
    }

    /**
     * 解析远程 Excel/CSV。
     *
     * @param isPreview true 时仅读取前 100 行用于界面预览；正式追加/导入等写入场景必须传 false 读取全量数据。
     */
    public ExcelFileData parseRemoteExcel(RemoteExcelRequest remoteExcelRequest, boolean isPreview) throws DEException, FileNotFoundException {
        Map<String, String> fileNames;
        try {
            fileNames = downLoadRemoteExcel(remoteExcelRequest);
        } catch (DEException e) {
            if (e.getCategory() != null) throw e;
            throw io.dataease.exception.RemoteFileErrors.classify(e);
        } catch (RuntimeException | FileNotFoundException e) {
            throw io.dataease.exception.RemoteFileErrors.classify(e);
        }
        Path localFile = Path.of(path, fileNames.get("tranName"));
        try (FileInputStream fileInputStream = new FileInputStream(localFile.toFile())) {
            String remoteName = fileNames.get("tranName").toLowerCase(Locale.ROOT);
            if (!remoteName.endsWith(".csv") && !remoteName.endsWith(".xls") && !remoteName.endsWith(".xlsx")) {
                throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_unsupported_file_format");
            }
            List<ExcelSheetData> returnSheetDataList = new ArrayList<>();
            try {
                returnSheetDataList = parseExcel(fileNames.get("tranName"), fileInputStream, isPreview, fileNames.get("fileName")).stream().filter(excelSheetData -> !CollectionUtils.isEmpty(excelSheetData.getFields())).collect(Collectors.toList());
            } catch (Exception e) {
                throw io.dataease.exception.RemoteFileErrors.parse(e);
            }
            for (ExcelSheetData excelSheetData : returnSheetDataList) {
                excelSheetData.setLastUpdateTime(System.currentTimeMillis());
                excelSheetData.setTableName(excelSheetData.getExcelLabel());
                excelSheetData.setDeTableName("excel_" + excelSheetData.getExcelLabel() + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
                excelSheetData.setPath(localFile.toString());
                excelSheetData.setSheetId(UUID.randomUUID().toString());
                excelSheetData.setSheetExcelId(fileNames.get("tranName").split("\\.")[0]);
                excelSheetData.setFileName(fileNames.get("fileName"));
                /**
                 * dataease字段类型：0-文本，1-时间，2-整型数值，3-浮点数值，4-布尔，5-地理位置，6-二进制
                 */
                for (TableField field : excelSheetData.getFields()) {
                    //TEXT LONG DATETIME DOUBLE
                    if (field.getFieldType().equalsIgnoreCase("TEXT")) {
                        field.setDeType(0);
                        field.setDeExtractType(0);
                    }
                    if (field.getFieldType().equalsIgnoreCase("DATETIME")) {
                        field.setDeType(1);
                        field.setDeExtractType(1);
                    }
                    if (field.getFieldType().equalsIgnoreCase("LONG")) {
                        field.setDeType(2);
                        field.setDeExtractType(2);
                    }
                    if (field.getFieldType().equalsIgnoreCase("DOUBLE")) {
                        field.setDeType(3);
                        field.setDeExtractType(3);
                    }
                }
                long size = 0;
                File file = localFile.toFile();
                String unit = "B";
                if (file.length() / 1024 == 0) {
                    size = file.length();
                }
                if (0 < file.length() / 1024 && file.length() / 1024 < 1024) {
                    size = file.length() / 1024;
                    unit = "KB";
                }
                if (1024 <= file.length() / 1024) {
                    size = file.length() / 1024 / 1024;
                    unit = "MB";
                }
                excelSheetData.setSize(size + " " + unit);
            }

            ExcelFileData excelFileData = new ExcelFileData();
            excelFileData.setExcelLabel(fileNames.get("fileName").split("\\.")[0]);
            excelFileData.setId(fileNames.get("tranName").split("\\.")[0]);
            excelFileData.setPath(localFile.toString());
            excelFileData.setSheets(returnSheetDataList);
            return excelFileData;
        } catch (IOException e) {
            DEException.throwException(e);
            return null;
        } finally {
            if (!Boolean.TRUE.equals(remoteExcelRequest.getPersist())) {
                FileUtils.deleteRegularFile(path, fileNames.get("tranName"));
            }
        }
    }

    private static Map<String, String> downLoadRemoteExcel(ExcelConfiguration remoteExcelRequest) throws DEException, FileNotFoundException {
        long[] retryDelays = {30_000L, 120_000L};
        for (int attempt = 0; attempt <= retryDelays.length; attempt++) {
            try {
                return downloadRemoteExcelOnce(remoteExcelRequest);
            } catch (Exception e) {
                if (attempt == retryDelays.length || !isTransientDownloadFailure(e)) {
                    throw asDownloadException(e);
                }
                try {
                    Thread.sleep(retryDelays[attempt]);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw asDownloadException(e);
                }
            }
        }
        throw new IllegalStateException("unreachable");
    }

    private static Map<String, String> downloadRemoteExcelOnce(ExcelConfiguration remoteExcelRequest) throws Exception {
        RemoteTransfer.sizeBytes(remoteExcelRequest.getMaxFileSizeMb(), 100, 1024);
        RemoteTransfer.timeoutMillis(remoteExcelRequest.getTransferTimeoutSeconds());
        Map<String, String> fileNames = new HashMap<>();
        File p = new File(path);
        if (!p.exists()) {
            p.mkdirs();
        }
        if (remoteExcelRequest.getUrl().trim().length() > MAX_REMOTE_URL_LENGTH) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_address_too_long");
        }
        if (remoteExcelRequest.getUrl().trim().startsWith("http")) {
            HttpClientConfig httpClientConfig = new HttpClientConfig();
            httpClientConfig.setMaxFileSizeMb(remoteExcelRequest.getMaxFileSizeMb());
            httpClientConfig.setResponseTimeout(RemoteTransfer.timeoutMillis(remoteExcelRequest.getTransferTimeoutSeconds()));
            if (StringUtils.isNotEmpty(remoteExcelRequest.getUserName()) && StringUtils.isNotEmpty(remoteExcelRequest.getPasswd())) {
                String authValue = "Basic " + Base64.getUrlEncoder().encodeToString((remoteExcelRequest.getUserName() + ":" + remoteExcelRequest.getPasswd()).getBytes());
                httpClientConfig.addHeader("Authorization", authValue);
            }
            fileNames = HttpClientUtil.downloadFile(remoteExcelRequest.getUrl(), httpClientConfig, path);
        } else if (remoteExcelRequest.getUrl().trim().regionMatches(true, 0, "smb://", 0, 6)) {
            fileNames = SmbFileDownloader.download(remoteExcelRequest, java.nio.file.Path.of(path));
        } else if (remoteExcelRequest.getUrl().trim().startsWith("ftp")) {
            fileNames = downLoadFromFtp(remoteExcelRequest);
        } else {
            throw DEException.of(io.dataease.exception.ErrorCategory.VALIDATION, "i18n_unsupported_protocol");
        }
        try {
            validateRemoteWorkbook(java.nio.file.Path.of(path, fileNames.get("tranName")));
        } catch (IOException e) {
            FileUtils.deleteRegularFile(path, fileNames.get("tranName"));
            throw io.dataease.exception.RemoteFileErrors.parse(e);
        }
        return fileNames;
    }

    private static boolean isTransientDownloadFailure(Exception e) {
        String msg = StringUtils.defaultString(e.getMessage()).toLowerCase();
        return msg.contains("timeout") || msg.contains("timed out") || msg.contains("429")
                || msg.contains("500") || msg.contains("502") || msg.contains("503") || msg.contains("504")
                || msg.contains("connection reset") || msg.contains("broken pipe");
    }

    private static DEException asDownloadException(Exception e) {
        if (e instanceof DEException de) return de;
        if (e instanceof FileNotFoundException fnf) return DEException.of(io.dataease.exception.ErrorCategory.NOT_FOUND, fnf.getMessage());
        return DEException.of(io.dataease.exception.ErrorCategory.INTERNAL, e.getMessage());
    }

    private static void validateRemoteWorkbook(java.nio.file.Path file) throws IOException {
        if (!file.toString().toLowerCase(Locale.ROOT).endsWith(".xlsx")) return;
        long total = 0;
        int entries = 0;
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(120);
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file.toFile())) {
            var items = zip.entries();
            byte[] buffer = new byte[8192];
            while (items.hasMoreElements()) {
                var entry = items.nextElement();
                if (++entries > 10000) throw new RemoteTransfer.LimitExceededException(Translator.get("i18n_remote_zip_entries"));
                long entryBytes = 0;
                try (InputStream input = zip.getInputStream(entry)) {
                    int n;
                    while ((n = input.read(buffer)) != -1) {
                        entryBytes += n; total += n;
                        validateRemoteWorkbookSize(entryBytes, total, entry.getCompressedSize());
                        if (System.nanoTime() >= deadline || Thread.currentThread().isInterrupted()) {
                            throw new RemoteTransfer.LimitExceededException(Translator.get("i18n_remote_transfer_timeout"));
                        }
                    }
                }
            }
        }
    }

    static void validateRemoteWorkbookSize(long entryBytes, long totalBytes, long compressedBytes) throws IOException {
        if (entryBytes > REMOTE_WORKBOOK_ENTRY_BYTES || totalBytes > REMOTE_WORKBOOK_TOTAL_BYTES
                || (entryBytes > 1024 * 1024 && entryBytes > 100 * Math.max(1, compressedBytes))) {
            throw new RemoteTransfer.LimitExceededException(Translator.get("i18n_remote_zip_size"));
        }
    }

    private static String saveFile(MultipartFile file, String fileNameUUID, String owner) throws DEException {
        String filePath = null;
        try {
            String filename = file.getOriginalFilename();
            FileUtils.validateUploadFilename(filename);
            String suffix = filename.substring(filename.lastIndexOf(".") + 1);
            java.nio.file.Path directory = ExcelFileGuard.uploadDirectory(java.nio.file.Path.of(path), owner);
            java.nio.file.Path target = directory.resolve(fileNameUUID + "." + suffix);
            filePath = target.toString();
            boolean created = false;
            try (InputStream input = file.getInputStream();
                 OutputStream output = java.nio.file.Files.newOutputStream(target,
                         java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE)) {
                created = true;
                input.transferTo(output);
            } catch (Exception e) {
                if (created) {
                    java.nio.file.Files.deleteIfExists(target);
                }
                throw e;
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }
        return filePath;
    }

    private static String saveFile(byte[] content, String filename, String fileNameUUID, String owner) throws DEException {
        String filePath = null;
        try {
            FileUtils.validateUploadFilename(filename);
            String suffix = filename.substring(filename.lastIndexOf(".") + 1);
            java.nio.file.Path directory = ExcelFileGuard.uploadDirectory(java.nio.file.Path.of(path), owner);
            java.nio.file.Path target = directory.resolve(fileNameUUID + "." + suffix);
            filePath = target.toString();
            boolean created = false;
            try (InputStream input = new ByteArrayInputStream(content);
                 OutputStream output = java.nio.file.Files.newOutputStream(target,
                         java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE)) {
                created = true;
                input.transferTo(output);
            } catch (Exception e) {
                if (created) {
                    java.nio.file.Files.deleteIfExists(target);
                }
                throw e;
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }
        return filePath;
    }

    private static boolean isEmpty(List<String> cells) {
        if (CollectionUtils.isEmpty(cells)) {
            return true;
        }
        boolean isEmpty = true;
        for (int i = 0; i < cells.size(); i++) {
            if (isEmpty && StringUtils.isEmpty(cells.get(i))) {
                isEmpty = true;
            } else {
                isEmpty = false;
            }
        }
        return isEmpty;
    }

    private static BufferedReader csvReader(InputStream inputStream) throws IOException {
        BufferedInputStream stream = new BufferedInputStream(inputStream);
        // Probe a bounded prefix; endOfInput=false allows a UTF-8 character split at the boundary.
        int sampleSize = 64 * 1024;
        stream.mark(sampleSize + 1);
        byte[] sample = stream.readNBytes(sampleSize);
        stream.reset();
        Charset charset = StandardCharsets.UTF_8;
        int bomLength = 0;
        if (sample.length >= 3 && sample[0] == (byte) 0xEF
                && sample[1] == (byte) 0xBB && sample[2] == (byte) 0xBF) {
            bomLength = 3;
        } else if (sample.length >= 2 && sample[0] == (byte) 0xFF && sample[1] == (byte) 0xFE) {
            charset = StandardCharsets.UTF_16LE;
            bomLength = 2;
        } else if (sample.length >= 2 && sample[0] == (byte) 0xFE && sample[1] == (byte) 0xFF) {
            charset = StandardCharsets.UTF_16BE;
            bomLength = 2;
        } else if (StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(sample), CharBuffer.allocate(sample.length), sample.length < sampleSize).isError()) {
            // Windows Excel's Chinese CSV uses GBK; GB18030 also decodes GBK/GB2312 files.
            charset = Charset.forName("GB18030");
        }
        stream.skipNBytes(bomLength);
        return new BufferedReader(new InputStreamReader(stream, charset));
    }

    private static String readCsvRecord(BufferedReader reader) throws IOException {
        StringBuilder record = new StringBuilder();
        boolean inQuotes = false;
        int lineNumber = 1;
        int c;
        while ((c = reader.read()) != -1) {
            if (c == '"') {
                reader.mark(1);
                int next = reader.read();
                if (next == '"') {
                    record.append("\"\"");
                    continue;
                }
                if (next != -1) {
                    reader.reset();
                }
                record.append('"');
                inQuotes = !inQuotes;
            } else {
                if (c == '\n' && !inQuotes) {
                    break;
                }
                if (c == '\n') {
                    lineNumber++;
                }
                if (c == '\r' && !inQuotes) {
                    reader.mark(1);
                    int next = reader.read();
                    if (next != '\n' && next != -1) {
                        reader.reset();
                    }
                    break;
                }
                record.append((char) c);
            }
            if (record.length() > CSV_ROW_LENGTH_LIMIT) {
                throw new IOException(Translator.get("i18n_csv_row_limit"));
            }
        }
        if (c == -1 && inQuotes) {
            throw new IOException("CSV unclosed quote before line " + lineNumber);
        }
        if (record.isEmpty() && c == -1) {
            return null;
        }
        return record.toString();
    }

    private static List<String> parseCsvRecord(String line) throws IOException {
        List<String> cells = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    cell.append('"'); i++;
                } else quoted = !quoted;
            } else if (c == ',' && !quoted) {
                cells.add(cell.toString()); cell.setLength(0);
                if (cells.size() >= CSV_COLUMN_LIMIT) throw new IOException(Translator.get("i18n_csv_column_limit"));
            } else cell.append(c);
            if (cell.length() > CSV_CELL_LENGTH_LIMIT) throw new IOException(Translator.get("i18n_csv_cell_limit"));
        }
        cells.add(cell.toString());
        return cells;
    }

    public static List<String[]> csvData(BufferedReader reader, boolean isPreview, int size) throws DEException {
        List<String[]> data = new ArrayList<>();
        try {
            String line;
            while ((!isPreview || data.size() < 100) && (line = readCsvRecord(reader)) != null) {
                List<String> cells = parseCsvRecord(line);
                if (!isEmpty(cells)) {
                    if (cells.size() > size) {
                        cells = cells.subList(0, size);
                    }
                    data.add(cells.toArray(new String[0]));
                }
            }
        } catch (Exception e) {
            DEException.throwException(e);
        }
        return data;
    }

    private String cellType(String value) {
        if (StringUtils.isEmpty(value) || value.length() > 19) {
            return "TEXT";
        }
        String regex = "^-?\\d+(\\.\\d+)?$";
        if (!value.matches(regex)) {
            return "TEXT";
        }
        try {
            Double d = Double.valueOf(value);
            double eps = 1e-10;
            if (d - Math.floor(d) < eps) {
                if (value.contains(".")) {
                    return "DOUBLE";
                }
                return "LONG";
            } else {
                return "DOUBLE";
            }
        } catch (Exception e2) {
            return "TEXT";
        }
    }

    private void cellType(String value, int i, TableField tableFiled) {
        if (StringUtils.isEmpty(value)) {
            return;
        }
        if (i == 0) {
            tableFiled.setFieldType(cellType(value));
        } else {
            String type = cellType(value);
            if (tableFiled.getFieldType() == null) {
                tableFiled.setFieldType(type);
            } else {
                if (type.equalsIgnoreCase("TEXT")) {
                    tableFiled.setFieldType(type);
                }
                if (type.equalsIgnoreCase("DOUBLE") && tableFiled.getFieldType().equalsIgnoreCase("LONG")) {
                    tableFiled.setFieldType(type);
                }
            }
        }

    }

    public class SheetDataCollector implements ExcelReadHandler {
        private final boolean preview;
        public SheetDataCollector() { this(false); }
        public SheetDataCollector(boolean preview) { this.preview = preview; }

        private List<String[]> data = new ArrayList<>();
        private List<String> header = new ArrayList<>();
        private List<Integer> headerKey = new ArrayList<>();
        private List<Integer> emptyHeaderKeys = new ArrayList<>();
        private Set<Integer> emptyHeaderColumnsWithData = new LinkedHashSet<>();

        @Override
        public void onHeader(Map<Integer, ExcelCell> headMap) {
            for (Integer key : headMap.keySet()) {
                ExcelCell cellData = headMap.get(key);
                String value = null;
                if (cellData.getType() == ExcelCellType.STRING) {
                    value = cellData.getStringValue();
                }
                if (cellData.getType() == ExcelCellType.NUMBER) {
                    value = cellData.getNumberValue() == null ? null : cellData.getNumberValue().toString();
                }
                if (StringUtils.isEmpty(value)) {
                    emptyHeaderKeys.add(key);
                    continue;
                }
                headerKey.add(key);
                header.add(value);
            }
        }

        @Override
        public void onRow(int rowIndex, Map<Integer, ExcelCell> dataMap) {
            if (preview && data.size() >= 100) throw new ExcelReadStopException();
            for (Integer key : emptyHeaderKeys) {
                ExcelCell cellData = dataMap.get(key);
                if (cellData != null && StringUtils.isNotEmpty(cellData.getStringValue())) {
                    emptyHeaderColumnsWithData.add(key);
                }
            }
            List<String> line = new ArrayList<>();
            for (Integer key : headerKey) {
                ExcelCell cellData = dataMap.get(key);
                String value = cellData == null ? null : cellData.getStringValue();
                if (cellData != null && cellData.getType() == ExcelCellType.ERROR) {
                    DEException.throwException(Translator.get("i18n_excel_error_cell_value"));
                }
                if (cellData != null && cellData.isFormula()
                        && (StringUtils.isEmpty(value) || "null".equals(value) || value.startsWith("#"))) {
                    DEException.throwException(Translator.get("i18n_excel_formula_cache_missing"));
                }
                if (StringUtils.isEmpty(value)) {
                    value = null;
                }
                line.add(value);
            }
            int size = line.size();
            if (size < header.size()) {
                for (int i = 0; i < header.size() - size; i++) {
                    line.add(null);
                }
            }
            data.add(line.toArray(new String[line.size()]));
        }

        public void clear() {
            data.clear();
            header.clear();
            headerKey.clear();
            emptyHeaderKeys.clear();
            emptyHeaderColumnsWithData.clear();
        }

        public List<String[]> getData() {
            return data;
        }

        public List<String> getHeader() {
            return header;
        }

        public Set<Integer> getEmptyHeaderColumnsWithData() {
            return emptyHeaderColumnsWithData;
        }
    }


    private void validateFirstRowMergedCells(byte[] content, String suffix) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                int mergedRegions = sheet.getNumMergedRegions();
                for (int j = 0; j < mergedRegions; j++) {
                    CellRangeAddress range = sheet.getMergedRegion(j);
                    if (range.getFirstRow() == 0) {
                        throw DEException.of(ErrorCategory.VALIDATION,
                                "i18n_excel_first_row_merged", sheet.getSheetName());
                    }
                }
            }
        }
    }

    private void validateFirstRowMergedCells(Path file, String suffix) throws IOException {
        try {
            if (StringUtils.equalsIgnoreCase(suffix, "xlsx")) {
                validateXlsxFirstRowMergedCells(file);
                return;
            }
            if (StringUtils.equalsIgnoreCase(suffix, "xls")) {
                validateXlsFirstRowMergedCells(file);
            }
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private void validateXlsxFirstRowMergedCells(Path file) throws Exception {
        try (OPCPackage pkg = OPCPackage.open(file.toFile(), PackageAccess.READ)) {
            XSSFReader reader = new XSSFReader(pkg);
            XSSFReader.SheetIterator sheets = reader.getSheetIterator();
            while (sheets.hasNext()) {
                try (InputStream sheetStream = sheets.next()) {
                    String sheetName = sheets.getSheetName();
                    if (hasFirstRowMergeCell(sheetStream)) {
                        throw DEException.of(ErrorCategory.VALIDATION, "i18n_excel_first_row_merged", sheetName);
                    }
                }
            }
        }
    }

    private boolean hasFirstRowMergeCell(InputStream sheetStream) throws Exception {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty("javax.xml.stream.isSupportingExternalEntities", false);
        XMLStreamReader reader = factory.createXMLStreamReader(sheetStream);
        try {
            while (reader.hasNext()) {
                if (reader.isStartElement() && "mergeCell".equals(reader.getLocalName())) {
                    String ref = reader.getAttributeValue(null, "ref");
                    if (StringUtils.isNotBlank(ref)) {
                        CellRangeAddress range = CellRangeAddress.valueOf(ref);
                        if (range.getFirstRow() == 0) {
                            return true;
                        }
                    }
                }
                reader.next();
            }
        } finally {
            reader.close();
        }
        return false;
    }

    private void validateXlsFirstRowMergedCells(Path file) throws Exception {
        try (POIFSFileSystem fs = new POIFSFileSystem(file.toFile())) {
            HSSFRequest request = new HSSFRequest();
            java.util.List<String> sheetNames = new java.util.ArrayList<>();
            int[] currentSheet = {-1};
            String[] mergedSheet = {null};
            request.addListenerForAllRecords(new HSSFListener() {
                @Override
                public void processRecord(org.apache.poi.hssf.record.Record record) {
                    if (record instanceof BoundSheetRecord bound) {
                        sheetNames.add(bound.getSheetname());
                    } else if (record instanceof BOFRecord bof && bof.getType() == BOFRecord.TYPE_WORKSHEET) {
                        currentSheet[0]++;
                    } else if (record instanceof MergeCellsRecord merge) {
                        if (currentSheet[0] < 0 || currentSheet[0] >= sheetNames.size()) {
                            return;
                        }
                        for (int i = 0; i < merge.getNumAreas(); i++) {
                            CellRangeAddress area = merge.getAreaAt(i);
                            if (area.getFirstRow() == 0) {
                                mergedSheet[0] = sheetNames.get(currentSheet[0]);
                                return;
                            }
                        }
                    }
                }
            });
            new HSSFEventFactory().processWorkbookEvents(request, fs);
            if (mergedSheet[0] != null) {
                throw DEException.of(ErrorCategory.VALIDATION, "i18n_excel_first_row_merged", mergedSheet[0]);
            }
        }
    }

    private List<ExcelSheetData> parseExcel(String filename, InputStream inputStream, boolean isPreview, String originFilename) throws IOException {
        String suffix = filename.substring(filename.lastIndexOf(".") + 1);
        boolean csv = StringUtils.equalsIgnoreCase(suffix, "csv");
        byte[] content = csv ? null : inputStream.readAllBytes();
        if (!csv && (StringUtils.equalsIgnoreCase(suffix, "xlsx") || StringUtils.equalsIgnoreCase(suffix, "xls"))) {
            validateFirstRowMergedCells(content, suffix);
        }
        try (InputStream excelStream = csv ? inputStream : new ByteArrayInputStream(content)) {
            List<ExcelSheetData> excelSheetDataList = new ArrayList<>();
            if (StringUtils.equalsIgnoreCase(suffix, "xlsx") || StringUtils.equalsIgnoreCase(suffix, "xls")) {
                SheetDataCollector collector = new SheetDataCollector(isPreview);
                try (ExcelReadSession session = ExcelIO.openRead(excelStream, new ExcelReadOptions())) {
                    List<ExcelSheetInfo> sheets = session.getSheets();
                    if (sheets.size() > 100) throw DEException.of(ErrorCategory.VALIDATION, "i18n_excel_sheet_limit");
                    for (ExcelSheetInfo sheet : sheets) {
                        collector.clear();
                        List<TableField> fields = new ArrayList<>();
                        session.read(sheet, collector);
                        if (CollectionUtils.isEmpty(collector.getHeader())) {
                            DEException.throwException(sheet.getSheetName() + "首行不能为空！");
                        }
                        if (!collector.getEmptyHeaderColumnsWithData().isEmpty()) {
                            Integer emptyHeaderColumn = collector.getEmptyHeaderColumnsWithData().iterator().next();
                            DEException.throwException(Translator.get("i18n_excel_empty_header_with_data", sheet.getSheetName(), emptyHeaderColumn + 1));
                        }
                        for (String s : collector.getHeader()) {
                            if (!EngineProvider.isValidIdentifier(s)) {
                                throw DEException.of(ErrorCategory.VALIDATION,
                                        "i18n_excel_illegal_identifier", sheet.getSheetName(), s);
                            }
                            TableField tableFiled = new TableField();
                            tableFiled.setFieldType(null);
                            tableFiled.setName(s);
                            tableFiled.setOriginName(s);
                            tableFiled.setChecked(true);
                            fields.add(tableFiled);
                        }
                        List<String[]> data = new ArrayList<>(collector.getData());
                        if (isPreview) {
                            for (int i = 0; i < data.size(); i++) {
                                for (int j = 0; j < data.get(i).length; j++) {
                                    if (j < fields.size()) {
                                        cellType(data.get(i)[j], i, fields.get(j));
                                    }
                                }
                            }
                            if (data.size() > 100) {
                                data = data.subList(0, 100);
                            }
                        }

                        for (int i = 0; i < fields.size(); i++) {
                            if (StringUtils.isEmpty(fields.get(i).getFieldType())) {
                                fields.get(i).setFieldType("TEXT");
                            }
                        }

                        ExcelSheetData excelSheetData = new ExcelSheetData();
                        excelSheetData.setFields(fields);
                        excelSheetData.setData(data);
                        excelSheetData.setFileName(filename);
                        excelSheetData.setExcelLabel(sheet.getSheetName());
                        excelSheetDataList.add(excelSheetData);
                    }
                }
            }

            if (StringUtils.equalsIgnoreCase(suffix, "csv")) {
                List<TableField> fields = new ArrayList<>();
                BufferedReader reader = csvReader(excelStream);
                String s = readCsvRecord(reader);// first logical record
                if (StringUtils.isEmpty(s)) {
                    DEException.throwException(Translator.get("i18n_excel_first_row_empty"));
                }
                List<String> headerCells = parseCsvRecord(s);
                for (int i = 0; i < headerCells.size(); i++) {
                    String filedName = headerCells.get(i);
                    if (StringUtils.isEmpty(filedName)) {
                        DEException.throwException(Translator.get("i18n_excel_error_first_row"));
                    }
                    if (filedName.startsWith(UFEFF)) {
                        filedName = filedName.replace(UFEFF, "");
                    }
                    if (!EngineProvider.isValidIdentifier(filedName)) {
                        String excelLabel = originFilename.lastIndexOf('.') > 0
                                ? originFilename.substring(0, originFilename.lastIndexOf('.'))
                                : originFilename;
                        throw DEException.of(ErrorCategory.VALIDATION,
                                "i18n_excel_illegal_identifier", excelLabel, filedName);
                    }
                    TableField tableFiled = new TableField();
                    tableFiled.setName(filedName);
                    tableFiled.setOriginName(filedName);
                    tableFiled.setFieldType(null);
                    tableFiled.setChecked(true);
                    fields.add(tableFiled);
                }
                List<String[]> data = csvData(reader, isPreview, fields.size());
                if (isPreview) {
                    for (int i = 0; i < data.size(); i++) {
                        for (int j = 0; j < data.get(i).length; j++) {
                            if (j < fields.size()) {
                                cellType(data.get(i)[j], i, fields.get(j));
                            }
                        }
                    }
                    if (data.size() > 100) {
                        data = data.subList(0, 100);
                    }
                }
                for (int i = 0; i < fields.size(); i++) {
                    if (StringUtils.isEmpty(fields.get(i).getFieldType())) {
                        fields.get(i).setFieldType("TEXT");
                    }
                }

                ExcelSheetData excelSheetData = new ExcelSheetData();
                String[] fieldArray = fields.stream().map(TableField::getName).toArray(String[]::new);
                excelSheetData.setFields(fields);
                excelSheetData.setData(data);
                excelSheetData.setFileName(filename);
                excelSheetData.setExcelLabel(originFilename.substring(0, originFilename.lastIndexOf('.')));
                excelSheetDataList.add(excelSheetData);
            }

            for (ExcelSheetData excelSheetData : excelSheetDataList) {
                List<String[]> data = excelSheetData.getData();
                String[] fieldArray = excelSheetData.getFields().stream().map(TableField::getName).toArray(String[]::new);

                List<Map<String, Object>> jsonArray = new ArrayList<>();
                if (data != null) {
                    jsonArray = data.stream().map(ele -> {
                        Map<String, Object> map = new HashMap<>();
                        for (int i = 0; i < fieldArray.length; i++) {
                            map.put(fieldArray[i], i < ele.length ? ele[i] : "");
                        }
                        return map;
                    }).collect(Collectors.toList());
                }
                excelSheetData.setJsonArray(jsonArray);
            }

            return excelSheetDataList;
        }
    }

    public static Map<String, String> downLoadFromFtp(ExcelConfiguration remoteExcelRequest) {
        Map<String, String> fileNames = new HashMap<>();
        String username = "";
        String password = "";
        String serverAddress = "";
        String filePath = "";
        if (remoteExcelRequest.getUrl().contains("@")) {
            String regex = "ftp://([^:]+):([^@]+)@([^/]+)(.*)";
            Pattern pattern = Pattern.compile(regex);
            Matcher matcher = pattern.matcher(remoteExcelRequest.getUrl());
            if (matcher.find()) {
                username = matcher.group(1);
                password = matcher.group(2);
                serverAddress = matcher.group(3);
                filePath = matcher.group(4);
            } else {
                DEException.throwException(Translator.get("i18n_invalid_address"));
            }
        } else {
            String regex = "ftp://([^/]+)(.*)";
            Pattern pattern = Pattern.compile(regex);
            Matcher matcher = pattern.matcher(remoteExcelRequest.getUrl());
            if (matcher.find()) {
                serverAddress = matcher.group(1);
                filePath = matcher.group(2);
            } else {
                DEException.throwException(Translator.get("i18n_invalid_address"));
            }
        }
        if (StringUtils.isNotEmpty(remoteExcelRequest.getUserName())) {
            username = remoteExcelRequest.getUserName();
        }
        if (StringUtils.isNotEmpty(remoteExcelRequest.getPasswd())) {
            password = remoteExcelRequest.getPasswd();
        }
        filePath = filePath.startsWith("/") ? filePath.substring(1) : filePath;
        String suffix = filePath.substring(filePath.lastIndexOf(".") + 1);
        if (!Arrays.asList("csv", "xlsx", "xls").contains(suffix)) {
            DEException.throwException(Translator.get("i18n_unsupported_file_format"));
        }
        String tranName = UUID.randomUUID().toString() + "." + suffix;
        Path localFilePath = Path.of(path, tranName);
        fileNames.put("fileName", filePath);
        fileNames.put("tranName", tranName);

        try {
            URL url;
            if (StringUtils.isNotEmpty(username) && StringUtils.isNotEmpty(password)) {
                url = new URL("ftp://" + username + ":" + URLEncoder.encode(password, StandardCharsets.UTF_8) + "@" + serverAddress + "/" + filePath);
            } else {
                url = new URL("ftp://" + serverAddress + "/" + filePath);
            }

            URLConnection conn = url.openConnection();
            long timeout = RemoteTransfer.timeoutMillis(remoteExcelRequest.getTransferTimeoutSeconds());
            conn.setConnectTimeout((int) Math.min(30_000, timeout));
            conn.setReadTimeout((int) Math.min(60_000, timeout));
            java.util.concurrent.atomic.AtomicReference<InputStream> active = new java.util.concurrent.atomic.AtomicReference<>();
            try (RemoteTransfer transfer = new RemoteTransfer(
                    RemoteTransfer.sizeBytes(remoteExcelRequest.getMaxFileSizeMb(), 100, 1024),
                    RemoteTransfer.timeoutMillis(remoteExcelRequest.getTransferTimeoutSeconds()), () -> {
                InputStream stream = active.get();
                if (stream != null) try { stream.close(); } catch (IOException ignored) { }
            }); InputStream raw = conn.getInputStream()) {
                active.set(raw);
                transfer.checkLength(conn.getContentLengthLong());
                try (InputStream input = transfer.wrap(raw);
                     OutputStream output = Files.newOutputStream(localFilePath)) {
                    input.transferTo(output);
                }
            }

        } catch (IOException e) {
            FileUtils.deleteRegularFile(path, tranName);
            if (StringUtils.containsIgnoreCase(e.getMessage(), "Invalid username/password")) {
                throw DEException.of(io.dataease.exception.ErrorCategory.UPSTREAM, "i18n_ftp_invalid_credentials").causedBy(e);
            }
            throw io.dataease.exception.RemoteFileErrors.classify(e);
        }
        return fileNames;
    }

}

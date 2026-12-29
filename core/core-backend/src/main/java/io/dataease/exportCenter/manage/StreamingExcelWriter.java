package io.dataease.exportCenter.manage;

import io.dataease.chart.manage.ExcelExportContentService;
import io.dataease.chart.utils.ChartDataBuild;
import io.dataease.constant.DeTypeConstants;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.JdbcExport;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.extensions.view.dto.ColumnPermissionItem;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.DeferredSXSSFWorkbook;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/** One instance per export. POI pulls successive sheets from the same forward-only result set. */
@Slf4j
final class StreamingExcelWriter {
    private static final Pattern EXCEL_ESCAPE = Pattern.compile("_(?=x[0-9a-fA-F]{4}_)");
    private final ExcelExportContentService formats;
    private final BooleanSupplier cancelled;
    private final IntConsumer progress;
    private final int sheetLimit;
    private long queryNanos;
    private long written;
    private long readNanos;
    private long transformNanos;
    private long cellNanos;
    private long watermarkNanos;
    private long mergeNanos;
    private long sampledJvmHeapMax;
    private int percent;

    StreamingExcelWriter(ExcelExportContentService formats, BooleanSupplier cancelled, IntConsumer progress, int sheetLimit) {
        this.formats = formats;
        this.cancelled = cancelled;
        this.progress = progress;
        this.sheetLimit = sheetLimit;
    }

    record Projection(List<? extends DatasetTableFieldDTO> fields, String[] headers,
                      Map<String, ColumnPermissionItem> masks, Set<String> zeroFields, boolean chart, boolean merge) {
    }

    private void check() {
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) {
            throw new CancellationException("Excel export cancelled");
        }
    }

    boolean write(ExportTaskFileTarget target, CalciteProvider provider, JdbcExport.Plan plan,
                  Projection projection, byte[] watermark) throws Exception {
        check();
        if (projection.chart() && !formats.supportsDetailStyles(projection.fields())) {
            return false;
        }
        Path file = Path.of(target.filePath());
        Path raw = Files.createTempFile(file.getParent(), ".rows-", ".part");
        Path stamped = null;
        long start = System.nanoTime();
        try (var merges = new StreamingMerges(file.getParent())) {
            var marks = watermark == null ? null : new StreamingWatermark(watermark);
            boolean supported = provider.streamExport(plan, (cursor, total) -> {
                queryNanos = System.nanoTime() - start;
                writeRows(raw, cursor, total, projection, marks, merges);
            }, cancelled);
            if (!supported) {
                return false;
            }
            check();
            Path ready = raw;
            if (marks != null || !merges.isEmpty()) {
                stamped = Files.createTempFile(file.getParent(), ".xlsx-", ".part");
                finishParts(raw, stamped, marks, merges);
                ready = stamped;
            }
            check();
            try (ZipFile zip = new ZipFile(ready.toFile())) {
                for (int i = 1; i <= sheets(written); i++) {
                    var sheet = zip.getEntry("xl/worksheets/sheet" + i + ".xml");
                    if (sheet == null || sheet.getSize() <= 0) {
                        throw new IOException("Missing Excel worksheet");
                    }
                }
            }
            Files.move(ready, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            sampleHeap();
            // DeferredSXSSF compresses while writing rows. Finalization includes the remaining ZIP and publication work.
            long elapsed = System.nanoTime() - start;
            long other = elapsed - queryNanos - readNanos - transformNanos - cellNanos - watermarkNanos - mergeNanos;
            log.info("Excel export {} rows={} countQueries=1 detailQueries=1 prepareAndQueryMs={} readMs={} transformMs={} "
                            + "writeAndCompressMs={} watermarkMs={} insertMergesMs={} finalizeMs={} elapsedMs={} sampledJvmHeapMaxBytes={}",
                    target.taskId(), written, queryNanos / 1_000_000, readNanos / 1_000_000, transformNanos / 1_000_000,
                    cellNanos / 1_000_000, watermarkNanos / 1_000_000, mergeNanos / 1_000_000, other / 1_000_000,
                    elapsed / 1_000_000, sampledJvmHeapMax);
            return true;
        } finally {
            try {
                Files.deleteIfExists(raw);
            } finally {
                if (stamped != null) {
                    Files.deleteIfExists(stamped);
                }
            }
        }
    }

    private void sampleHeap() {
        var runtime = Runtime.getRuntime();
        sampledJvmHeapMax = Math.max(sampledJvmHeapMax, runtime.totalMemory() - runtime.freeMemory());
    }

    // DeferredSXSSF serializes the sheet template before it asks us for rows. Only rewrite
    // the entries that need merge ranges or watermark anchors, copying the rest compressed.
    private void finishParts(Path raw, Path target, StreamingWatermark marks, StreamingMerges merges) throws IOException {
        try (var zip = org.apache.commons.compress.archivers.zip.ZipFile.builder().setPath(raw).get();
             var out = new ZipArchiveOutputStream(target)) {
            var entries = zip.getEntries();
            while (entries.hasMoreElements()) {
                check();
                var entry = entries.nextElement();
                String name = entry.getName();
                if (merges.contains(name)) {
                    out.putArchiveEntry(new ZipArchiveEntry(name));
                    try (var input = zip.getInputStream(entry)) {
                        long before = System.nanoTime();
                        merges.insert(name, input, entry.getSize(), out, this::check);
                        mergeNanos += System.nanoTime() - before;
                    }
                    out.closeArchiveEntry();
                } else if (marks != null && marks.contains(name)) {
                    out.putArchiveEntry(new ZipArchiveEntry(name));
                    long before = System.nanoTime();
                    marks.writeDrawing(out, name, this::check);
                    watermarkNanos += System.nanoTime() - before;
                    out.closeArchiveEntry();
                } else {
                    try (var input = zip.getRawInputStream(entry)) {
                        out.addRawArchiveEntry(entry, input);
                    }
                }
            }
            if (marks != null && !marks.complete()) {
                throw new IOException("Missing Excel watermark drawing");
            }
        }
    }

    private int sheets(long total) {
        return Math.toIntExact(Math.max(1, (total + sheetLimit - 1) / sheetLimit));
    }

    private void writeRows(Path raw, JdbcExport.Cursor cursor, long total, Projection projection,
                           StreamingWatermark marks, StreamingMerges merges) throws Exception {
        try (var book = new DeferredSXSSFWorkbook()) {
            book.setShouldCalculateSheetDimensions(false);
            var header = book.createCellStyle();
            var font = book.createFont();
            font.setFontHeightInPoints((short) 12);
            font.setBold(true);
            header.setFont(font);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            List<Column> columns = columns(book, projection);
            int mergeColumns = projection.merge() ? (int) projection.fields().stream()
                    .map(ChartViewFieldDTO.class::cast).filter(field -> !field.isHide())
                    .takeWhile(field -> !"q".equalsIgnoreCase(field.getGroupType())).count() : 0;
            for (int i = 0; i < sheets(total); i++) {
                check();
                var sheet = book.createSheet("数据" + (i + 1));
                var template = book.getXSSFWorkbook().getSheetAt(i);
                int rows = (int) Math.min(sheetLimit, total - (long) i * sheetLimit);
                template.setDimensionOverride(new CellRangeAddress(0, rows, 0, columns.size() - 1));
                for (int j = 0; j < columns.size(); j++) {
                    sheet.setColumnWidth(j, 255 * 20);
                }
                if (marks != null) {
                    long before = System.nanoTime();
                    marks.prepare(template, rows, columns.size());
                    watermarkNanos += System.nanoTime() - before;
                }
                long offset = (long) i * sheetLimit;
                String entry = template.getPackagePart().getPartName().getName().substring(1);
                sheet.setRowGenerator(output -> {
                    if (written != offset) {
                        throw new IOException("Unexpected Excel sheet order");
                    }
                    var titles = output.createRow(0);
                    for (int j = 0; j < columns.size(); j++) {
                        Cell cell = titles.createCell(j);
                        cell.setCellValue(text(columns.get(j).title()));
                        cell.setCellStyle(header);
                    }
                    String[] visible = new String[columns.size()];
                    try (var groups = merges.sheet(entry, mergeColumns)) {
                        for (int r = 1; r <= rows; r++) {
                            if ((written & 127) == 0) {
                                check();
                            }
                            long before = System.nanoTime();
                            String[] values;
                            try {
                                values = cursor.next();
                            } catch (Exception failure) {
                                throw new IOException("Failed to read Excel export row", failure);
                            }
                            if (values == null || values.length < projection.fields().size()) {
                                throw new IOException("Export result changed during query");
                            }
                            long fetched = System.nanoTime();
                            readNanos += fetched - before;
                            for (int j = 0; j < columns.size(); j++) {
                                Column column = columns.get(j);
                                visible[j] = column.value(values[column.index()]);
                                groups.visit(r + 1, j, visible[j]);
                            }
                            long transformed = System.nanoTime();
                            transformNanos += transformed - fetched;
                            var row = output.createRow(r);
                            for (int j = 0; j < columns.size(); j++) {
                                columns.get(j).write(row.createCell(j), visible[j]);
                            }
                            cellNanos += System.nanoTime() - transformed;
                            int current = (int) (++written * 98 / total);
                            if (current > percent) {
                                percent = current;
                                sampleHeap();
                                progress.accept(current);
                            }
                        }
                    }
                });
            }
            try (var out = new BufferedOutputStream(Files.newOutputStream(raw), 1 << 20)) {
                book.write(out);
            }
            if (written != total || cursor.next() != null) {
                throw new IOException("Export row count changed during query");
            }
        }
    }

    private List<Column> columns(DeferredSXSSFWorkbook book, Projection projection) {
        List<Column> result = new ArrayList<>();
        var styleCache = new HashMap<String, CellStyle>();
        var plain = book.createCellStyle();
        plain.setDataFormat(book.createDataFormat().getFormat("0"));
        var general = book.getCellStyleAt(0);
        for (int i = 0; i < projection.fields().size(); i++) {
            var field = projection.fields().get(i);
            var chartField = projection.chart() ? (ChartViewFieldDTO) field : null;
            if (chartField != null && chartField.isHide()) {
                continue;
            }
            String name = field.getDataeaseName();
            boolean integer = DeTypeConstants.DE_INT.equals(field.getDeType());
            boolean numeric = integer || DeTypeConstants.DE_FLOAT.equals(field.getDeType());
            var formatter = chartField == null ? null : chartField.getFormatterCfg();
            CellStyle[] styles = numeric && chartField != null ? formats.detailStyles(book, formatter, styleCache)
                    : new CellStyle[]{integer ? plain : general};
            BigDecimal unit = formatter == null || "percent".equalsIgnoreCase(formatter.getType())
                    ? BigDecimal.ONE : BigDecimal.valueOf(formatter.getUnit());
            result.add(new Column(i, projection.headers()[i], projection.masks().get(name),
                    projection.zeroFields().contains(name), numeric, !projection.chart() && numeric && !integer, unit, styles, general));
        }
        return result;
    }

    private static String text(String value) {
        return value != null && value.contains("_x") ? EXCEL_ESCAPE.matcher(value).replaceAll("_x005F_") : value;
    }

    private record Column(int index, String title, ColumnPermissionItem mask, boolean zero, boolean numeric, boolean datasetFloat,
                          BigDecimal unit, CellStyle[] styles, CellStyle general) {
        String value(String raw) {
            if (mask != null && datasetFloat && raw != null && (raw.indexOf('E') >= 0 || raw.indexOf('e') >= 0)) {
                raw = String.format("%.8f", new BigDecimal(raw));
            }
            return mask == null ? raw : ChartDataBuild.desensitizationValue(mask, String.valueOf(raw));
        }

        void write(Cell cell, String value) {
            if (value == null) {
                if (zero) {
                    cell.setCellValue(0);
                }
                return;
            }
            if (numeric && mask == null && !value.isEmpty()) {
                try {
                    BigDecimal number = new BigDecimal(value);
                    if (!BigDecimal.ONE.equals(unit)) {
                        number = number.divide(unit);
                    }
                    number = number.stripTrailingZeros();
                    int scale = Math.max(0, number.scale());
                    double converted = number.doubleValue();
                    // Excel only retains 15 significant digits. Keep identifiers and precise amounts as text.
                    if (number.precision() <= 15 && Double.isFinite(converted)
                            && (number.signum() == 0 || Math.abs(converted) >= Double.MIN_NORMAL)
                            && (styles.length == 1 || scale < styles.length)) {
                        cell.setCellValue(converted);
                        cell.setCellStyle(styles.length == 1 ? styles[0] : styles[scale]);
                        return;
                    }
                } catch (NumberFormatException | ArithmeticException ignored) {
                    // e.g. the "-" placeholder of an aggregate field in a detail export.
                }
            }
            cell.setCellValue(text(value));
            cell.setCellStyle(general);
        }
    }
}

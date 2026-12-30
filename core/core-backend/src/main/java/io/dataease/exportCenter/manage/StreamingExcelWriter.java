package io.dataease.exportCenter.manage;

import io.dataease.chart.manage.ExcelExportContentService;
import io.dataease.chart.utils.ChartDataBuild;
import io.dataease.constant.DeTypeConstants;
import io.dataease.datasource.provider.CalciteProvider;
import io.dataease.datasource.provider.JdbcExport;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.view.dto.ChartViewFieldDTO;
import io.dataease.extensions.view.dto.ColumnPermissionItem;
import io.dataease.extensions.view.dto.FormatterCfgDTO;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.DeferredSXSSFWorkbook;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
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
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/** One instance per export. A single forward-only result set feeds successive sheets. */
@Slf4j
final class StreamingExcelWriter {
    private static final Pattern EXCEL_ESCAPE = Pattern.compile("_(?=x[0-9a-fA-F]{4}_)");
    private final ExcelExportContentService formats;
    private final BooleanSupplier cancelled;
    @FunctionalInterface
    interface Progress {
        void update(int percent, long writtenRows);
    }

    private final Progress progress;
    private final int sheetLimit;
    private long queryNanos;
    private long written;
    private long readNanos;
    private long transformNanos;
    private long cellNanos;
    private long watermarkNanos;
    private long mergeNanos;
    private long sampledJvmHeapMax;
    private long lastUpdate;
    private int lastPercent;

    StreamingExcelWriter(ExcelExportContentService formats, BooleanSupplier cancelled, Progress progress, int sheetLimit) {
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
        Path ready = Files.createTempFile(file.getParent(), ".xlsx-", ".part");
        long start = System.nanoTime();
        try {
            try (var merges = new StreamingMerges(file.getParent());
                 var parts = new StreamingSheetParts(file.getParent(), this::check);
                 var book = new DeferredSXSSFWorkbook()) {
                var marks = watermark == null ? null : new StreamingWatermark(watermark);
                boolean supported = provider.streamExport(plan, (cursor, limit) -> {
                    queryNanos = System.nanoTime() - start;
                    writeRows(book, parts, cursor, limit, projection, marks, merges);
                }, cancelled);
                if (!supported) {
                    return false;
                }
                check();
                progress.update(98, written);
                sampleHeap();
                check();
                finishParts(book, parts, ready, marks, merges);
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
            check();
            Files.move(ready, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            sampleHeap();
            // DeferredSXSSF compresses while writing rows. Finalization includes the remaining ZIP and publication work.
            long elapsed = System.nanoTime() - start;
            long other = elapsed - queryNanos - readNanos - transformNanos - cellNanos - watermarkNanos - mergeNanos;
            log.info("Excel export {} rows={} countQueries=0 detailQueries=1 prepareAndQueryMs={} readMs={} transformMs={} "
                            + "writeAndCompressMs={} watermarkMs={} insertMergesMs={} finalizeMs={} elapsedMs={} sampledJvmHeapMaxBytes={}",
                    target.taskId(), written, queryNanos / 1_000_000, readNanos / 1_000_000, transformNanos / 1_000_000,
                    cellNanos / 1_000_000, watermarkNanos / 1_000_000, mergeNanos / 1_000_000, other / 1_000_000,
                    elapsed / 1_000_000, sampledJvmHeapMax);
            return true;
        } finally {
            Files.deleteIfExists(ready);
        }
    }

    // Legacy clients expect a numeric upper-bound estimate. Show the actual row count to
    // current clients, including long exports whose estimate stays below one percent.
    private void reportRows(long limit) {
        if (written != 1 && (written & 1023) != 0) {
            return;
        }
        int percent = 1 + (int) (written * 96 / limit);
        long now = System.nanoTime();
        if (percent > lastPercent || now - lastUpdate >= TimeUnit.SECONDS.toNanos(2)) {
            lastUpdate = now;
            lastPercent = percent;
            sampleHeap();
            progress.update(percent, written);
        }
    }

    private void sampleHeap() {
        var runtime = Runtime.getRuntime();
        sampledJvmHeapMax = Math.max(sampledJvmHeapMax, runtime.totalMemory() - runtime.freeMemory());
    }

    // Only the POI template is in memory. Row data, merge ranges and watermark anchors are streamed.
    private void finishParts(DeferredSXSSFWorkbook book, StreamingSheetParts parts, Path target,
                             StreamingWatermark marks, StreamingMerges merges) throws IOException {
        var template = new ByteArrayOutputStream();
        book.getXSSFWorkbook().write(template);
        try (var zip = new ZipInputStream(new ByteArrayInputStream(template.toByteArray()));
             var out = new ZipArchiveOutputStream(target)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                check();
                String name = entry.getName();
                if (parts.contains(name)) {
                    parts.writeSheet(out, name, zip.readAllBytes(), output -> {
                        long before = System.nanoTime();
                        merges.write(name, output, this::check);
                        mergeNanos += System.nanoTime() - before;
                    });
                } else {
                    out.putArchiveEntry(new ZipArchiveEntry(name));
                    if (marks != null && marks.contains(name)) {
                        long before = System.nanoTime();
                        marks.writeDrawing(out, name, this::check);
                        watermarkNanos += System.nanoTime() - before;
                    } else {
                        zip.transferTo(out);
                    }
                    out.closeArchiveEntry();
                }
            }
            if (!parts.complete() || (marks != null && !marks.complete())) {
                throw new IOException("Incomplete Excel workbook");
            }
        }
    }

    private int sheets(long total) {
        return Math.toIntExact(Math.max(1, (total + sheetLimit - 1) / sheetLimit));
    }

    private String[] nextRow(JdbcExport.Cursor cursor, long limit, int fieldCount) throws IOException {
        long before = System.nanoTime();
        String[] row;
        try {
            row = cursor.next();
        } catch (Exception failure) {
            throw new IOException("Failed to read Excel export row", failure);
        }
        readNanos += System.nanoTime() - before;
        if (row != null) {
            if (written >= limit) {
                throw new IOException("Excel export exceeded its row limit");
            }
            if (row.length < fieldCount) {
                throw new IOException("Missing Excel export columns");
            }
        }
        return row;
    }

    private void writeRows(DeferredSXSSFWorkbook book, StreamingSheetParts parts, JdbcExport.Cursor cursor,
                           long limit, Projection projection, StreamingWatermark marks, StreamingMerges merges) throws IOException {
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
        int fieldCount = projection.fields().size();
        // One row of lookahead: an empty result gets a header, an exact multiple no extra sheet.
        String[] next = nextRow(cursor, limit, fieldCount);
        do {
            check();
            var sheet = book.createSheet("数据" + (book.getNumberOfSheets() + 1));
            var template = book.getXSSFWorkbook().getSheetAt(book.getNumberOfSheets() - 1);
            for (int j = 0; j < columns.size(); j++) {
                sheet.setColumnWidth(j, 255 * 20);
            }
            long offset = written;
            String[] first = next;
            String entry = template.getPackagePart().getPartName().getName().substring(1);
            sheet.setRowGenerator(output -> {
                var titles = output.createRow(0);
                for (int j = 0; j < columns.size(); j++) {
                    Cell cell = titles.createCell(j);
                    cell.setCellValue(text(columns.get(j).title()));
                    cell.setCellStyle(header);
                }
                String[] visible = new String[columns.size()];
                try (var groups = merges.sheet(entry, mergeColumns)) {
                    String[] values = first;
                    for (int r = 1; values != null; r++) {
                        if ((written & 127) == 0) {
                            check();
                        }
                        long fetched = System.nanoTime();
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
                        written++;
                        reportRows(limit);
                        if (r == sheetLimit) {
                            break;
                        }
                        values = nextRow(cursor, limit, fieldCount);
                    }
                }
            });
            parts.collect(entry, sheet);
            int rows = Math.toIntExact(written - offset);
            template.setDimensionOverride(new CellRangeAddress(0, rows, 0, columns.size() - 1));
            if (marks != null) {
                long before = System.nanoTime();
                marks.prepare(template, rows, columns.size());
                watermarkNanos += System.nanoTime() - before;
            }
            next = rows == sheetLimit ? nextRow(cursor, limit, fieldCount) : null;
        } while (next != null);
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
                    projection.zeroFields().contains(name), numeric, !projection.chart() && numeric && !integer,
                    unit, formatter, styles, general));
        }
        return result;
    }

    private static String text(String value) {
        return value != null && value.contains("_x") ? EXCEL_ESCAPE.matcher(value).replaceAll("_x005F_") : value;
    }

    private record Column(int index, String title, ColumnPermissionItem mask, boolean zero, boolean numeric, boolean datasetFloat,
                          BigDecimal unit, FormatterCfgDTO formatter, CellStyle[] styles, CellStyle general) {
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
                            && (number.signum() == 0 || Math.abs(converted) >= Double.MIN_NORMAL)) {
                        cell.setCellValue(converted);
                        cell.setCellStyle(styles[Math.min(scale, styles.length - 1)]);
                        return;
                    }
                    if (formatter != null) {
                        value = ExcelExportContentService.preciseDetailText(number, formatter);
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

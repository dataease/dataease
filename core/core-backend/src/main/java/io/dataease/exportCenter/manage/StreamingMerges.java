package io.dataease.exportCenter.manage;

import org.apache.poi.ss.util.CellReference;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** Same prefix grouping as ExcelExportContentService, with only the current run per visible column in memory. */
final class StreamingMerges implements AutoCloseable {
    private final Path directory;
    private final Map<String, Path> parts = new HashMap<>();

    StreamingMerges(Path directory) {
        this.directory = directory;
    }

    Sheet sheet(String entry, int columns) {
        return new Sheet(entry, columns);
    }

    final class Sheet implements AutoCloseable {
        private final String entry;
        private final String[] previous;
        private final int[] start;
        private BufferedWriter ranges;
        private int lastRow;
        private boolean changed;

        Sheet(String entry, int columns) {
            this.entry = entry;
            previous = new String[columns];
            start = new int[columns];
        }

        void visit(int row, int column, String value) throws IOException {
            if (column >= previous.length) {
                return;
            }
            lastRow = row;
            String current = Objects.toString(value, "");
            changed = (column > 0 && changed) || !current.equals(previous[column]);
            if (changed) {
                finish(column, row - 1);
                start[column] = row;
                previous[column] = current;
            }
        }

        private void finish(int column, int end) throws IOException {
            if (start[column] == 0 || end <= start[column]) {
                return;
            }
            if (ranges == null) {
                var file = Files.createTempFile(directory, ".merges-", ".part");
                parts.put(entry, file);
                ranges = Files.newBufferedWriter(file, StandardCharsets.UTF_8);
            }
            String letter = CellReference.convertNumToColString(column);
            ranges.write("<mergeCell ref=\"" + letter + start[column] + ":" + letter + end + "\"/>");
        }

        @Override
        public void close() throws IOException {
            try {
                for (int i = 0; i < start.length; i++) {
                    finish(i, lastRow);
                }
            } finally {
                if (ranges != null) {
                    ranges.close();
                }
            }
        }
    }

    void write(String entry, OutputStream output, Runnable check) throws IOException {
        if (!parts.containsKey(entry)) {
            return;
        }
        output.write("<mergeCells>".getBytes(StandardCharsets.UTF_8));
        try (var ranges = Files.newInputStream(parts.get(entry))) {
            byte[] chunk = new byte[65536];
            int size;
            while ((size = ranges.read(chunk)) != -1) {
                check.run();
                output.write(chunk, 0, size);
            }
        }
        output.write("</mergeCells>".getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public void close() throws IOException {
        for (Path file : parts.values()) {
            Files.deleteIfExists(file);
        }
    }
}

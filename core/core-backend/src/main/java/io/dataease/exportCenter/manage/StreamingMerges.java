package io.dataease.exportCenter.manage;

import org.apache.poi.ss.util.CellReference;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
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

    boolean isEmpty() {
        return parts.isEmpty();
    }

    boolean contains(String entry) {
        return parts.containsKey(entry);
    }

    // These generated worksheets contain only page margins and an optional drawing after sheetData.
    // Keep a bounded tail and fail closed if POI ever changes the template structure.
    void insert(String entry, InputStream input, long length, OutputStream output, Runnable check) throws IOException {
        byte[] buffer = new byte[65536];
        long remaining = length;
        while (remaining > buffer.length) {
            check.run();
            int bytes = (int) Math.min(buffer.length, remaining - buffer.length);
            if (input.readNBytes(buffer, 0, bytes) != bytes) {
                throw new IOException("Incomplete Excel worksheet");
            }
            output.write(buffer, 0, bytes);
            remaining -= bytes;
        }
        int n = input.readNBytes(buffer, 0, (int) remaining);
        String tag = "</sheetData>";
        int offset = new String(buffer, 0, n, StandardCharsets.ISO_8859_1).lastIndexOf(tag);
        if (n != remaining || offset < 0) {
            throw new IOException("Invalid Excel worksheet footer");
        }
        offset += tag.length();
        output.write(buffer, 0, offset);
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
        output.write(buffer, offset, n - offset);
    }

    @Override
    public void close() throws IOException {
        for (Path file : parts.values()) {
            Files.deleteIfExists(file);
        }
    }
}

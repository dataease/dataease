package io.dataease.exportCenter.manage;

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;
import org.apache.poi.xssf.streaming.DeferredSXSSFSheet;

import java.io.BufferedOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SequenceInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.CheckedOutputStream;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.ZipEntry;

/**
 * POI needs the final row count for dimensions and print areas. Spool each sheet's compressed
 * rows once, then join them to the small POI template and merge ranges without inflating the rows.
 */
final class StreamingSheetParts implements AutoCloseable {
    private final Path directory;
    private final Runnable check;
    private final Map<String, Block> rows = new HashMap<>();
    private final Set<Path> temporary = new LinkedHashSet<>();

    StreamingSheetParts(Path directory, Runnable check) {
        this.directory = directory;
        this.check = check;
    }

    @FunctionalInterface
    interface Writer {
        void write(OutputStream output) throws IOException;
    }

    private record Block(Path path, long size, long compressed, long crc) {
    }

    void collect(String name, DeferredSXSSFSheet sheet) throws IOException {
        try {
            rows.put(name, compress(false, sheet::writeRows));
        } finally {
            sheet.setRowGenerator(null);
        }
    }

    boolean contains(String name) {
        return rows.containsKey(name);
    }

    boolean complete() {
        return rows.isEmpty();
    }

    private Block compress(boolean last, Writer writer) throws IOException {
        Path file = Files.createTempFile(directory, ".deflated-", ".part");
        temporary.add(file);
        var crc = new CRC32();
        var deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try (var out = new BufferedOutputStream(Files.newOutputStream(file), 1 << 20)) {
            var stream = new DeflaterOutputStream(out, deflater, 65536, true);
            // POI retains the row writer until workbook close and may flush it again.
            // Detach this sheet's buffers as soon as the generator has finished.
            try (var sink = new CheckedOutputStream(stream, crc) {
                @Override
                public void close() {
                    this.out = OutputStream.nullOutputStream();
                }
            }) {
                writer.write(sink);
            }
            if (last) {
                stream.finish();
            } else {
                // SYNC_FLUSH ends on a byte boundary, ready for the next independent block.
                stream.flush();
            }
            return new Block(file, deflater.getBytesRead(), deflater.getBytesWritten(), crc.getValue());
        } finally {
            deflater.end();
        }
    }

    void writeSheet(ZipArchiveOutputStream out, String name, byte[] template, Writer merges) throws IOException {
        String xml = new String(template, StandardCharsets.UTF_8);
        String placeholder = xml.contains("<sheetData/>") ? "<sheetData/>" : "<sheetData></sheetData>";
        int offset = xml.indexOf(placeholder);
        if (offset < 0 || offset != xml.lastIndexOf(placeholder)) {
            throw new IOException("Unexpected Excel sheet template");
        }
        Block head = compress(false, output ->
                output.write((xml.substring(0, offset) + "<sheetData>\n").getBytes(StandardCharsets.UTF_8)));
        Block body = rows.remove(name);
        Block tail = compress(true, output -> {
            output.write("</sheetData>".getBytes(StandardCharsets.UTF_8));
            merges.write(output);
            output.write(xml.substring(offset + placeholder.length()).getBytes(StandardCharsets.UTF_8));
        });
        var entry = new ZipArchiveEntry(name);
        entry.setMethod(ZipEntry.DEFLATED);
        entry.setSize(head.size + body.size + tail.size);
        entry.setCompressedSize(head.compressed + body.compressed + tail.compressed);
        entry.setCrc(combine(combine(head.crc, body), tail));
        try (InputStream first = Files.newInputStream(head.path);
             InputStream data = Files.newInputStream(body.path);
             InputStream last = Files.newInputStream(tail.path);
             var input = new SequenceInputStream(Collections.enumeration(List.of(first, data, last)))) {
            out.addRawArchiveEntry(entry, new FilterInputStream(input) {
                private int reads;

                @Override
                public int read(byte[] buffer, int start, int length) throws IOException {
                    if ((reads++ & 127) == 0) {
                        check.run();
                    }
                    return super.read(buffer, start, length);
                }
            });
        }
        for (var block : List.of(head, body, tail)) {
            Files.delete(block.path);
            temporary.remove(block.path);
        }
    }

    // ZIP stores the CRC-32 of the entire uncompressed entry. Advance the prefix CRC by
    // the suffix length using the reflected ZIP polynomial, then fold in the suffix CRC.
    private static long combine(long prefix, Block suffix) {
        int[] shift = new int[32];
        for (int i = 0; i < shift.length; i++) {
            int value = 1 << i;
            for (int bit = 0; bit < 8; bit++) {
                value = (value >>> 1) ^ ((value & 1) == 0 ? 0 : 0xedb88320);
            }
            shift[i] = value;
        }
        int crc = (int) prefix;
        for (long bytes = suffix.size; bytes > 0; bytes >>>= 1) {
            if ((bytes & 1) != 0) {
                crc = apply(shift, crc);
            }
            int[] square = new int[32];
            for (int i = 0; i < shift.length; i++) {
                square[i] = apply(shift, shift[i]);
            }
            shift = square;
        }
        return Integer.toUnsignedLong(crc) ^ suffix.crc;
    }

    private static int apply(int[] shift, int value) {
        int result = 0;
        while (value != 0) {
            result ^= shift[Integer.numberOfTrailingZeros(value)];
            value &= value - 1;
        }
        return result;
    }

    @Override
    public void close() throws IOException {
        IOException failure = null;
        for (Path file : temporary) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException error) {
                if (failure == null) {
                    failure = error;
                } else {
                    failure.addSuppressed(error);
                }
            }
        }
        if (failure != null) {
            throw failure;
        }
    }
}

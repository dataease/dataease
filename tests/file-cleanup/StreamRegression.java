import io.dataease.utils.FileUtils;
import io.dataease.utils.LogUtil;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

import static org.mockito.Mockito.*;

public class StreamRegression {
    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory("file-stream-");
        try {
            checkJson(root.resolve("sample.json"));
            Path source = Files.createDirectory(root.resolve("source"));
            Path target = Files.createDirectory(root.resolve("target"));
            Path file = Files.write(source.resolve("data"), new byte[2048]);
            Path dest = target.resolve("data");
            checkFailures(source, target, dest);
            Files.createDirectories(source.resolve("nested/empty"));
            Files.writeString(source.resolve("nested/text"), "中文");
            Files.writeString(dest, "old");
            FileUtils.copyFolder(source.toString(), target.toString());
            check(Files.mismatch(file, dest) == -1, "binary overwrite");
            check(Files.isDirectory(target.resolve("nested/empty")), "empty directory");
            check(Files.readString(target.resolve("nested/text")).equals("中文"), "recursive copy");
            System.out.println("PASS FileUtils JSON and folder copy including failure cleanup");
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static void checkJson(Path path) throws Exception {
        for (String value : new String[]{"", "{\r\n  \"name\": \"中文\"\r\n}\n"}) {
            Files.writeString(path, value);
            check(value.equals(FileUtils.readJson(path.toFile())), "UTF-8 content");
        }
        IOException failure = new IOException("read interrupted");
        try (var log = mockStatic(LogUtil.class);
             var readers = mockConstruction(FileReader.class, (reader, context) ->
                     when(reader.read()).thenReturn(123).thenThrow(failure))) {
            check(FileUtils.readJson(path.toFile()) == null, "read failure");
            check(readers.constructed().size() == 1, "expected exactly one FileReader");
            log.verify(() -> LogUtil.error(failure));
            verify(readers.constructed().getFirst()).close();
        }
    }

    private static void checkFailures(Path source, Path target, Path dest) throws Exception {
        Files.createDirectory(dest);
        try (var inputs = mockConstruction(BufferedInputStream.class, (in, context) ->
                closeUnderlying(in, context.arguments().getFirst()))) {
            try {
                FileUtils.copyFolder(source.toString(), target.toString());
                throw new AssertionError("expected target open failure");
            } catch (FileNotFoundException expected) {
                verify(inputs.constructed().getFirst()).close();
            }
        }
        Files.delete(dest);
        IOException failure = new IOException("write interrupted");
        try (var inputs = mockConstruction(BufferedInputStream.class, (in, context) -> {
                 closeUnderlying(in, context.arguments().getFirst());
                 when(in.read(any(byte[].class))).thenReturn(1, 1, -1);
             });
             var outputs = mockConstruction(BufferedOutputStream.class, (out, context) -> {
                 closeUnderlying(out, context.arguments().getFirst());
                 doNothing().doThrow(failure).when(out).write(any(byte[].class), anyInt(), anyInt());
             })) {
            try {
                FileUtils.copyFolder(source.toString(), target.toString());
                throw new AssertionError("expected write failure");
            } catch (IOException e) {
                check(e == failure, "original write error");
                verify(outputs.constructed().getFirst()).close();
                verify(inputs.constructed().getFirst()).close();
            }
        }
    }

    private static void closeUnderlying(Closeable wrapper, Object stream) throws IOException {
        doAnswer(call -> {
            ((Closeable) stream).close();
            return null;
        }).when(wrapper).close();
    }

    private static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
    }
}

import io.dataease.font.dao.auto.entity.CoreFont;
import io.dataease.font.dao.auto.mapper.CoreFontRepository;
import io.dataease.font.manage.FontManage;
import io.dataease.font.manage.FontSettingsManage;
import io.dataease.utils.FileUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static org.mockito.Mockito.*;

public class CleanupRegression {
    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    private static void set(Object target, String name, Object value) throws Exception {
        var field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static void fonts(Path root) throws Exception {
        var manager = new FontManage();
        var settings = mock(FontSettingsManage.class);
        var repository = mock(CoreFontRepository.class);
        set(manager, "path", root.toString());
        set(manager, "fontSettingsManage", settings);
        set(manager, "coreFontRepository", repository);
        var font = new CoreFont();
        font.setFileTransName("font.ttf");
        when(repository.findById(1L)).thenReturn(Optional.of(font));
        Path file = Files.createFile(root.resolve("font.ttf"));
        doThrow(new SecurityException()).doNothing().when(settings).checkMenuPermission();
        try {
            manager.delete(1L);
            throw new AssertionError("permission");
        } catch (SecurityException expected) {
            verify(repository, never()).deleteById(1L);
            check(Files.exists(file), "denied font retained");
        }
        manager.delete(1L);
        verify(repository).deleteById(1L);
        check(Files.notExists(file), "font removed");
        for (String name : List.of(".", "nested", "link", "nested/keep.ttf")) {
            font.setFileTransName(name);
            manager.delete(1L);
        }
        verify(repository, times(5)).deleteById(1L);
        check(Files.exists(root.resolve("nested/keep.ttf")) && Files.isSymbolicLink(root.resolve("link")), "protected font paths");
    }

    @SuppressWarnings("deprecation")
    public static void main(String[] args) throws Exception {
        Path work = Files.createTempDirectory("cleanup-test-").toRealPath();
        try {
            Path root = Files.createDirectory(work.resolve("files"));
            String directory = root.toString();
            Path nested = Files.createDirectory(root.resolve("nested"));
            Path keep = Files.createFile(nested.resolve("keep.ttf"));
            Path other = Files.createDirectory(work.resolve("files-other"));
            Path outside = Files.createFile(other.resolve("keep.ttf"));
            Path link = Files.createSymbolicLink(root.resolve("link"), outside);
            Path alias = Files.createSymbolicLink(work.resolve("alias"), other);
            Path empty = Files.createDirectory(root.resolve("empty"));
            for (String name : List.of("", " ", ".", "..", "empty", "nested", "nested/keep.ttf", "nested\\keep.ttf",
                    "../files-other/keep.ttf", outside.toString(), "link", "missing", "a\0b")) {
                FileUtils.deleteRegularFile(directory, name);
            }
            FileUtils.deleteRegularFile(alias.toString(), "keep.ttf");
            FileUtils.deleteRegularFile("bad\0path", "keep.ttf");
            FileUtils.deleteRegularFile(directory, null);
            Path ambiguous = Files.createSymbolicLink(root.resolve("alias"), other);
            Path local = Files.createFile(root.resolve("keep.ttf"));
            FileUtils.deleteRegularFile(ambiguous.resolve("..").toString(), "keep.ttf");
            check(Files.exists(local), "ambiguous directory rejected");
            Path locked = Files.createDirectory(root.resolve("locked"));
            Path protectedFile = Files.createFile(locked.resolve("keep.csv"));
            var permissions = Files.getPosixFilePermissions(locked);
            try {
                Files.setPosixFilePermissions(locked, java.nio.file.attribute.PosixFilePermissions.fromString("r-x------"));
                if (!Files.isWritable(locked)) {
                    FileUtils.deleteRegularFile(locked.toString(), "keep.csv");
                    check(Files.exists(protectedFile), "permission error is non-fatal");
                }
            } finally {
                Files.setPosixFilePermissions(locked, permissions);
            }
            check(Files.exists(keep) && Files.exists(empty) && Files.isSymbolicLink(link) && Files.exists(outside), "directory boundary");
            Path ordinary = Files.createFile(root.resolve("file 1.csv"));
            FileUtils.deleteRegularFile(directory, "file 1.csv");
            FileUtils.deleteRegularFile(directory, "file 1.csv");
            check(Files.notExists(ordinary), "normal and repeated cleanup");
            fonts(root);
            FileUtils.deleteFile(alias.toString());
            FileUtils.deleteFile(alias.resolve("keep.ttf").toString());
            check(Files.isSymbolicLink(alias) && Files.exists(outside), "legacy link protection");
            FileUtils.deleteFile(nested.resolve(".").resolve("keep.ttf").toString());
            check(Files.notExists(keep), "legacy single file");
            Files.createSymbolicLink(nested.resolve("child"), other);
            FileUtils.deleteFile(directory);
            check(Files.notExists(root) && Files.exists(outside), "legacy post-order without following links");
            System.out.println("PASS file boundaries, font permission and cleanup, legacy compatibility");
        } finally {
            try (var files = Files.walk(work)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }
}

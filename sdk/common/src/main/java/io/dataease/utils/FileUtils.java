package io.dataease.utils;
import io.dataease.utils.LogUtil;

import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import org.apache.commons.lang3.StringUtils;
import org.springframework.lang.NonNull;
import org.springframework.util.Assert;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SecureDirectoryStream;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributeView;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class FileUtils {

    public static void validateUploadFilename(String filename) {
        if (StringUtils.isBlank(filename)
                || filename.indexOf('/') >= 0
                || filename.indexOf('\\') >= 0
                || filename.contains("..")
                || filename.indexOf('\0') >= 0
                || containsControlCharacter(filename)) {
            DEException.throwException(Translator.get("i18n_invalid_file_name"));
        }
    }

    private static boolean containsControlCharacter(String filename) {
        for (int i = 0; i < filename.length(); i++) {
            if (Character.isISOControl(filename.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    public static void createIfAbsent(@NonNull Path path) throws IOException {
        Assert.notNull(path, "Path must not be null");

        if (Files.notExists(path)) {
            // Create directories
            Files.createDirectories(path);
            LogUtil.debug("Created directory: [{}]", path);
        }
    }


    /**
     * Java文件操作 获取不带扩展名的文件名
     */
    public static String getFileNameNoEx(String filename) {
        if ((filename != null) && (filename.length() > 0)) {
            int dot = filename.lastIndexOf('.');
            if ((dot > -1) && (dot < (filename.length()))) {
                return filename.substring(0, dot);
            }
        }
        return filename;
    }

    /**
     * 获取文件扩展名，不带 .
     */
    public static String getExtensionName(String filename) {
        if ((filename != null) && (filename.length() > 0)) {
            int dot = filename.lastIndexOf('.');
            if ((dot > -1) && (dot < (filename.length() - 1))) {
                return filename.substring(dot + 1);
            }
        }
        return filename;
    }

    public static void validateExist(String path) throws IOException {
        File dir = new File(path).getCanonicalFile();
        if (dir.exists()) return;
        dir.mkdirs();
    }

    /**
     * 将文件名解析成文件的上传路径
     */
    public static File upload(MultipartFile file, String filePath) {
        String originalFilename = file.getOriginalFilename();
        validateUploadFilename(originalFilename);
        String name = getFileNameNoEx(originalFilename);
        String suffix = getExtensionName(originalFilename);
        try {
            validateExist(filePath);
            String fileName = name + "." + suffix;
            File baseDir = new File(filePath).getCanonicalFile();
            // getCanonicalFile 可解析正确各种路径
            File dest = new File(baseDir, fileName).getCanonicalFile();

            if (!dest.toPath().startsWith(baseDir.toPath())) {
                DEException.throwException(Translator.get("i18n_invalid_file_name"));
            }

            // 文件写入：使用流式拷贝，避免大文件一次性载入堆内存
            try (InputStream in = file.getInputStream();
                 OutputStream out = new FileOutputStream(dest)) {
                in.transferTo(out);
            }
            return dest;
        } catch (DEException e) {
            throw e;
        } catch (Exception e) {
            LogUtil.error(e.getMessage(), e);
        }
        return null;
    }

    public static void copyFolder(String sourcePath, String targetPath) throws Exception {
        //源文件夹路径
        File sourceFile = new File(sourcePath);
        //目标文件夹路径
        File targetFile = new File(targetPath);

        if (!sourceFile.exists()) {
            throw new Exception("文件夹不存在");
        }
        if (!sourceFile.isDirectory()) {
            throw new Exception("源文件夹不是目录");
        }
        if (!targetFile.exists()) {
            targetFile.mkdirs();
        }
        if (!targetFile.isDirectory()) {
            throw new Exception("目标文件夹不是目录");
        }

        File[] files = sourceFile.listFiles();
        if (files == null || files.length == 0) {
            return;
        }

        for (File file : files) {
            //文件要移动的路径
            String movePath = targetFile + File.separator + file.getName();
            if (file.isDirectory()) {
                //如果是目录则递归调用
                copyFolder(file.getAbsolutePath(), movePath);
            } else {
                //如果是文件则复制文件
                BufferedInputStream in = new BufferedInputStream(new FileInputStream(file));
                BufferedOutputStream out = new BufferedOutputStream(new FileOutputStream(movePath));

                byte[] b = new byte[1024];
                int temp = 0;
                while ((temp = in.read(b)) != -1) {
                    out.write(b, 0, temp);
                }
                out.close();
                in.close();
            }
        }
    }


    public static String copy(File source, String targetDir) throws IOException {
        String name = source.getName();
        String destPath = null;
        if (targetDir.endsWith("/") || targetDir.endsWith("\\")) {
            destPath = targetDir + name;
        } else {
            destPath = targetDir + "/" + name;
        }
        File DestFile = new File(destPath);
        if (!DestFile.getParentFile().exists()) {
            DestFile.getParentFile().mkdirs();
        }
        copyFileUsingFileChannels(source, DestFile);
        return destPath;
    }

    private static void copyFileUsingFileChannels(File source, File dest) throws IOException {
        FileChannel inputChannel = null;
        FileChannel outputChannel = null;
        try {
            inputChannel = new FileInputStream(source).getChannel();
            outputChannel = new FileOutputStream(dest).getChannel();
            outputChannel.transferFrom(inputChannel, 0, inputChannel.size());
        } finally {
            inputChannel.close();
            outputChannel.close();
        }
    }

    public static String readJson(File file) {
        String str = null;
        try {
            FileReader fileReader = new FileReader(file);
            Reader reader = new InputStreamReader(new FileInputStream(file), "utf-8");
            int ch = 0;
            StringBuffer sb = new StringBuffer();
            while ((ch = reader.read()) != -1) {
                sb.append((char) ch);
            }
            fileReader.close();
            reader.close();
            str = sb.toString();
            return str;
        } catch (Exception e) {
            LogUtil.error(e);
            return null;
        }
    }

    /**
     * 仅清理受信业务目录下的单个普通文件。目录及其上级须由服务控制，不允许外部写入或替换。
     * 清理失败不覆盖调用方的业务异常。
     */
    public static void deleteRegularFile(String directory, String fileName) {
        if (StringUtils.isBlank(directory) || StringUtils.isBlank(fileName)
                || ".".equals(fileName) || "..".equals(fileName) || fileName.indexOf('/') >= 0
                || fileName.indexOf('\\') >= 0 || fileName.indexOf(':') >= 0 || containsControlCharacter(fileName)) {
            LogUtil.warn("Rejected invalid file cleanup name or directory");
            return;
        }
        try {
            Path configured = Path.of(directory).toAbsolutePath();
            Path root = configured.normalize();
            Path target = root.resolve(fileName).normalize();
            if (root.getParent() == null || !root.equals(target.getParent())
                    || !Files.readAttributes(root, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isDirectory()
                    || (!root.equals(configured) && !Files.isSameFile(configured, root))) {
                LogUtil.warn("Rejected file cleanup outside the configured directory");
                return;
            }
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(root)) {
                if (stream instanceof SecureDirectoryStream<Path> secure) {
                    Path name = target.getFileName();
                    BasicFileAttributeView view = secure.getFileAttributeView(name, BasicFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
                    if (view.readAttributes().isRegularFile()) {
                        secure.deleteFile(name);
                        return;
                    }
                } else if (Files.readAttributes(target, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS).isRegularFile()) {
                    Files.delete(target);
                    return;
                }
                LogUtil.warn("Rejected non-regular file during cleanup");
            }
        } catch (NoSuchFileException ignored) {
            // 已清理。
        } catch (IOException | RuntimeException e) {
            LogUtil.warn("File cleanup failed: {}", e.getClass().getSimpleName());
        }
    }

    /**
     * @deprecated 仅为调用方已确认可信的历史路径保留。单文件清理使用 {@link #deleteRegularFile(String, String)}。
     */
    @Deprecated(forRemoval = false)
    public static void deleteFile(String path) {
        if (StringUtils.isBlank(path)) return;
        try {
            Path input = Path.of(path);
            if (input.getFileName() == null || ".".equals(input.getFileName().toString())) return;
            for (Path part : input) {
                if ("..".equals(part.toString())) return;
            }
            Path target = input.toAbsolutePath().normalize();
            if (target.getParent() == null) return;
            for (Path parent = target.getParent(); parent != null; parent = parent.getParent()) {
                if (Files.isSymbolicLink(parent)) return;
            }
            if (Files.isSymbolicLink(target)) return;
            // 默认不跟随符号链接，目录内链接仅删除链接本身。
            Files.walkFileTree(target, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (!file.equals(target) || attrs.isRegularFile()) {
                        Files.deleteIfExists(file);
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException failure) throws IOException {
                    if (failure instanceof NoSuchFileException) return FileVisitResult.CONTINUE;
                    throw failure;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException failure) throws IOException {
                    if (failure != null) throw failure;
                    Files.deleteIfExists(dir);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (NoSuchFileException ignored) {
            // 已清理。
        } catch (IOException | RuntimeException e) {
            LogUtil.warn("Legacy file cleanup failed: {}", e.getClass().getSimpleName());
        }
    }

    public static boolean exist(String path) {
        File file = new File(path);
        return file.exists();
    }

    public static List<String> listFileNames(String path) {
        File file = new File(path);
        if (!file.exists()) {
            return null;
        } else {
            File[] files = file.listFiles();

            assert files != null;

            return Arrays.stream(files).map(File::getName).collect(Collectors.toList());
        }
    }

    public static String getSuffix(String fileName) {
        return fileName.substring(fileName.lastIndexOf(".") + 1);
    }

    public static String getPrefix(String fileName) {
        return fileName.substring(0, fileName.lastIndexOf("."));
    }

    public static byte[] readBytes(String path) {
        File file = new File(path);
        if (!file.exists() || !file.isFile()) {
            DEException.throwException("文件不存在");
        }

        byte[] bytes = null;

        try {
            FileInputStream fis = new FileInputStream(file);

            try {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();

                try {
                    byte[] buffer = new byte[4096];

                    while (true) {
                        int bytesRead;
                        if ((bytesRead = fis.read(buffer)) == -1) {
                            bytes = bos.toByteArray();
                            break;
                        }

                        bos.write(buffer, 0, bytesRead);
                    }
                } catch (Throwable var9) {
                    try {
                        bos.close();
                    } catch (Throwable var8) {
                        var9.addSuppressed(var8);
                    }

                    throw var9;
                }

                bos.close();
            } catch (Throwable var10) {
                try {
                    fis.close();
                } catch (Throwable var7) {
                    var10.addSuppressed(var7);
                }

                throw var10;
            }

            fis.close();
        } catch (Exception var11) {
            LogUtil.error(var11);
        }

        return bytes;
    }
}

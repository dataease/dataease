import io.dataease.datasource.provider.ExcelUtils;
import io.dataease.datasource.provider.SmbFileDownloader;
import io.dataease.api.ds.vo.RemoteExcelRequest;
import io.dataease.exception.*;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.dto.DatasourceRequest;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.util.concurrent.Executors;

/** Real loopback HTTP and the production remote Excel parser; all files are temporary. */
public class RemoteCleanupRegression {
    public static void main(String[] args) throws Exception {
        var messages = new io.dataease.i18n.DeReloadableResourceBundleMessageSource();
        messages.setBasename("classpath:i18n/core");
        new io.dataease.i18n.Translator().setMessageSource(messages);
        var model = io.dataease.utils.LocalModelUtils.class.getDeclaredField("modelValue");
        model.setAccessible(true); model.set(null, "standalone");
        Path directory = Files.createTempDirectory("excel-cleanup-");
        var path = ExcelUtils.class.getDeclaredField("path"); path.setAccessible(true);
        Object previous = path.get(null); path.set(null, directory.toString() + "/");
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            http.setExecutor(executor);
            http.createContext("/", exchange -> {
                try {
                    byte[] bytes = "name,value\nhello,1\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, bytes.length);
                    exchange.getResponseBody().write(bytes);
                } catch (Exception ignored) { }
                finally { exchange.close(); }
            });
            http.start();
            String base = "http://127.0.0.1:" + http.getAddress().getPort();
            RemoteExcelRequest request = new RemoteExcelRequest();
            request.setUrl(base + "/valid.csv"); request.setTransferTimeoutSeconds(10);
            var result = new ExcelUtils().parseRemoteExcel(request);
            if (result.getSheets().isEmpty() || result.getSheets().get(0).getFields().isEmpty()) throw new AssertionError("valid file failed");
            path.set(null, directory.toString()); // Desktop configuration may omit the trailing separator.
            request.setPersist(true);
            var snapshot = new ExcelUtils().parseRemoteExcel(request);
            Path saved = Path.of(snapshot.getPath());
            if (!directory.equals(saved.getParent()) || !Files.isRegularFile(saved)
                    || !snapshot.getSheets().getFirst().getPath().equals(saved.toString())) throw new AssertionError("snapshot path");
            var source = new DatasourceDTO();
            source.setType("ExcelRemote");
            source.setConfiguration(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(
                    java.util.Map.of("url", request.getUrl(), "sheets", snapshot.getSheets())));
            var query = new DatasourceRequest();
            query.setDatasource(source);
            query.setTable(snapshot.getSheets().getFirst().getDeTableName());
            if (!"Success".equals(ExcelUtils.checkStatus(query))) throw new AssertionError("check status");
            if (!"hello".equals(new ExcelUtils().fetchDataList(query).getFirst()[0])) throw new AssertionError("remote rows");
            var rows = new java.util.ArrayList<String[]>();
            new ExcelUtils().consumeDataByBatch(query, 2, 1, rows::addAll);
            if (rows.size() != 1 || !"hello".equals(rows.getFirst()[0])) throw new AssertionError("remote batch");
            var failureMarker = new IllegalStateException("consumer");
            try {
                new ExcelUtils().consumeDataByBatch(query, 2, 1, batch -> { throw failureMarker; });
                throw new AssertionError("consumer exception lost");
            } catch (IllegalStateException expected) {
                if (expected != failureMarker) throw expected;
            }
            Files.delete(saved);
            request.setPersist(false);
            request.setUrl(base + "/invalid.xlsx");
            try {
                new ExcelUtils().parseRemoteExcel(request);
                throw new AssertionError("invalid workbook accepted");
            } catch (DEException expected) {
                if (expected.getCategory() != ErrorCategory.VALIDATION) throw expected;
            }
            checkTransfers(directory);
            try (var files = Files.list(directory)) {
                if (files.findAny().isPresent()) throw new AssertionError("temporary files retained");
            }
            System.out.println("PASS remote snapshots, CSV fetch, batches, validation, FTP and SMB cleanup");
        } finally {
            http.stop(0);
            path.set(null, previous);
            try (var files = Files.list(directory)) {
                for (Path file : files.toList()) Files.deleteIfExists(file);
            }
            Files.deleteIfExists(directory);
        }
    }

    // Run in a separate JVM. Only the HTTP server uses a socket.
    private static void checkTransfers(Path directory) throws Exception {
        byte[] csv = "name,value\nhello,1\n".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        java.net.URL.setURLStreamHandlerFactory(protocol -> !"ftp".equals(protocol) ? null : new java.net.URLStreamHandler() {
            @Override protected java.net.URLConnection openConnection(java.net.URL url) {
                return new java.net.URLConnection(url) {
                    public void connect() {}
                    public java.io.InputStream getInputStream() {
                        if (url.getPath().equals("/test.csv")) return new java.io.ByteArrayInputStream(csv);
                        return new java.io.InputStream() {
                            public int read() throws java.io.IOException { throw new java.io.IOException("interrupted transfer"); }
                        };
                    }
                };
            }
        });
        var request = new RemoteExcelRequest();
        request.setUrl("ftp://fixture.invalid/test.csv");
        var ftp = new ExcelUtils().parseRemoteExcel(request);
        if (!directory.equals(Path.of(ftp.getPath()).getParent())) throw new AssertionError("FTP directory");
        request.setUrl("ftp://fixture.invalid/failed.csv");
        try {
            ExcelUtils.downLoadFromFtp(request);
            throw new AssertionError("interrupted FTP accepted");
        } catch (DEException expected) {
            try (var files = Files.list(directory)) {
                if (files.findAny().isPresent()) throw new AssertionError("partial FTP file retained");
            }
        }
        request.setUrl("smb://fixture.invalid/share/test.csv");
        Path smb = Files.write(directory.resolve("smb-test.csv"), csv);
        try (var downloader = org.mockito.Mockito.mockStatic(SmbFileDownloader.class)) {
            downloader.when(() -> SmbFileDownloader.download(request, directory))
                    .thenReturn(java.util.Map.of("fileName", "test.csv", "tranName", smb.getFileName().toString()));
            new ExcelUtils().parseRemoteExcel(request);
        }
        if (Files.exists(smb)) throw new AssertionError("SMB file retained");
    }
}

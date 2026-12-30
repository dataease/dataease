package io.dataease.exception;

import java.net.SocketTimeoutException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.NoRouteToHostException;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Classify causes, never translated text. Unknown/local failures remain internal errors. */
public final class RemoteFileErrors {
    private RemoteFileErrors() { }

    public static DEException classify(Throwable failure) {
        for (Throwable cause : causes(failure)) {
            if (cause instanceof DEException de && de.getCategory() != null) return de;
            if (cause instanceof SocketTimeoutException || cause instanceof java.util.concurrent.TimeoutException
                    || cause instanceof org.apache.http.conn.ConnectTimeoutException) {
                return DEException.of(ErrorCategory.UPSTREAM_TIMEOUT, "i18n_error_remote_timeout").causedBy(failure);
            }
            if (cause instanceof ConnectException || cause instanceof UnknownHostException
                    || cause instanceof NoRouteToHostException || cause instanceof javax.net.ssl.SSLException
                    || cause instanceof org.apache.http.NoHttpResponseException
                    || cause instanceof org.apache.http.client.HttpResponseException) {
                return DEException.of(ErrorCategory.UPSTREAM, "i18n_error_remote_failed").causedBy(failure);
            }
            if (cause instanceof IllegalArgumentException || cause instanceof io.dataease.utils.RemoteTransfer.LimitExceededException) {
                return DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter").causedBy(failure);
            }
        }
        return DEException.of(ErrorCategory.INTERNAL, "i18n_error_internal").causedBy(failure);
    }

    public static DEException parse(Throwable failure) {
        for (Throwable cause : causes(failure)) {
            if (cause instanceof DEException de) {
                if (de.getCategory() != null) return de;
                // parseExcel 使用 DEException.throwException(message) 抛出的业务校验错误
                // category 为空，但 msg 是可直接展示的解析失败原因，需透传而不是包装成内部错误。
                DEException exception = new DEException(de.getCode(), de.getMsg());
                exception.setCategory(ErrorCategory.VALIDATION);
                return exception.causedBy(failure);
            }
            // 加密工作簿是明确的用户文件问题，透传为可读的校验错误。
            if ("org.apache.poi.EncryptedDocumentException".equals(cause.getClass().getName())) {
                return DEException.of(ErrorCategory.VALIDATION, "i18n_excel_file_encrypted").causedBy(failure);
            }
            // Excel 解析器对无有效工作表的文件抛出 IllegalStateException，归为文件格式错误并保留原始信息。
            if (cause instanceof IllegalStateException && cause.getMessage() != null
                    && cause.getMessage().contains("invalid workbook or no sheet found")) {
                String base = io.dataease.i18n.Translator.get("i18n_error_file_invalid");
                if (base.endsWith("。") || base.endsWith(".")) {
                    base = base.substring(0, base.length() - 1);
                }
                String message = base + ": " + cause.getMessage();
                DEException exception = new DEException(ErrorCategory.VALIDATION.code(), message);
                exception.setCategory(ErrorCategory.VALIDATION);
                exception.setMessageKey("i18n_error_file_invalid");
                exception.setArgs(new Object[0]);
                return exception.causedBy(failure);
            }
            // Explicit file-format failures only; missing classes and program bugs are internal failures.
            if (cause.getClass().getName().equals("org.apache.poi.UnsupportedFileFormatException")
                    || cause.getClass().getName().equals("org.apache.poi.poifs.filesystem.OfficeXmlFileException")
                    || cause instanceof java.util.zip.ZipException
                    || cause instanceof io.dataease.utils.RemoteTransfer.LimitExceededException) {
                return DEException.of(ErrorCategory.VALIDATION, "i18n_error_file_invalid").causedBy(failure);
            }
        }
        String message = failure.getMessage();
        if (message != null && !message.isBlank()) {
            DEException exception = new DEException(ErrorCategory.VALIDATION.code(), message);
            exception.setCategory(ErrorCategory.VALIDATION);
            return exception.causedBy(failure);
        }
        return DEException.of(ErrorCategory.INTERNAL, "i18n_error_internal").causedBy(failure);
    }

    private static java.util.List<Throwable> causes(Throwable failure) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        java.util.List<Throwable> result = new java.util.ArrayList<>();
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause()) result.add(cause);
        return result;
    }
}

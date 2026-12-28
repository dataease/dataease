package io.dataease.extensions.datasource.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * sql操作工具类
 *
 * @author fit2cloud
 */
public class SqlUtil {

    /**
     * 定义一个正则表达式模式，匹配SQL语句的分界符（例如分号）
     */
    private static final Pattern STATEMENT_SEPARATOR = Pattern.compile(";(?=([^']*'[^']*')*[^']*$)(?=([^\"]*\"[^\"]*\")*[^\"]*$)");

    /**
     * 定义一个正则表达式模式，匹配查询语句，包括SELECT和WITH语句
     */
    private static final Pattern SELECT_PATTERN = Pattern.compile("(?i)^\\s*(SELECT|WITH)\\b.*$");

    /**
     * 检查SQL语句列表是否只包含SELECT操作
     */
    public static void checkSql(String sql) throws Exception {
        // 分割SQL语句
        List<String> statements = new ArrayList<>();
        for (String statement : STATEMENT_SEPARATOR.split(sql.replaceAll("\r\n", " ")
                .replaceAll("\n", " "))) {
            statements.add(statement.trim());
        }
        // 检查每个SQL语句
        for (String statement : statements) {
            if (!statement.isEmpty()) {
                // 检查是否为查询语句
                if (!SELECT_PATTERN.matcher(statement).matches()) {
                    // 如果不是查询语句，抛出异常
                    throw new Exception(statement);
                }
            }
        }
    }

    /**
     * 转换值,将值中的双引号转义
     * @param value
     * @return
     */
    public static String transValue(String value) {
        return value.replaceAll("\"", "\\\\\"");
    }

    /**
     * 移除SQL注释
     * 单行的 -- 注释 或者 # 注释
     * 多行的 /* 注释
     * 保留单引号或双引号中的内容
     * @param sql
     * @return
     */
    public static String removeSqlComments(String sql) {
        return removeSqlComments(sql, false);
    }

    /**
     * MySQL 允许反引号引用标识符，引用外的 # 即使紧接文字也表示行注释
     *
     * @param mysql 是否使用 MySQL 的标识符和注释规则
     */
    public static String removeSqlComments(String sql, boolean mysql) {
        if (sql == null || sql.isEmpty()) {
            return sql;
        }

        // 识别和处理SQL注释
        StringBuilder result = new StringBuilder();
        char quote = '\0';
        boolean inSingleLineComment = false;
        boolean inMultiLineComment = false;

        for (int i = 0; i < sql.length(); i++) {
            char c = sql.charAt(i);
            char next = (i < sql.length() - 1) ? sql.charAt(i + 1) : '\0';

            // 只有匹配的引号才能结束引用，连续两个相同引号之间不会识别注释
            if (!inSingleLineComment && !inMultiLineComment) {
                if (quote == '\0' && (c == '\'' || c == '"' || (mysql && c == '`'))) {
                    quote = c;
                } else if (quote != '\0' && c == quote) {
                    quote = '\0';
                }
            }

            // 处理注释
            if (quote == '\0') {
                // MySQL 将末尾的 -- 或后接 ASCII 空格、控制字符的 -- 视为注释，保留 amount--2 等表达式
                if (!inMultiLineComment && c == '-' && next == '-') {
                    char after = i + 2 < sql.length() ? sql.charAt(i + 2) : ' ';
                    if (!mysql || (after > '\0' && after <= ' ') || after == '\u007f') {
                        inSingleLineComment = true;
                        i++; // 跳过下一个字符
                        continue;
                    }
                }

                // 处理单行注释 #
                if (!inMultiLineComment && !inSingleLineComment && c == '#') {
                    // 其他方言保留 C## 等标识符
                    boolean isIdentifier = (i > 0 && Character.isJavaIdentifierPart(sql.charAt(i - 1)))
                            || (i < sql.length() - 1 && Character.isJavaIdentifierPart(sql.charAt(i + 1)));
                    if (mysql || !isIdentifier) {
                        inSingleLineComment = true;
                        continue;
                    }
                }

                // 处理多行注释 /*
                if (!inSingleLineComment && c == '/' && next == '*') {
                    // 去掉块注释后，避免将 amount--/*x*/ 2 或 amount-/*x*/- 2 拼成 MySQL 行注释
                    if (mysql && !inMultiLineComment && i > 0 && sql.charAt(i - 1) == '-') {
                        int start = i - 1;
                        while (start > 0 && sql.charAt(start - 1) == '-') {
                            start--;
                        }
                        result.setLength(result.length() - (i - start));
                        result.repeat("- ", i - start);
                    }
                    inMultiLineComment = true;
                    i++; // 跳过下一个字符
                    continue;
                }

                // 结束多行注释 */
                if (inMultiLineComment && c == '*' && next == '/') {
                    inMultiLineComment = false;
                    i++; // 跳过下一个字符
                    continue;
                }

                // 单行注释遇到换行结束
                if (inSingleLineComment && (c == '\n' || c == '\r')) {
                    inSingleLineComment = false;
                    // 保留换行符
                    result.append(c);
                    continue;
                }
            }

            // 只添加非注释内容
            if (!inSingleLineComment && !inMultiLineComment) {
                result.append(c);
            }
        }

        return result.toString();
    }

}

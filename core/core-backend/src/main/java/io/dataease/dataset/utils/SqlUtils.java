package io.dataease.dataset.utils;

import com.google.common.collect.ImmutableList;
import io.dataease.exception.DEException;
import org.apache.calcite.config.Lex;
import org.apache.calcite.sql.*;
import org.apache.calcite.sql.parser.SqlParseException;
import org.apache.calcite.sql.parser.SqlParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

import static org.apache.calcite.sql.SqlKind.*;

/**
 * @Author Junjun
 */
public class SqlUtils {
    public static Logger logger = LoggerFactory.getLogger(SqlUtils.class);

    public static String addSchema(String sql, String schema) {
        try {
            return addSchemaChecked(sql, schema);
        } catch (SqlParseException e) {
            DEException.throwException("使用 Calcite 进行语法分析发生了异常:" + e);
            return null;
        }
    }

    public static String addSchemaChecked(String sql, String schema) throws SqlParseException {
        sql = sql.trim();
        if (sql.endsWith(";")) {
            sql = sql.substring(0, sql.length() - 1);
        }

        NvarcharMask mask = maskSqlServerNvarchar(sql);
        String parseSql = mask.sql();

        SqlParser.Config config =
                SqlParser.config()
                        .withLex(Lex.JAVA)
                        .withIdentifierMaxLength(256);
        // 创建解析器
        SqlParser sqlParser = SqlParser
                .create(parseSql, config);
        // 生成 AST 语法树
        SqlNode sqlNode = sqlParser.parseStmt();
        addTableSchema(sqlNode, false, schema, config);
        String sqlRender = sqlNode.toString();
        // 处理sql中多余的`都替换成1个
        sqlRender = sqlRender.replaceAll("(`+)", "`");
        return restoreSqlServerNvarchar(sqlRender, mask);
    }

    /** N 字面量掩码结果：掩码后的 SQL、待还原的原始 N 字面量、本次使用的占位符前缀。 */
    record NvarcharMask(String sql, List<String> literals, String marker) {
    }

    /**
     * Calcite 的 Java Lexer 无法解析 SQL Server 的 N'中文' 字面量（会按 ISO-8859-1 编码）。
     * 解析前先按 SQL 词法边界识别独立的 N'...' 字面量并替换为 ASCII 占位符，渲染后恢复为
     * 普通字符串字面量（去掉 N/n 前缀）。普通字符串、转义单引号、双引号/反引号/方括号标识符
     * 以及注释中的 N'...' 均保持原样。
     */
    static NvarcharMask maskSqlServerNvarchar(String sql) {
        String marker = "__DE_NVARCHAR_";
        while (sql.contains(marker)) {
            marker = "_" + marker;
        }
        List<String> literals = new ArrayList<>();
        StringBuilder out = new StringBuilder(sql.length());
        int i = 0;
        int length = sql.length();
        while (i < length) {
            char c = sql.charAt(i);
            if (c == '\'' || c == '"' || c == '`') {
                int end = quotedEnd(sql, i, c);
                if (end < 0) {
                    out.append(sql, i, length);
                    break;
                }
                out.append(sql, i, end + 1);
                i = end + 1;
            } else if (c == '[') {
                int end = bracketEnd(sql, i);
                if (end < 0) {
                    out.append(sql, i, length);
                    break;
                }
                out.append(sql, i, end + 1);
                i = end + 1;
            } else if (c == '-' && i + 1 < length && sql.charAt(i + 1) == '-') {
                int end = sql.indexOf('\n', i + 2);
                if (end < 0) {
                    out.append(sql, i, length);
                    break;
                }
                out.append(sql, i, end + 1);
                i = end + 1;
            } else if (c == '/' && i + 1 < length && sql.charAt(i + 1) == '*') {
                int end = sql.indexOf("*/", i + 2);
                if (end < 0) {
                    out.append(sql, i, length);
                    break;
                }
                out.append(sql, i, end + 2);
                i = end + 2;
            } else if ((c == 'N' || c == 'n') && isNvarcharLiteralStart(sql, i)) {
                int end = quotedEnd(sql, i + 1, '\'');
                if (end < 0) {
                    out.append(c);
                    i++;
                    continue;
                }
                String literal = sql.substring(i, end + 1);
                literals.add(literal);
                out.append('\'').append(marker).append(literals.size() - 1).append("__'");
                i = end + 1;
            } else {
                out.append(c);
                i++;
            }
        }
        return new NvarcharMask(out.toString(), List.copyOf(literals), marker);
    }

    /**
     * 独立的 N'...' 字面量：N/n 必须是一个独立 token 的前缀，而不是普通字符串内容
     * 或标识符的一部分。前一个字符不能是标识符字符。
     */
    private static boolean isNvarcharLiteralStart(String sql, int i) {
        if (i + 1 >= sql.length() || sql.charAt(i + 1) != '\'') {
            return false;
        }
        if (i == 0) {
            return true;
        }
        char previous = sql.charAt(i - 1);
        return !(Character.isLetterOrDigit(previous) || previous == '_' || previous == '$');
    }

    /** 返回从 {@code start} 引号开始到其闭合引号的下标；转义双写引号会跳过。未闭合返回 -1。 */
    private static int quotedEnd(String sql, int start, char quote) {
        int i = start + 1;
        int length = sql.length();
        while (i < length) {
            char c = sql.charAt(i);
            if (c == quote && i + 1 < length && sql.charAt(i + 1) == quote) {
                i += 2;
                continue;
            }
            if (c == quote) {
                return i;
            }
            i++;
        }
        return -1;
    }

    /** 返回从 {@code start} 的 '[' 到闭合 ']' 的下标；转义双写 ']' 会跳过。未闭合返回 -1。 */
    private static int bracketEnd(String sql, int start) {
        int i = start + 1;
        int length = sql.length();
        while (i < length) {
            char c = sql.charAt(i);
            if (c == ']' && i + 1 < length && sql.charAt(i + 1) == ']') {
                i += 2;
                continue;
            }
            if (c == ']') {
                return i;
            }
            i++;
        }
        return -1;
    }

    /**
     * 恢复占位符为普通字符串字面量。Calcite 自身会把 N'abc' 渲染成 'abc'，且无法编码
     * N'中文' 这类非 ASCII 字面量；跨源 SQL 最终由 Calcite 执行，因此这里去掉 N/n 前缀，
     * 避免解析成功后又在执行阶段因 ISO-8859-1 编码失败。
     */
    static String restoreSqlServerNvarchar(String sql, NvarcharMask mask) {
        String result = sql;
        for (int i = 0; i < mask.literals().size(); i++) {
            String placeholder = "'" + mask.marker() + i + "__'";
            String literal = mask.literals().get(i);
            String plainLiteral = literal.length() >= 2 && (literal.charAt(0) == 'N' || literal.charAt(0) == 'n')
                    ? literal.substring(1) : literal;
            result = result.replace(placeholder, plainLiteral);
        }
        return result;
    }

    private static void addTableSchema(SqlNode sqlNode, Boolean fromOrJoin, String schema, SqlParser.Config config) {
        try {
            if (sqlNode.getKind() == JOIN) {
                SqlJoin sqlKind = (SqlJoin) sqlNode;
                addTableSchema(sqlKind.getLeft(), true, schema, config);
                addTableSchema(sqlKind.getRight(), true, schema, config);
            } else if (sqlNode.getKind() == IDENTIFIER) {
                if (fromOrJoin) {
                    // 获取表名
                    String tableName = sqlNode.toString();
                    SqlIdentifier sqlKind = (SqlIdentifier) sqlNode;
                    sqlKind.setNames(ImmutableList.of(schema + "`.`" + tableName), null);
                }
            } else if (sqlNode.getKind() == AS) {
                SqlBasicCall sqlKind = (SqlBasicCall) sqlNode;
                if (sqlKind.getOperandList().size() >= 2) {
                    addTableSchema(sqlKind.getOperandList().get(0), fromOrJoin, schema, config);
                }
            } else if (sqlNode.getKind() == SELECT) {
                SqlSelect sqlKind = (SqlSelect) sqlNode;

                // 常量查询没有 FROM，也就没有需要限定的表。
                if (sqlKind.getFrom() != null) addTableSchema(sqlKind.getFrom(), true, schema, config);

                // 解析where
                SqlBasicCall where = (SqlBasicCall) sqlKind.getWhere();
                if (where != null && where.getOperandList().size() >= 2) {
                    for (int i = 0; i < where.getOperandList().size(); i++) {
                        addTableSchema(where.getOperandList().get(i), false, schema, config);
                    }
                }
            } else if (sqlNode.getKind() == UNION) {
                SqlBasicCall sqlKind = (SqlBasicCall) sqlNode;
                // 使用union，至少会有2个子SQL，否则语法不正确
                if (sqlKind.getOperandList().size() >= 2) {
                    for (int i = 0; i < sqlKind.getOperandList().size(); i++) {
                        addTableSchema(sqlKind.getOperandList().get(i), fromOrJoin, schema, config);
                    }
                }
            } else if (sqlNode.getKind() == ORDER_BY) {
                SqlOrderBy sqlKind = (SqlOrderBy) sqlNode;
                List<SqlNode> operandList = sqlKind.getOperandList();
                if (operandList.size() > 0) {
                    addTableSchema(operandList.get(0), fromOrJoin, schema, config);
                }
            } else if (sqlNode.getKind() == IN
                    || sqlNode.getKind() == NOT_IN
                    || sqlNode.getKind() == AND
                    || sqlNode.getKind() == OR
                    || sqlNode.getKind() == LESS_THAN
                    || sqlNode.getKind() == GREATER_THAN
                    || sqlNode.getKind() == LESS_THAN_OR_EQUAL
                    || sqlNode.getKind() == GREATER_THAN_OR_EQUAL
                    || sqlNode.getKind() == EQUALS
                    || sqlNode.getKind() == NOT_EQUALS) {
                SqlBasicCall where = (SqlBasicCall) sqlNode;
                if (where.getOperandList().size() >= 2) {
                    for (int i = 0; i < where.getOperandList().size(); i++) {
                        addTableSchema(where.getOperandList().get(i), fromOrJoin, schema, config);
                    }
                }
            }
        } catch (Exception e) {
            DEException.throwException("使用 Calcite 进行语法分析发生了异常:" + e);
        }
    }

}

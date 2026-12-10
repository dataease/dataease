package io.dataease.config;

import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.dialect.PostgreSQLSqlAstTranslator;
import org.hibernate.dialect.pagination.LimitHandler;
import org.hibernate.dialect.pagination.LimitOffsetLimitHandler;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.query.sqm.FetchClauseType;
import org.hibernate.sql.ast.SqlAstTranslator;
import org.hibernate.sql.ast.SqlAstTranslatorFactory;
import org.hibernate.sql.ast.spi.StandardSqlAstTranslatorFactory;
import org.hibernate.sql.ast.tree.Statement;
import org.hibernate.sql.ast.tree.predicate.LikePredicate;
import org.hibernate.sql.exec.spi.JdbcOperation;
import org.hibernate.tool.schema.extract.internal.ColumnInformationImpl;
import org.hibernate.tool.schema.extract.spi.ColumnInformation;
import org.hibernate.tool.schema.internal.TableMigrator;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;

// GBase 8c 的 FETCH FIRST 不接受绑定参数，ORM 和原生查询均使用 LIMIT/OFFSET。
public class GBase8cDialect extends PostgreSQLDialect {

    @Override
    protected String columnType(int sqlTypeCode) {
        return switch (sqlTypeCode) {
            // The native driver binds character LOBs as text, not PostgreSQL OIDs.
            case SqlTypes.CLOB, SqlTypes.NCLOB -> "text";
            default -> super.columnType(sqlTypeCode);
        };
    }

    @Override
    public boolean supportsFetchClause(FetchClauseType type) {
        return false;
    }

    @Override
    public LimitHandler getLimitHandler() {
        return LimitOffsetLimitHandler.INSTANCE;
    }

    public static class OracleMode extends GBase8cDialect {

        private static final int CHAR_LENGTH_FLAG = 1 << 30;

        @Override
        public SqlAstTranslatorFactory getSqlAstTranslatorFactory() {
            return new StandardSqlAstTranslatorFactory() {
                @Override
                protected <T extends JdbcOperation> SqlAstTranslator<T> buildTranslator(
                        SessionFactoryImplementor factory, Statement statement) {
                    return new PostgreSQLSqlAstTranslator<>(factory, statement) {
                        @Override
                        public void visitLikePredicate(LikePredicate predicate) {
                            if (predicate.getEscapeCharacter() != null) {
                                super.visitLikePredicate(predicate);
                                return;
                            }
                            // A 模式将 ESCAPE '' 解释为 ESCAPE NULL；将 ! 加倍，保留模式中原有的字面字符。
                            predicate.getMatchExpression().accept(this);
                            if (predicate.isNegated()) {
                                appendSql(" not");
                            }
                            appendSql(predicate.isCaseSensitive() ? " like replace(" : " ilike replace(");
                            predicate.getPattern().accept(this);
                            appendSql(", '!', '!!') escape '!'");
                        }
                    };
                }
            };
        }

        @Override
        protected String columnType(int sqlTypeCode) {
            return switch (sqlTypeCode) {
                // A 模式默认按字节限制长度，JPA 的 length 按字符声明。
                case SqlTypes.VARCHAR -> "varchar($l char)";
                case SqlTypes.CHAR -> "char($l char)";
                // 非限定的 DATE 在 A 模式会建成 timestamp(0)。
                case SqlTypes.DATE -> "pg_catalog.date";
                default -> super.columnType(sqlTypeCode);
            };
        }

        @Override
        public boolean isEmptyStringTreatedAsNull() {
            return true;
        }

        @Override
        public TableMigrator getTableMigrator() {
            TableMigrator delegate = super.getTableMigrator();
            return (table, metadata, info, context) -> {
                var originals = new ArrayList<ColumnInformation>();
                try {
                    for (var column : table.getColumns()) {
                        if (!column.getSqlType(metadata).endsWith(" char)")) {
                            continue;
                        }
                        var existing = info.getColumn(Identifier.toIdentifier(column.getName(), column.isQuoted()));
                        if (existing == null || !("varchar".equals(existing.getTypeName())
                                || "bpchar".equals(existing.getTypeName()))) {
                            continue;
                        }
                        // 驱动的 COLUMN_SIZE 含字符单位标志；字节列与同数值的字符列不能视为等长。
                        int size = existing.getColumnSize();
                        int charLength = (size & CHAR_LENGTH_FLAG) != 0 ? size & ~CHAR_LENGTH_FLAG : -1;
                        originals.add(existing);
                        info.addColumn(new ColumnInformationImpl(info, existing.getColumnIdentifier(),
                                existing.getTypeCode(), existing.getTypeName(), charLength,
                                existing.getDecimalDigits(), existing.getNullable()));
                    }
                    return delegate.getSqlAlterStrings(table, metadata, info, context);
                } finally {
                    originals.forEach(info::addColumn);
                }
            };
        }
    }
}

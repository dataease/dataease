package io.dataease.config;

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

/**
 * GaussDB 集中式运行库方言。
 *
 * <p>GaussDB 的 FETCH FIRST 不接受绑定参数，ORM 的分页查询统一改用 LIMIT/OFFSET。
 * 其余 DDL 与类型映射沿用 PostgreSQL 方言。</p>
 */
public class GaussDBDialect extends PostgreSQLDialect {

    @Override
    public boolean supportsFetchClause(FetchClauseType type) {
        return false;
    }

    @Override
    public LimitHandler getLimitHandler() {
        return LimitOffsetLimitHandler.INSTANCE;
    }

    @Override
    public SqlAstTranslatorFactory getSqlAstTranslatorFactory() {
        return new StandardSqlAstTranslatorFactory() {
            @Override
            protected <T extends JdbcOperation> SqlAstTranslator<T> buildTranslator(
                    SessionFactoryImplementor sessionFactory, Statement statement) {
                return new GaussDBSqlAstTranslator<>(sessionFactory, statement);
            }
        };
    }

    /**
     * PostgreSQL 方言在未显式指定转义字符时会把 LIKE 渲染成 {@code like ? escape ''}，
     * PostgreSQL 将其解释为“不使用转义字符”，但 GaussDB 会把该条件匹配为空结果。
     * 这里在未显式指定转义字符时不渲染 ESCAPE 子句，恢复 GaussDB 默认 LIKE 语义。
     */
    public static class GaussDBSqlAstTranslator<T extends JdbcOperation> extends PostgreSQLSqlAstTranslator<T> {

        public GaussDBSqlAstTranslator(SessionFactoryImplementor sessionFactory, Statement statement) {
            super(sessionFactory, statement);
        }

        @Override
        public void visitLikePredicate(LikePredicate predicate) {
            predicate.getMatchExpression().accept(this);
            if (predicate.isNegated()) {
                appendSql(" not ");
            }
            if (predicate.isCaseSensitive()) {
                appendSql(" like ");
            } else {
                appendSql(' ');
                appendSql(getDialect().getCaseInsensitiveLike());
                appendSql(' ');
            }
            predicate.getPattern().accept(this);
            if (predicate.getEscapeCharacter() != null) {
                appendSql(" escape ");
                predicate.getEscapeCharacter().accept(this);
            }
        }
    }
}

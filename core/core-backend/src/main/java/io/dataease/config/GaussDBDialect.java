package io.dataease.config;

import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.dialect.pagination.LimitHandler;
import org.hibernate.dialect.pagination.LimitOffsetLimitHandler;
import org.hibernate.query.sqm.FetchClauseType;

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
}

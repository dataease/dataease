package io.dataease.config;

import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.dialect.pagination.LimitHandler;
import org.hibernate.dialect.pagination.LimitOffsetLimitHandler;
import org.hibernate.query.sqm.FetchClauseType;

// GBase 8c 的 FETCH FIRST 不接受绑定参数，ORM 和原生查询均使用 LIMIT/OFFSET。
public class GBase8cDialect extends PostgreSQLDialect {

    @Override
    public boolean supportsFetchClause(FetchClauseType type) {
        return false;
    }

    @Override
    public LimitHandler getLimitHandler() {
        return LimitOffsetLimitHandler.INSTANCE;
    }
}

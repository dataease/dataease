package io.dataease.datasource.provider;

import org.springframework.stereotype.Service;

/**
 * GaussDB 作为默认数据引擎时复用 PostgreSQL 的建表、写入与换表 SQL。
 */
@Service("gaussdbEngine")
public class GaussDBEngineProvider extends PgEngineProvider {
}

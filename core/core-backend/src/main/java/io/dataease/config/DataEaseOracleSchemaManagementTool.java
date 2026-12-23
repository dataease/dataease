package io.dataease.config;

import org.hibernate.boot.model.naming.Identifier;
import org.hibernate.boot.model.relational.SqlStringGenerationContext;
import org.hibernate.engine.jdbc.env.spi.JdbcEnvironment;
import org.hibernate.resource.transaction.spi.DdlTransactionIsolator;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.tool.schema.extract.internal.InformationExtractorJdbcDatabaseMetaDataImpl;
import org.hibernate.tool.schema.extract.spi.ExtractionContext;
import org.hibernate.tool.schema.extract.spi.InformationExtractor;
import org.hibernate.tool.schema.internal.HibernateSchemaManagementTool;
import org.hibernate.tool.schema.spi.ExtractionTool;

import java.sql.SQLException;

/**
 * 保留 Oracle 特殊表名的元数据引用，避免已有同步历史表在结构检查时阻断启动
 */
public class DataEaseOracleSchemaManagementTool extends HibernateSchemaManagementTool {
    @Override
    public ExtractionTool getExtractionTool() {
        var delegate = super.getExtractionTool();
        return new ExtractionTool() {
            @Override
            public ExtractionContext createExtractionContext(ServiceRegistry serviceRegistry, JdbcEnvironment jdbcEnvironment,
                                                              SqlStringGenerationContext sqlStringGenerationContext,
                                                              DdlTransactionIsolator ddlTransactionIsolator,
                                                              ExtractionContext.DatabaseObjectAccess databaseObjectAccess) {
                return delegate.createExtractionContext(serviceRegistry, jdbcEnvironment, sqlStringGenerationContext,
                        ddlTransactionIsolator, databaseObjectAccess);
            }

            @Override
            public InformationExtractor createInformationExtractor(ExtractionContext context) {
                return new InformationExtractorJdbcDatabaseMetaDataImpl(context) {
                    @Override
                    protected <T> T processIndexInfoResultSet(String catalog, String schema, String table,
                                                             boolean unique, boolean approximate,
                                                             ExtractionContext.ResultSetProcessor<T> processor) throws SQLException {
                        // Hibernate 传入已去掉引号的名称，Oracle JDBC 要求数字开头等特殊表名保留引号
                        var identifier = Identifier.toIdentifier(table);
                        String metadataTable = identifier.isQuoted()
                                ? identifier.render(context.getJdbcEnvironment().getDialect()) : table;
                        return super.processIndexInfoResultSet(catalog, schema, metadataTable, unique, approximate, processor);
                    }
                };
            }
        };
    }
}

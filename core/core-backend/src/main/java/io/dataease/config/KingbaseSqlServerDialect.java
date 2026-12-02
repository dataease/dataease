package io.dataease.config;

import org.hibernate.boot.model.relational.SqlStringGenerationContext;
import org.hibernate.dialect.PostgreSQLSqlAstTranslator;
import org.hibernate.engine.jdbc.env.spi.IdentifierCaseStrategy;
import org.hibernate.engine.jdbc.env.spi.IdentifierHelper;
import org.hibernate.engine.jdbc.env.spi.IdentifierHelperBuilder;
import org.hibernate.engine.jdbc.env.spi.JdbcEnvironment;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.resource.transaction.spi.DdlTransactionIsolator;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.service.spi.ServiceRegistryImplementor;
import org.hibernate.sql.ast.SqlAstTranslator;
import org.hibernate.sql.ast.SqlAstTranslatorFactory;
import org.hibernate.sql.ast.spi.StandardSqlAstTranslatorFactory;
import org.hibernate.sql.ast.tree.Statement;
import org.hibernate.sql.ast.tree.update.UpdateStatement;
import org.hibernate.sql.exec.spi.JdbcOperation;
import org.hibernate.tool.schema.extract.internal.InformationExtractorJdbcDatabaseMetaDataImpl;
import org.hibernate.tool.schema.extract.spi.ExtractionContext;
import org.hibernate.tool.schema.extract.spi.InformationExtractor;
import org.hibernate.tool.schema.internal.HibernateSchemaManagementTool;
import org.hibernate.tool.schema.spi.ExtractionTool;
import org.hibernate.tool.schema.spi.SchemaManagementTool;

import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Map;

public class KingbaseSqlServerDialect extends KingbasePostgreSQLDialect {

    public KingbaseSqlServerDialect() {
        registerKeyword("checkpoint");
    }

    @Override
    protected String columnType(int sqlTypeCode) {
        return sqlTypeCode == Types.TIMESTAMP ? "datetime2($p)" : super.columnType(sqlTypeCode);
    }

    @Override
    public int getMaxVarcharLength() {
        return 8000;
    }

    @Override
    public boolean supportsIfExistsAfterAlterTable() {
        return false;
    }

    @Override
    public IdentifierHelper buildIdentifierHelper(IdentifierHelperBuilder builder, DatabaseMetaData metadata) {
        // SQL Server mode preserves identifier spelling despite the driver's lowercase metadata flag.
        builder.setUnquotedCaseStrategy(IdentifierCaseStrategy.MIXED);
        builder.setQuotedCaseStrategy(IdentifierCaseStrategy.MIXED);
        builder.applyReservedWords(getKeywords());
        builder.setNameQualifierSupport(getNameQualifierSupport());
        return builder.build();
    }

    @Override
    public SqlAstTranslatorFactory getSqlAstTranslatorFactory() {
        return new StandardSqlAstTranslatorFactory() {
            @Override
            protected <T extends JdbcOperation> SqlAstTranslator<T> buildTranslator(
                    SessionFactoryImplementor sessionFactory, Statement statement) {
                return new KingbaseSqlAstTranslator<>(sessionFactory, statement);
            }
        };
    }

    @Override
    public SchemaManagementTool getFallbackSchemaManagementTool(
            Map<String, Object> settings, ServiceRegistryImplementor serviceRegistry) {
        return new KingbaseSchemaManagementTool();
    }

    @Override
    public String getQuerySequencesString() {
        return """
                SELECT current_database() AS sequence_catalog,
                       schemaname AS sequence_schema,
                       sequencename AS sequence_name,
                       start_value,
                       min_value AS minimum_value,
                       max_value AS maximum_value,
                       increment_by AS "increment"
                FROM pg_catalog.pg_sequences
                """;
    }


    private static final class KingbaseSchemaManagementTool extends HibernateSchemaManagementTool implements ExtractionTool {

        @Override
        public ExtractionTool getExtractionTool() {
            return this;
        }

        @Override
        public ExtractionContext createExtractionContext(ServiceRegistry registry, JdbcEnvironment environment,
                SqlStringGenerationContext sqlContext, DdlTransactionIsolator connectionIsolator,
                ExtractionContext.DatabaseObjectAccess databaseObjectAccess) {
            return super.getExtractionTool().createExtractionContext(
                    registry, environment, sqlContext, connectionIsolator, databaseObjectAccess);
        }

        @Override
        public InformationExtractor createInformationExtractor(ExtractionContext context) {
            return new InformationExtractorJdbcDatabaseMetaDataImpl(context) {
                @Override
                protected <T> T processTableResultSet(String catalog, String schema, String namePattern, String[] types,
                        ExtractionContext.ResultSetProcessor<T> processor) throws SQLException {
                    // The Kingbase driver can miss an exact table name in SQL Server mode.
                    // Hibernate still matches the requested table against the returned names.
                    return super.processTableResultSet(catalog, schema, "%", types, processor);
                }
            };
        }
    }

    private static final class KingbaseSqlAstTranslator<T extends JdbcOperation> extends PostgreSQLSqlAstTranslator<T> {

        private KingbaseSqlAstTranslator(SessionFactoryImplementor sessionFactory, Statement statement) {
            super(sessionFactory, statement);
        }

        @Override
        protected void renderUpdateClause(UpdateStatement statement) {
            var target = statement.getTargetTable();
            if (target.getIdentificationVariable() == null) {
                super.renderUpdateClause(statement);
                return;
            }
            // Kingbase accepts UPDATE alias SET ... FROM table alias in SQL Server mode.
            appendSql("update ");
            appendSql(target.getIdentificationVariable());
            registerAffectedTable(target);
        }

        @Override
        protected void renderFromClauseAfterUpdateSet(UpdateStatement statement) {
            var target = statement.getTargetTable();
            if (target.getIdentificationVariable() == null) {
                super.renderFromClauseAfterUpdateSet(statement);
            } else if (statement.getFromClause().getRoots().isEmpty()) {
                appendSql(" from ");
                renderDmlTargetTableExpression(target);
            } else {
                visitFromClause(statement.getFromClause());
            }
        }
    }
}

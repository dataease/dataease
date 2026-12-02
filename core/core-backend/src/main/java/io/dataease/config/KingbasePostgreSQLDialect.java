package io.dataease.config;

import org.hibernate.boot.model.TypeContributions;
import org.hibernate.dialect.PostgreSQLDialect;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.type.SqlTypes;
import org.hibernate.type.descriptor.jdbc.LongVarcharJdbcType;

public class KingbasePostgreSQLDialect extends PostgreSQLDialect {

    @Override
    public void contributeTypes(TypeContributions typeContributions, ServiceRegistry serviceRegistry) {
        super.contributeTypes(typeContributions, serviceRegistry);
        // Keep the long-text DDL type and bind it with the standard JDBC LONGVARCHAR code.
        typeContributions.getTypeConfiguration().getJdbcTypeRegistry().addDescriptor(
                SqlTypes.LONG32VARCHAR, new LongVarcharJdbcType() {
                    @Override
                    public int getDdlTypeCode() {
                        return SqlTypes.LONG32VARCHAR;
                    }
                });
    }
}

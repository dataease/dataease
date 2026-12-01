package io.dataease.config;

import org.hibernate.boot.Metadata;
import org.hibernate.boot.model.relational.SqlStringGenerationContext;
import org.hibernate.dialect.SQLServerDialect;
import org.hibernate.tool.schema.internal.StandardTableExporter;
import org.hibernate.tool.schema.spi.Exporter;

import java.sql.Types;

public class CustomSQLServerDialect extends SQLServerDialect {

    /**
     * VARCHAR 已映射为 NVARCHAR，容量上限也需遵循 Unicode 类型
     */
    @Override
    public int getMaxVarcharLength() {
        return getMaxNVarcharLength();
    }

    /**
     * 二进制类型保留 SQL Server 原有上限，不随字符串容量调整
     */
    @Override
    public int getMaxVarbinaryLength() {
        return 8000;
    }

    @Override
    protected String columnType(int sqlTypeCode) {
        return switch (sqlTypeCode) {
            case Types.VARCHAR -> "nvarchar($l)";
            case Types.NVARCHAR -> "nvarchar($l)";
            case Types.LONGVARCHAR, Types.LONGNVARCHAR, Types.CLOB, Types.NCLOB -> "nvarchar(max)";
            default -> super.columnType(sqlTypeCode);
        };
    }

    @Override
    public Exporter<org.hibernate.mapping.Table> getTableExporter() {
        return new StandardTableExporter(this) {
            @Override
            public String[] getSqlCreateStrings(org.hibernate.mapping.Table table, Metadata metadata, SqlStringGenerationContext context) {
                String[] createStrings = super.getSqlCreateStrings(table, metadata, context);
                createStrings = processVarcharToNvarchar(createStrings);
                return processBooleanDefaults(createStrings);
            }

            private String[] processVarcharToNvarchar(String[] sqlStrings) {
                for (int i = 0; i < sqlStrings.length; i++) {
                    sqlStrings[i] = sqlStrings[i].replaceAll("(?i)(?<!n)varchar", "nvarchar");
                }
                return sqlStrings;
            }

            private String[] processBooleanDefaults(String[] sqlStrings) {
                for (int i = 0; i < sqlStrings.length; i++) {
                    sqlStrings[i] = sqlStrings[i]
                            .replace(" default false", " DEFAULT 0")
                            .replace(" default true", " DEFAULT 1");
                }
                return sqlStrings;
            }
        };
    }

    @Override
    public String toBooleanValueString(boolean bool) {
        return bool ? "1" : "0";
    }
}

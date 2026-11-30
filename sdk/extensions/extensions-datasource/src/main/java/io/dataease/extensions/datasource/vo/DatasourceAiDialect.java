package io.dataease.extensions.datasource.vo;

/** The registered plugin's optional query reference. A missing topic inherits its declared base. */
public record DatasourceAiDialect(String displayName, String baseDialect, String identifiers, String date, boolean valid) {
    public static DatasourceAiDialect fromConfig(XpackPluginsDatasourceVO config) {
        return new DatasourceAiDialect(config.getName(), config.getAiSqlBaseDialect(), null, null, true);
    }
}

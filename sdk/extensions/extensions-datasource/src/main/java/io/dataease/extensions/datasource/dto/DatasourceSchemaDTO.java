package io.dataease.extensions.datasource.dto;

import lombok.Data;

/**
 * @Author Junjun
 */
@Data
public class DatasourceSchemaDTO extends DatasourceDTO {
    private String schemaAlias;
    /** Request-local flag for dialect conversion, whose plugin API receives only the schema map. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private transient boolean retainSqlFailureCause;
}

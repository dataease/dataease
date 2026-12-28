package io.dataease.extensions.datasource.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

@Data
public class DatasourceRequest implements Serializable {
    private final String REG_WITH_SQL_FRAGMENT = "((?i)WITH[\\s\\S]+(?i)AS?\\s*\\([\\s\\S]+\\))\\s*(?i)SELECT";
    private Pattern WITH_SQL_FRAGMENT = Pattern.compile("((?i)WITH[\\s\\S]+(?i)AS?\\s*\\([\\s\\S]+\\))\\s*(?i)SELECT");
    /** Optional server-side deadline for an automatic preview. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Long executionDeadline;
    /** A formula preview must return the editor's entire authorized projection. */
    @com.fasterxml.jackson.annotation.JsonIgnore
    private transient Integer expectedPreviewColumns;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean retainSqlFailureCause;
    protected String query;
    protected String table;
    protected DatasourceDTO datasource;
    private Integer dsVersion;
    private Integer pageSize;
    private Integer page;
    private Integer realSize;
    private Integer fetchSize = 10000;
    private boolean pageable = false;
    private boolean previewData = false;
    private boolean totalPageFlag;
    private Map<Long, DatasourceSchemaDTO> dsList;
    private List<TableFieldWithValue> tableFieldWithValues;
    private  String token;
    private Boolean isCross;

    public DatasourceRequest() {
    }

    public String getQuery() {
        return this.rebuildSqlWithFragment(this.query);
    }

    public void setQuery(String query) {
        this.query = query;
    }

    private String rebuildSqlWithFragment(String sql) {
        String fragment = WithSqlFragment.find(sql);
        if (fragment != null) {
            // Consecutive spaces inside quoted names and literals are significant.
            sql = fragment.stripTrailing() + " " + sql.replace(fragment, "");
        }

        return sql;
    }

    public String getREG_WITH_SQL_FRAGMENT() {
        this.getClass();
        return "((?i)WITH[\\s\\S]+(?i)AS?\\s*\\([\\s\\S]+\\))\\s*(?i)SELECT";
    }
}

package io.dataease.datasource.request;

import io.dataease.datasource.dao.auto.entity.CoreDeEngine;
import io.dataease.extensions.datasource.dto.WithSqlFragment;
import lombok.Data;

import java.util.regex.Pattern;

@Data
public class EngineRequest {
    private final String REG_WITH_SQL_FRAGMENT = "((?i)WITH[\\s\\S]+(?i)AS?\\s*\\([\\s\\S]+\\))\\s*(?i)SELECT";
    private Pattern WITH_SQL_FRAGMENT = Pattern.compile("((?i)WITH[\\s\\S]+(?i)AS?\\s*\\([\\s\\S]+\\))\\s*(?i)SELECT");
    protected String query;
    protected String table;
    protected CoreDeEngine engine;
    private Integer pageSize;
    private Integer page;
    private Integer realSize;
    private Integer fetchSize = 10000;
    private boolean pageable = false;
    private boolean previewData = false;
    private boolean totalPageFlag;

    public EngineRequest() {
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
            sql = fragment + " " + sql.replace(fragment, "");
            sql = sql.replaceAll(" {2,}", " ");
        }


        return sql;
    }

    public String getREG_WITH_SQL_FRAGMENT() {
        this.getClass();
        return "((?i)WITH[\\s\\S]+(?i)AS?\\s*\\([\\s\\S]+\\))\\s*(?i)SELECT";
    }
}

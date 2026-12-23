# Oracle Data-Types · ansi_supported_datatypes 至 xml_types

> 在 Oracle Database 19c 查 Oracle Data-Types 的参数、写法或返回结果时读。

### ansi_supported_datatypes

`{ CHARACTER [VARYING] (size) | { CHAR | NCHAR } VARYING (size) | VARCHAR (size) | NATIONAL { CHARACTER | CHAR } [VARYING] (size) | { NUMERIC | DECIMAL | DEC } [ (precision [, scale ]) ] | { INTEGER | INT | SMALLINT } | FLOAT [ (size) ] | DOUBLE PRECISION | REAL }`

### any_types

`{ SYS.AnyData | SYS.AnyType | SYS.AnyDataSet }`

### character_datatypes

`{ CHAR [ (size [ BYTE | CHAR ]) ] | VARCHAR2 (size [ BYTE | CHAR ]) | NCHAR [ (size) ] | NVARCHAR2 (size) }`

### datatypes

`{ Oracle_built_in_datatypes | ANSI_supported_datatypes | user_defined_types | Oracle_supplied_types }`

### datetime_datatypes

`{ DATE | TIMESTAMP [ (fractional_seconds_precision) ] [ WITH [ LOCAL ] TIME ZONE ] | INTERVAL YEAR [ (year_precision) ] TO MONTH | INTERVAL DAY [ (day_precision) ] TO SECOND [ (fractional_seconds_precision) ] }`

### large_object_datatypes

`{ BLOB | CLOB | NCLOB | BFILE }`

### long_and_raw_datatypes

`{ LONG | LONG RAW | RAW (size) }`

### number_datatypes

`{ NUMBER [ (precision [, scale ]) ] | FLOAT [ (precision) ] | BINARY_FLOAT | BINARY_DOUBLE }`

### oracle_built_in_datatypes

`{ character_datatypes | number_datatypes | long_and_raw_datatypes | datetime_datatypes | large_object_datatypes | rowid_datatypes }`

### oracle_supplied_types

`{ any_types | XML_types | spatial_types | media_types }`

### rowid_datatypes

`{ ROWID | UROWID [ (size) ] }`

### spatial_types

`{ SDO_Geometry | SDO_Topo_Geometry |SDO_GeoRaster }`

### xml_types

`{ XMLType | URIType }`

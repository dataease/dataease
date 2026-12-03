package io.dataease.api.dataset.dto;

import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;

import java.util.List;

/** SQL node output fields obtained by the dataset editor, with optional proof for the assistant. */
public record SqlOutputFields(List<DatasetTableFieldDTO> fields, Evidence evidence) {
    public record Column(String name, String type, Integer extractedType) {}
    public record Evidence(List<Column> columns, String token) {}
}

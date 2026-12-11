package io.dataease.ai.scene.datasource;

import io.dataease.ai.support.AiPromptResources;

final class AiDatasourceMetadataPrompts {
    private AiDatasourceMetadataPrompts() {}

    static final int MAX_RELATIONS = 100;
    static final String RELATIONS = AiPromptResources.read("datasource-relations.md").formatted(MAX_RELATIONS);
    static final String SEMANTICS = AiPromptResources.read("datasource-semantics.md");
}

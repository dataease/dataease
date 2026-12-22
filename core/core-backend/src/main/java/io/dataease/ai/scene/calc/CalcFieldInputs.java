package io.dataease.ai.scene.calc;

import io.dataease.ai.support.AiErrors;
import io.dataease.api.dataset.union.DatasetGroupInfoDTO;
import io.dataease.api.dataset.union.UnionDTO;
import io.dataease.dataset.manage.DatasetSqlCompiler;
import io.dataease.engine.calc.CalcFieldValidator;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import java.util.*;

/** The model gets display names and types. Provider input uses only checked, resolved field IDs. */
final class CalcFieldInputs {
    private final Map<String, String> labels = new HashMap<>();
    private final Map<String, DatasetTableFieldDTO> available = new LinkedHashMap<>();
    private final Set<Long> hidden;
    private final Map<String, Set<String>> parameterOwners = new HashMap<>();
    private final Map<String, Integer> nameCounts = new HashMap<>();
    private final Map<String, List<String>> choices = new HashMap<>();
    final DatasetTableFieldDTO target;
    final Set<String> candidateArguments = new HashSet<>();
    final Set<String> dependencyArguments = new HashSet<>();
    final List<Map<String,Object>> projection = new ArrayList<>();

    static void checkFieldList(List<DatasetTableFieldDTO> fields, Map<Long, DatasetTableFieldDTO> physical) {
        if (fields == null || fields.isEmpty()) throw AiErrors.error("calc_fields_invalid");
        if (fields.size() > 256) throw AiErrors.error("calc_field_limit");
        var ids = new HashSet<Long>();
        for (var field : fields) {
            if (field == null || field.getId() == null || !ids.add(field.getId())) throw AiErrors.error("calc_fields_invalid");
            var nodeField = physical.get(field.getId());
            // Older allFields entries omit checked. Only an explicit false excludes them from formula inputs.
            boolean selected = !Boolean.FALSE.equals(field.getChecked());
            if (nodeField != null && !Objects.equals(field.getExtField(), 0))
                throw AiErrors.error("calc_field_type_mismatch");
            if (nodeField != null && nodeField.getChecked() != selected)
                throw AiErrors.error("calc_field_selection_mismatch");
        }
    }

    CalcFieldInputs(DatasetGroupInfoDTO dataset, Long targetId, CalcFieldAccess.Grant grant,
                    Map<Long, CalcFieldAccess.Column> physical, CalcFieldSemantics semantics) {
        hidden = grant.hidden();
        var fields = dataset.getAllFields();
        DatasetTableFieldDTO editing = null;
        for (var f : fields) {
            CalcFieldCanvas.clearAliases(f);
            f.setDataeaseName(grant.aliases().get(f.getId()));
            if (f.getId().equals(targetId)) {
                if (!Objects.equals(f.getExtField(), 2)) throw AiErrors.error("calc_fields_invalid");
                editing = f;
                continue;
            }
            if (grant.hidden().contains(f.getId()) || Boolean.FALSE.equals(f.getChecked())) continue;
            var column = physical.get(f.getId());
            if (Objects.equals(f.getExtField(), 0)) {
                if (column == null || !Objects.equals(column.column(), f.getOriginName())
                        || !Objects.equals(column.source(), f.getDatasourceId())
                        || !Objects.equals(column.node(), f.getDatasetTableId())) throw AiErrors.error("calc_fields_invalid");
            } else if (!Objects.equals(f.getExtField(), 2)) continue;
            if (f.getName() == null || f.getName().isBlank() || f.getName().length() > 256 || f.getDeType() == null) continue;
            available.put(f.getId().toString(), f);
        }
        if (editing == null || grant.hidden().contains(targetId)) throw AiErrors.error("forbidden");
        target = editing;
        // Copying a calculation preserves its parameter IDs. The preview merges their defaults
        // across the dataset, while individual formulas may reference only parameters they own.
        record Default(String fieldName, String parameterName, java.math.BigDecimal value) {}
        var defaults = new HashMap<String, Default>();
        var referenceIds = new HashSet<String>();
        fields.forEach(field -> referenceIds.add(field.getId().toString()));
        for (var field : fields) {
            if (hidden.contains(field.getId()) || field.getParams() == null || field.getParams().isEmpty()) continue;
            if (!Objects.equals(field.getExtField(), 2) || field.getParams().size() > 256)
                throw AiErrors.located("calc_parameter_invalid", parameterLabel(field.getName(), null));
            for (var param : field.getParams()) {
                if (param == null || param.getId() == null || !param.getId().matches("(?:params_)?[0-9]{1,19}")
                        || referenceIds.contains(param.getId()) || param.getName() == null || param.getName().isBlank()
                        || param.getName().length() > 128 || param.getValue() == null
                        || !param.getValue().matches("-?[0-9]{1,32}(?:\\.[0-9]{1,16})?"))
                    throw AiErrors.located("calc_parameter_invalid", parameterLabel(field.getName(), param == null ? null : param.getName()));
                if (!parameterOwners.computeIfAbsent(param.getId(), ignored -> new HashSet<>()).add(field.getId().toString()))
                    throw AiErrors.located("calc_parameter_duplicate", parameterLabel(field.getName(), param.getName()));
                var value = new java.math.BigDecimal(param.getValue());
                var previous = defaults.putIfAbsent(param.getId(), new Default(field.getName(), param.getName(), value));
                if (previous != null && previous.value().compareTo(value) != 0)
                    throw AiErrors.located("calc_parameter_conflict", parameterLabel(previous.fieldName(), previous.parameterName()),
                            parameterLabel(field.getName(), param.getName()));
                if (field == target) nameCounts.merge(param.getName(), 1, Integer::sum);
            }
        }
        var visible = new ArrayList<DatasetTableFieldDTO>();
        for (var field : available.values()) {
            try {
                dependencies(field.getId().toString(), new HashSet<>(), new int[]{0});
            } catch (IllegalArgumentException unavailable) { continue; }
            visible.add(field);
            nameCounts.merge(field.getName(), 1, Integer::sum);
        }
        if (target.getParams() != null) for (var param : target.getParams())
            projection.add(Map.of("name", param.getName(), "kind", "parameter", "reference", label(param.getName(), param.getId())));
        for (var f : visible) {
            var item = new LinkedHashMap<String, Object>();
            item.put("name", f.getName());
            item.put("reference", label(f.getName(), f.getId().toString()));
            item.put("deType", f.getDeType());
            var column = physical.get(f.getId());
            if (column != null) {
                item.put("table", column.table());
                if (nameCounts.get(f.getName()) > 1) item.put("sourceId", column.source().toString());
                item.put("column", column.column());
            } else {
                item.put("kind", "calculated");
            }
            if (semantics != null) semantics.describe(f, column, item);
            projection.add(item);
        }
    }

    private static String parameterLabel(String field, String parameter) {
        String owner = shortText(field) && !field.isBlank() ? field : "";
        String name = shortText(parameter) && !parameter.isBlank() ? "[" + parameter + "]" : "";
        return (owner + " " + name).strip();
    }

    private String label(String name, String id) {
        boolean qualified = nameCounts.get(name) > 1 || name.contains("[") || name.contains("]")
                || name.matches("(?s).* #(?:params_)?-?[0-9]+$");
        String reference = name;
        if (qualified) {
            reference = name.replace('[', '［').replace(']', '］') + " #" + id;
            while (nameCounts.containsKey(reference)) reference += " #" + id;
        }
        labels.put(reference, id);
        choices.computeIfAbsent(name, ignored -> new ArrayList<>()).add(reference);
        return reference;
    }

    static final class Ambiguous extends IllegalArgumentException {
        final List<String> options;
        Ambiguous(List<String> options) { this.options = List.copyOf(options); }
    }

    private boolean ownsParameter(String field, String reference) {
        return parameterOwners.getOrDefault(reference, Set.of()).contains(field);
    }

    private void dependencies(String id, Set<String> path, int[] expanded) {
        var f = available.get(id);
        if (f == null || path.size() >= 8 || ++expanded[0] > 128 || !path.add(id)) throw new IllegalArgumentException("invalid_formula");
        if (Objects.equals(f.getExtField(), 2)) {
            CalcFieldValidator.bindAndCollectArguments(f.getOriginName(), ref -> {
                if (!ownsParameter(id, ref)) dependencies(ref, path, expanded);
                return ref;
            }, dependencyArguments);
        }
        path.remove(id);
    }

    void bindCandidate(String expression, int deType, boolean preserveType) {
        var expanded = new int[]{0};
        var binding = CalcFieldValidator.bindAndCollectArguments(expression, label -> {
            var id = labels.get(label);
            if (id == null && choices.getOrDefault(label, List.of()).size() > 1) throw new Ambiguous(choices.get(label));
            if (id == null) throw new IllegalArgumentException("invalid_formula");
            if (!ownsParameter(target.getId().toString(), id)) dependencies(id, new HashSet<>(), expanded);
            return id;
        }, candidateArguments);
        target.setOriginName(binding);
        if (!preserveType) {
            target.setDeType(deType);
            target.setDeExtractType(deType);
        }
        target.setChecked(true);
    }

    /** Only visible fields may execute, but a hidden calculation can still invalidate the saved canvas. */
    void bindPreviewFields(DatasetGroupInfoDTO draft) {
        available.put(target.getId().toString(), target);
        var fields = new ArrayList<DatasetTableFieldDTO>();
        for (var field : draft.getAllFields()) {
            if (hidden.contains(field.getId())) {
                if (Objects.equals(field.getExtField(), 2) && !Boolean.FALSE.equals(field.getChecked()))
                    CalcFieldValidator.bindAndCollectArguments(field.getOriginName(), ref -> ref, dependencyArguments);
                continue;
            }
            fields.add(field);
            if (field == target) continue;
            if (Objects.equals(field.getExtField(), 3)) {
                if (!validGroup(field)) throw new IllegalArgumentException("invalid_formula");
                continue;
            }
            dependencies(field.getId().toString(), new HashSet<>(), new int[]{0});
        }
        draft.setAllFields(fields);
    }

    private boolean validGroup(DatasetTableFieldDTO field) {
        var source = available.get(field.getOriginName());
        if (source == null || !Objects.equals(source.getExtField(), 0) || !shortText(field.getOtherGroup())
                || field.getGroupList() == null || field.getGroupList().isEmpty() || field.getGroupList().size() > 128) return false;
        int values = 0;
        for (var group : field.getGroupList()) {
            if (group == null || !shortText(group.getName())) return false;
            switch (source.getDeType()) {
                case 0 -> {
                    if (group.getText() == null || group.getText().isEmpty() || (values += group.getText().size()) > 512
                            || !group.getText().stream().allMatch(CalcFieldInputs::shortText)) return false;
                }
                case 1 -> {
                    if (!dateTime(group.getStartTime()) || !dateTime(group.getEndTime())) return false;
                }
                case 2, 3, 4 -> {
                    if (!number(group.getMin()) || !number(group.getMax())
                            || !("le".equals(group.getMinTerm()) || "lt".equals(group.getMinTerm()))
                            || !("le".equals(group.getMaxTerm()) || "lt".equals(group.getMaxTerm()))) return false;
                }
                default -> { return false; }
            }
        }
        return true;
    }

    private static boolean shortText(String value) {
        return value != null && value.length() <= 256 && value.chars().noneMatch(Character::isISOControl);
    }

    private static boolean dateTime(String value) {
        if (value == null || !value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2} [0-9]{2}:[0-9]{2}:[0-9]{2}")) return false;
        try {
            java.time.LocalDateTime.parse(value.replace(' ', 'T'));
            return true;
        } catch (java.time.DateTimeException invalid) { return false; }
    }

    private static boolean number(String value) {
        return value != null && value.matches("-?[0-9]{1,32}(?:\\.[0-9]{1,16})?");
    }

    static Set<String> checkNodes(UnionDTO node, CalcFieldAccess.Grant grant, String sourceType) {
        Set<String> originalOutputs = new TreeSet<>();
        checkNodes(node, grant, sourceType, true, originalOutputs);
        return originalOutputs;
    }

    private static void checkNodes(UnionDTO node, CalcFieldAccess.Grant grant, String sourceType, boolean root,
                                   Set<String> originalOutputs) {
        for (var f : node.getCurrentDsFields()) {
            f.setDataeaseName(grant.aliases().get(f.getId()));
            if (grant.hidden().isEmpty() || !Boolean.TRUE.equals(f.getChecked())) continue;
            // A hidden formula can conflict with either a visible or a hidden output.
            originalOutputs.add(DatasetSqlCompiler.projectedName(f, sourceType, root).toUpperCase(Locale.ROOT));
            if (grant.hidden().contains(f.getId())) f.setChecked(false);
        }
        for (var child : node.getChildrenDs()) checkNodes(child, grant, sourceType, false, originalOutputs);
    }
}

package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.Chart;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Metric;
import io.dataease.chart.util.AuthoringDisplayUnit;

import java.util.*;

/**
 * Optional side-by-side series for a verified, one-row annual source. A repeated
 * field label and its declared display scale provide the only grouping hints.
 * No addition, ratios, hierarchy, or new axis values are inferred.
 */
record NativeMeasureSeries(String title, List<Metric> metrics) {
    private record Family(String suffix, String unit, Boolean points) { }

    static List<NativeMeasureSeries> available(Dataset source, List<Chart> current) {
        var used = new HashSet<String>();
        boolean leading = true;
        for (var c : current) {
            if (!source.id().equals(c.datasetId())) continue;
            if ("indicator".equals(c.type())) {
                if (!leading && c.metrics().size() == 1 && "max".equals(c.metrics().getFirst().aggregation())) continue;
                leading = false;
            }
            c.metrics().forEach(m -> used.add(m.fieldId()));
            c.dimensions().forEach(d -> used.add(d.fieldId()));
        }
        var groups = new LinkedHashMap<Family, List<Metric>>();
        var labels = new HashMap<String, String>();
        for (var f : source.fields()) {
            if (used.contains(f.id()) || !CreationBrief.measure(f) || f.agg() || f.parameterized()
                    || f.name() == null || f.name().length() > 64 || f.deType() != 2 && f.deType() != 3) continue;
            String unit = AuthoringDisplayUnit.declaredUnit(f.name(), "max");
            if (unit == null || unit.isBlank()) continue;
            Boolean points = "%".equals(unit) ? f.percentPoints() : null;
            var value = new Metric(f.id(), "max", unit, points);
            String name = ReferenceMetricCards.label(f, value).strip();
            labels.put(f.id(), name);
            for (int offset = Math.max(2, name.length() - 16); offset < name.length() - 1; offset++) {
                int first = name.codePointAt(offset);
                if (!Character.isLetter(first)) continue;
                // CJK labels often have no spaces between the category and measure.
                boolean ideographic = Character.isIdeographic(first);
                if (!ideographic && (Character.isLetterOrDigit(name.codePointBefore(offset))
                        || name.length() - offset < 4)) continue;
                var family = new Family(name.substring(offset), unit, points);
                groups.computeIfAbsent(family, ignored -> new ArrayList<>()).add(value);
            }
        }
        // Prefer the most specific common heading. Do not turn an arbitrary
        // subset of a long list into an apparent complete ranking.
        var ordered = new ArrayList<>(groups.keySet());
        ordered.sort(Comparator.<Family>comparingInt(key -> key.suffix.length()).reversed());
        var result = new ArrayList<NativeMeasureSeries>();
        for (var family : ordered) {
            var members = groups.get(family).stream().filter(m -> !used.contains(m.fieldId())).toList();
            if (members.size() < 3) continue;
            // A repeated stem with a single varying letter or ordinal is a
            // stronger signal than suffix alone. Do not include an incidental
            // longer subcategory sharing the final words in that family.
            members = aligned(members, labels, family.suffix);
            if (members.size() > 5) continue;
            members.forEach(m -> used.add(m.fieldId()));
            result.add(new NativeMeasureSeries(family.suffix, members));
        }
        return result;
    }

    private static List<Metric> aligned(List<Metric> members, Map<String, String> labels, String suffix) {
        var stems = new LinkedHashMap<String, List<Metric>>();
        for (var metric : members) {
            var full = labels.get(metric.fieldId());
            int end = full.length() - suffix.length();
            if (end <= 1) continue;
            int pivot = full.offsetByCodePoints(end, -1);
            if (pivot == 0) continue;
            stems.computeIfAbsent(full.substring(0, pivot), k -> new ArrayList<>()).add(metric);
        }
        var cohorts = stems.values().stream().filter(s -> s.size() >= 3).toList();
        return cohorts.size() == 1 ? List.copyOf(cohorts.getFirst()) : members;
    }
}

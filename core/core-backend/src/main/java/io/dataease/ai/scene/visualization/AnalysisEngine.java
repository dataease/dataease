package io.dataease.ai.scene.visualization;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Statistics shared by the author and the published reader. Each caller obtains its
 * own authorized aggregates. Never mix observations from two dimensions or scopes.
 */
final class AnalysisEngine {
    private AnalysisEngine() { }

    record Contributor(String label, BigDecimal before, BigDecimal after, BigDecimal difference, String share) { }

    // Empty optional means the series failed to reconcile. A verified, unchanged series
    // can legitimately have no movers. No record in one bucket stays null for display.
    static Optional<List<Contributor>> changes(BigDecimal before, BigDecimal after,
                                               Map<String, BigDecimal> first, Map<String, BigDecimal> last) {
        if (!matches(first, before) || !matches(last, after)) return Optional.empty();
        var net = after.subtract(before);
        var labels = new LinkedHashSet<>(first.keySet());
        labels.addAll(last.keySet());
        var moves = new ArrayList<Contributor>();
        for (String label : labels) {
            var amount = last.getOrDefault(label, BigDecimal.ZERO).subtract(first.getOrDefault(label, BigDecimal.ZERO));
            if (amount.signum() != 0)
                moves.add(new Contributor(label, first.get(label), last.get(label), amount,
                        net.signum() == 0 ? null : percentage(amount, net)));
        }
        moves.sort(Comparator.comparing((Contributor c) -> c.difference().abs()).reversed().thenComparing(Contributor::label));
        // Reserve a place for the largest offset. With zero net movement show both sides
        // and the actual differences without a meaningless percentage of zero.
        int direction = net.signum() < 0 ? -1 : 1;
        var offset = moves.stream().filter(c -> c.difference().signum() != direction).findFirst();
        var result = new ArrayList<Contributor>();
        moves.stream().filter(c -> c.difference().signum() == direction)
                .limit(offset.isPresent() ? 2 : 3).forEach(result::add);
        offset.ifPresent(result::add);
        return Optional.of(List.copyOf(result));
    }

    static boolean matches(Map<String, BigDecimal> members, BigDecimal total) {
        return total != null && !members.isEmpty() && members.values().stream().noneMatch(Objects::isNull)
                && members.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).compareTo(total) == 0;
    }

    static String percentage(BigDecimal numerator, BigDecimal denominator) {
        if (denominator.signum() == 0) return null;
        return numerator.movePointRight(2).divide(denominator, 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}

package com.appds.salesdashboard.analytics;

import com.appds.salesdashboard.model.Sale;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

/**
 * Pure calculations over sales (streams + lambdas). No JavaFX controls here,
 * so the same maths feeds the KPI tiles, the charts and the pivot table.
 */
public final class SalesAnalytics {

    private SalesAnalytics() {   // static helpers only
    }

    /** Year-on-year change between the two most recent years in the data. */
    public record YearOnYear(int year, int previousYear, int units, int previousUnits) {
        public double percent() {
            return previousUnits == 0 ? 0 : 100.0 * (units - previousUnits) / previousUnits;
        }
    }

    /** Sum of Quantity. */
    public static int total(Collection<Sale> sales) {
        return sales.stream().mapToInt(Sale::getQuantity).sum();
    }

    /**
     * Totals grouped by any dimension, e.g. totalsBy(sales, Sale::getRegion)
     * -> {America=…, Asia=…, Europe=…}. TreeMap keeps keys sorted.
     * Like a one-dimensional pivot table (SUM of Quantity BY key).
     */
    public static <K extends Comparable<K>> Map<K, Integer> totalsBy(Collection<Sale> sales, Function<Sale, K> key) {
        return sumBy(sales, key, Sale::getQuantity);
    }

    /** Same as totalsBy, but with any measure - e.g. a what-if projection instead of Quantity. */
    public static <K extends Comparable<K>> Map<K, Integer> sumBy(Collection<Sale> sales, Function<Sale, K> key,
                                                                ToIntFunction<Sale> measure) {
        return sales.stream().collect(
                Collectors.groupingBy(key, TreeMap::new, Collectors.summingInt(measure)));
    }

    /**
     * Two-dimensional pivot: rows x columns -> SUM(Quantity),
     * e.g. pivot(sales, Sale::getRegion, Sale::getYear) -> {Asia={2016=…, 2017=…}, …}.
     * A groupingBy inside a groupingBy.
     */
    public static <R extends Comparable<R>, C extends Comparable<C>> Map<R, Map<C, Integer>> pivot(
            Collection<Sale> sales, Function<Sale, R> rowKey, Function<Sale, C> columnKey) {
        return sales.stream().collect(Collectors.groupingBy(rowKey, TreeMap::new,
                Collectors.groupingBy(columnKey, TreeMap::new, Collectors.summingInt(Sale::getQuantity))));
    }

    /** Latest year vs the one before it; empty if fewer than two years are present. */
    public static Optional<YearOnYear> yearOnYear(Collection<Sale> sales) {
        TreeMap<Integer, Integer> byYear = new TreeMap<>(totalsBy(sales, Sale::getYear));
        if (byYear.size() < 2) {
            return Optional.empty();
        }
        Map.Entry<Integer, Integer> last = byYear.lastEntry();
        Map.Entry<Integer, Integer> previous = byYear.lowerEntry(last.getKey());
        return Optional.of(new YearOnYear(last.getKey(), previous.getKey(), last.getValue(), previous.getValue()));
    }

    /** The key with the largest total, e.g. the best-selling region. */
    public static <K> Optional<Map.Entry<K, Integer>> top(Map<K, Integer> totals) {
        return totals.entrySet().stream().max(Map.Entry.comparingByValue());
    }

    /** Distinct sorted values of a dimension, used to build controls at run time. */
    public static <K extends Comparable<K>> List<K> distinct(Collection<Sale> sales, Function<Sale, K> key) {
        return sales.stream().map(key).distinct().sorted().toList();
    }

    /** "2017 Q3" - sorts correctly as text, so it works as a time-axis category. */
    public static String period(Sale s) {
        return s.getYear() + " Q" + s.getQtr();
    }
}

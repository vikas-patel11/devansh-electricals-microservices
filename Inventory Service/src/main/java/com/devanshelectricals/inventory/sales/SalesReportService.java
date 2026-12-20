package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.inventory.dto.response.SalesDtos.*;
import com.devanshelectricals.inventory.entity.InventoryItem;
import com.devanshelectricals.inventory.enums.SalesChannel;
import com.devanshelectricals.inventory.repository.InventoryItemRepository;
import com.devanshelectricals.inventory.repository.PurchaseRepository;
import com.devanshelectricals.inventory.repository.SaleEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.devanshelectricals.inventory.sales.BusinessClock.HUNDRED;
import static com.devanshelectricals.inventory.sales.BusinessClock.money;

/**
 * Read-only sales analytics over the sales ledger (online + offline), purchases
 * and current stock. Everything is aggregated in the database; Java only
 * reshapes, fills gaps (days/months with no sales) and ranks.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SalesReportService {

    /** Longest range a daily report may cover, to keep responses small. */
    private static final long MAX_DAILY_DAYS = 400;

    private final SaleEntryRepository sales;
    private final PurchaseRepository purchases;
    private final InventoryItemRepository items;

    // ───────────────────────────────────────────────────────────── summary

    public SalesSummary summary(LocalDate from, LocalDate to) {
        checkRange(from, to, Long.MAX_VALUE);
        Map<SalesChannel, Agg> byChannel = new EnumMap<>(SalesChannel.class);
        long orders = 0, bills = 0;
        for (Object[] r : sales.totalsByChannel(from, to)) {
            SalesChannel ch = (SalesChannel) r[0];
            byChannel.put(ch, new Agg(lng(r[1]), dec(r[4]), dec(r[2]), dec(r[3]), dec(r[5]), dec(r[6])));
            if (ch == SalesChannel.ONLINE) orders = Math.max(0, lng(r[7]) - lng(r[9]));
            else bills = Math.max(0, lng(r[8]) - lng(r[10]));
        }
        Agg online = byChannel.getOrDefault(SalesChannel.ONLINE, Agg.EMPTY);
        Agg offline = byChannel.getOrDefault(SalesChannel.OFFLINE, Agg.EMPTY);

        BigDecimal purchaseAmount = BigDecimal.ZERO;
        long purchaseCount = 0, purchasedUnits = 0;
        for (Object[] r : purchases.daily(from, to)) {
            purchaseAmount = purchaseAmount.add(dec(r[1]));
            purchaseCount += lng(r[2]);
            purchasedUnits += lng(r[3]);
        }
        return new SalesSummary(from, to,
                online.totals(orders), offline.totals(bills), online.plus(offline).totals(orders + bills),
                money(purchaseAmount), purchaseCount, purchasedUnits);
    }

    // ───────────────────────────────────────────────────────────── day / month

    /** One row per calendar day in the range (days with no sales are included as zeros). */
    public List<PeriodRow> daily(LocalDate from, LocalDate to) {
        checkRange(from, to, MAX_DAILY_DAYS);
        Map<LocalDate, PeriodAcc> acc = new TreeMap<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) acc.put(d, new PeriodAcc());
        for (Object[] r : sales.daily(from, to)) {
            acc.get((LocalDate) r[0]).add((SalesChannel) r[1], lng(r[2]), dec(r[3]), dec(r[4]), dec(r[5]), dec(r[6]));
        }
        for (Object[] r : purchases.daily(from, to)) {
            acc.get((LocalDate) r[0]).purchase = acc.get((LocalDate) r[0]).purchase.add(dec(r[1]));
        }
        return acc.entrySet().stream().map(e -> e.getValue().row(e.getKey(), null)).toList();
    }

    /** Twelve rows, January to December. */
    public List<PeriodRow> monthly(int year) {
        checkYear(year);
        Map<Integer, PeriodAcc> acc = new TreeMap<>();
        for (int m = 1; m <= 12; m++) acc.put(m, new PeriodAcc());
        for (Object[] r : sales.monthly(year)) {
            acc.get(((Number) r[0]).intValue()).add((SalesChannel) r[1], lng(r[2]), dec(r[3]), dec(r[4]), dec(r[5]), dec(r[6]));
        }
        LocalDate jan1 = LocalDate.of(year, 1, 1);
        for (Object[] r : purchases.daily(jan1, jan1.withDayOfYear(jan1.lengthOfYear()))) {
            PeriodAcc a = acc.get(((LocalDate) r[0]).getMonthValue());
            a.purchase = a.purchase.add(dec(r[1]));
        }
        return acc.entrySet().stream().map(e -> e.getValue().row(null, e.getKey())).toList();
    }

    // ───────────────────────────────────────────────────────────── rankings

    public enum GroupBy { PRODUCT, VARIANT, BRAND, CATEGORY }

    public enum SortBy { UNITS, REVENUE, PROFIT }

    /**
     * Ranking for a date range, best first. VARIANT rows (models) also carry
     * current stock, units purchased in the range, average daily sales and how
     * many days the stock will last at that rate.
     */
    public List<RankingRow> ranking(LocalDate from, LocalDate to, String channel, GroupBy groupBy, SortBy sortBy, int limit) {
        checkRange(from, to, Long.MAX_VALUE);
        var channels = OfflineSaleService.channels(channel);
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        List<RankingRow> rows = switch (groupBy) {
            case PRODUCT -> sales.byProduct(from, to, channels).stream().map(r -> tail(
                    String.valueOf(r[0]), str(r[1]), r[0] == null ? null : ((Number) r[0]).longValue(), null, null, null, null,
                    r, 2)).toList();
            case BRAND -> sales.byBrand(from, to, channels).stream().map(r -> tail(
                    str(r[0]), nameOr(str(r[0]), "(no brand)"), null, null, null, null, null, r, 1)).toList();
            case CATEGORY -> sales.byCategory(from, to, channels).stream().map(r -> tail(
                    str(r[0]), nameOr(str(r[0]), "(no category)"), null, null, null, null, null, r, 1)).toList();
            case VARIANT -> variantRows(from, to, channels, days);
        };
        BigDecimal totalRevenue = rows.stream().map(RankingRow::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
        Comparator<RankingRow> order = switch (sortBy) {
            case UNITS -> Comparator.comparingLong(RankingRow::units).thenComparing(RankingRow::revenue);
            case REVENUE -> Comparator.comparing(RankingRow::revenue).thenComparingLong(RankingRow::units);
            case PROFIT -> Comparator.comparing((RankingRow r) -> r.profit() == null ? BigDecimal.valueOf(Long.MIN_VALUE) : r.profit());
        };
        return rows.stream()
                .sorted(order.reversed())
                .limit(Math.max(1, limit))
                .map(r -> withShare(r, totalRevenue))
                .toList();
    }

    private List<RankingRow> variantRows(LocalDate from, LocalDate to, Collection<SalesChannel> channels, long days) {
        List<Object[]> raw = sales.byVariant(from, to, channels);
        Map<Long, InventoryItem> stock = items.findByVariantIdIn(raw.stream().map(r -> (Long) r[0]).toList())
                .stream().collect(Collectors.toMap(InventoryItem::getVariantId, Function.identity()));
        Map<Long, Long> bought = purchases.unitsByVariant(from, to).stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> lng(r[1])));
        List<RankingRow> rows = new ArrayList<>();
        for (Object[] r : raw) {
            Long variantId = (Long) r[0];
            RankingRow base = tail(String.valueOf(variantId), nameOr(str(r[2]), str(r[1])), (Long) r[5], variantId,
                    str(r[1]), str(r[3]), str(r[4]), r, 6);
            InventoryItem item = stock.get(variantId);
            BigDecimal perDay = BigDecimal.valueOf(base.units()).divide(BigDecimal.valueOf(days), 2, RoundingMode.HALF_UP);
            Integer available = item != null ? item.getAvailableQuantity() : null;
            BigDecimal cover = (available != null && perDay.signum() > 0)
                    ? BigDecimal.valueOf(available).divide(perDay, 1, RoundingMode.HALF_UP) : null;
            rows.add(new RankingRow(base.key(), base.name(), base.productId(), variantId, base.sku(), base.variantLabel(),
                    base.brandName(), base.units(), base.onlineUnits(), base.offlineUnits(), base.revenue(), base.profit(),
                    base.marginPct(), null, bought.getOrDefault(variantId, 0L), available, perDay, cover));
        }
        return rows;
    }

    // ───────────────────────────────────────────────────────────── trends

    /** One product through a year: units and revenue per month, its best/worst month, and which models sold most. */
    public ProductTrend productTrend(Long productId, int year) {
        checkYear(year);
        Map<Integer, MonthPoint> months = new TreeMap<>();
        for (int m = 1; m <= 12; m++) months.put(m, new MonthPoint(m, 0, BigDecimal.ZERO, 0, 0));
        for (Object[] r : sales.productMonthly(year, productId)) {
            int m = ((Number) r[0]).intValue();
            months.put(m, new MonthPoint(m, lng(r[1]), money(dec(r[2])), lng(r[3]), lng(r[4])));
        }
        List<MonthPoint> points = new ArrayList<>(months.values());
        long totalUnits = points.stream().mapToLong(MonthPoint::units).sum();
        BigDecimal totalRevenue = points.stream().map(MonthPoint::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
        Integer best = totalUnits == 0 ? null : points.stream().max(Comparator.comparingLong(MonthPoint::units)).map(MonthPoint::month).orElse(null);
        // Worst = the selling month with fewest units, ignoring months still in the future.
        int lastMonth = year < BusinessClock.today().getYear() ? 12 : BusinessClock.today().getMonthValue();
        Integer worst = totalUnits == 0 ? null : points.stream().filter(p -> p.month() <= lastMonth)
                .min(Comparator.comparingLong(MonthPoint::units)).map(MonthPoint::month).orElse(null);

        LocalDate jan1 = LocalDate.of(year, 1, 1);
        List<ModelPoint> models = sales.productVariants(productId, jan1, jan1.withDayOfYear(jan1.lengthOfYear())).stream()
                .map(r -> new ModelPoint((Long) r[0], str(r[1]), str(r[2]), str(r[3]), lng(r[4]), money(dec(r[5]))))
                .sorted(Comparator.comparingLong(ModelPoint::units).reversed())
                .toList();
        String name = items.findFirstByProductIdAndProductNameIsNotNull(productId)
                .map(InventoryItem::getProductName).orElse(null);
        return new ProductTrend(productId, name, year, points, best, worst, totalUnits, money(totalRevenue), models);
    }

    /** For each month of a year, the top products by units sold. */
    public List<MonthTop> monthlyTop(int year, int perMonth) {
        checkYear(year);
        Map<Integer, List<MonthTopProduct>> byMonth = new TreeMap<>();
        for (int m = 1; m <= 12; m++) byMonth.put(m, new ArrayList<>());
        for (Object[] r : sales.monthlyByProduct(year)) {
            byMonth.get(((Number) r[0]).intValue()).add(new MonthTopProduct(
                    r[1] == null ? null : ((Number) r[1]).longValue(), str(r[2]), lng(r[3]), money(dec(r[4]))));
        }
        return byMonth.entrySet().stream().map(e -> new MonthTop(e.getKey(), e.getValue().stream()
                .filter(p -> p.units() > 0)
                .sorted(Comparator.comparingLong(MonthTopProduct::units).reversed().thenComparing(MonthTopProduct::revenue, Comparator.reverseOrder()))
                .limit(Math.max(1, perMonth))
                .toList())).toList();
    }

    // ───────────────────────────────────────────────────────────── stock insights

    /**
     * What to stock more of and what to stock less of, from the last
     * {@code windowDays} of sales: models that will run out within
     * {@code targetCoverDays} (with a suggested order quantity), and models
     * sitting on the shelf that haven't sold at all.
     */
    public StockInsights insights(int windowDays, int targetCoverDays) {
        if (windowDays < 7 || windowDays > 365) throw new BadRequestException("windowDays must be between 7 and 365");
        if (targetCoverDays < 1 || targetCoverDays > 180) throw new BadRequestException("targetCoverDays must be between 1 and 180");
        LocalDate since = BusinessClock.today().minusDays(windowDays - 1L);
        Map<Long, Long> sold = sales.unitsSoldSince(since).stream().collect(Collectors.toMap(r -> (Long) r[0], r -> lng(r[1])));
        Map<Long, LocalDate> lastSold = sales.lastSaleDates().stream().collect(Collectors.toMap(r -> (Long) r[0], r -> (LocalDate) r[1]));

        List<StockInsight> reorder = new ArrayList<>();
        List<StockInsight> slow = new ArrayList<>();
        BigDecimal slowValue = BigDecimal.ZERO;
        for (InventoryItem i : items.findAll()) {
            if (!i.isActive()) continue;
            long units = Math.max(0, sold.getOrDefault(i.getVariantId(), 0L));
            BigDecimal perDay = BigDecimal.valueOf(units).divide(BigDecimal.valueOf(windowDays), 2, RoundingMode.HALF_UP);
            BigDecimal value = i.getAverageCost() != null ? money(i.getAverageCost().multiply(BigDecimal.valueOf(Math.max(0, i.getAvailableQuantity())))) : null;
            if (units > 0) {
                BigDecimal cover = BigDecimal.valueOf(i.getAvailableQuantity()).divide(perDay.max(new BigDecimal("0.01")), 1, RoundingMode.HALF_UP);
                if (cover.compareTo(BigDecimal.valueOf(targetCoverDays)) < 0) {
                    int need = perDay.multiply(BigDecimal.valueOf(targetCoverDays)).setScale(0, RoundingMode.CEILING).intValue()
                            - i.getAvailableQuantity();
                    reorder.add(insight(i, units, perDay, cover, lastSold.get(i.getVariantId()), value, Math.max(need, 1)));
                }
            } else if (i.getAvailableQuantity() > 0) {
                slow.add(insight(i, 0, BigDecimal.ZERO, null, lastSold.get(i.getVariantId()), value, null));
                if (value != null) slowValue = slowValue.add(value);
            }
        }
        reorder.sort(Comparator.comparing(StockInsight::daysOfCover));
        slow.sort(Comparator.comparing((StockInsight s) -> s.stockValue() == null ? BigDecimal.ZERO : s.stockValue()).reversed()
                .thenComparing(StockInsight::availableQuantity, Comparator.reverseOrder()));
        return new StockInsights(windowDays, targetCoverDays, reorder, slow, money(slowValue));
    }

    // ───────────────────────────────────────────────────────────── helpers

    private static StockInsight insight(InventoryItem i, long units, BigDecimal perDay, BigDecimal cover,
                                        LocalDate lastSoldOn, BigDecimal value, Integer suggested) {
        return new StockInsight(i.getVariantId(), i.getProductId(), i.getSku(), i.getProductName(), i.getVariantLabel(),
                i.getBrandName(), i.getAvailableQuantity(), units, perDay, cover, lastSoldOn, value, suggested);
    }

    /** Builds a ranking row from the common aggregate tail starting at {@code t}: units, total, taxable, cost, costedTaxable, online, offline. */
    private static RankingRow tail(String key, String name, Long productId, Long variantId, String sku, String label,
                                   String brand, Object[] r, int t) {
        long units = lng(r[t]);
        BigDecimal revenue = money(dec(r[t + 1]));
        BigDecimal cost = dec(r[t + 3]);
        BigDecimal costedTaxable = dec(r[t + 4]);
        boolean costKnown = costedTaxable.signum() != 0 || cost.signum() != 0;
        BigDecimal profit = costKnown ? money(costedTaxable.subtract(cost)) : null;
        BigDecimal margin = costKnown && costedTaxable.signum() != 0
                ? profit.multiply(HUNDRED).divide(costedTaxable, 1, RoundingMode.HALF_UP) : null;
        return new RankingRow(key, name, productId, variantId, sku, label, brand, units, lng(r[t + 5]), lng(r[t + 6]),
                revenue, profit, margin, null, null, null, null, null);
    }

    private static RankingRow withShare(RankingRow r, BigDecimal total) {
        BigDecimal share = total.signum() == 0 ? BigDecimal.ZERO
                : r.revenue().multiply(HUNDRED).divide(total, 1, RoundingMode.HALF_UP);
        return new RankingRow(r.key(), r.name(), r.productId(), r.variantId(), r.sku(), r.variantLabel(), r.brandName(),
                r.units(), r.onlineUnits(), r.offlineUnits(), r.revenue(), r.profit(), r.marginPct(), share,
                r.purchasedUnits(), r.availableQuantity(), r.avgDailyUnits(), r.daysOfCover());
    }

    private static void checkRange(LocalDate from, LocalDate to, long maxDays) {
        if (from == null || to == null) throw new BadRequestException("from and to dates are required");
        if (to.isBefore(from)) throw new BadRequestException("'to' must be on or after 'from'");
        if (ChronoUnit.DAYS.between(from, to) + 1 > maxDays) {
            throw new BadRequestException("Date range too long for this report (max " + maxDays + " days)");
        }
    }

    private static void checkYear(int year) {
        if (year < 2000 || year > 2100) throw new BadRequestException("Invalid year");
    }

    private static long lng(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }

    private static BigDecimal dec(Object o) {
        if (o instanceof BigDecimal b) return b;
        if (o instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
        return BigDecimal.ZERO;
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }

    private static String nameOr(String name, String fallback) {
        return name == null || name.isBlank() ? fallback : name;
    }

    /** Running totals for one channel (or both). */
    private record Agg(long units, BigDecimal revenue, BigDecimal taxable, BigDecimal gst, BigDecimal cost, BigDecimal costedTaxable) {
        static final Agg EMPTY = new Agg(0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        Agg plus(Agg o) {
            return new Agg(units + o.units, revenue.add(o.revenue), taxable.add(o.taxable), gst.add(o.gst),
                    cost.add(o.cost), costedTaxable.add(o.costedTaxable));
        }

        ChannelTotals totals(long tickets) {
            BigDecimal profit = money(costedTaxable.subtract(cost));
            BigDecimal coverage = taxable.signum() == 0 ? BigDecimal.ZERO
                    : costedTaxable.multiply(HUNDRED).divide(taxable, 1, RoundingMode.HALF_UP);
            return new ChannelTotals(units, money(revenue), money(taxable), money(gst), money(cost), profit, coverage, tickets);
        }
    }

    /** Accumulates one day or month across both channels. */
    private static final class PeriodAcc {
        long onlineUnits, offlineUnits;
        BigDecimal onlineRevenue = BigDecimal.ZERO, offlineRevenue = BigDecimal.ZERO, profit = BigDecimal.ZERO, purchase = BigDecimal.ZERO;

        void add(SalesChannel ch, long units, BigDecimal revenue, BigDecimal taxable, BigDecimal cost, BigDecimal costedTaxable) {
            if (ch == SalesChannel.ONLINE) {
                onlineUnits += units;
                onlineRevenue = onlineRevenue.add(revenue);
            } else {
                offlineUnits += units;
                offlineRevenue = offlineRevenue.add(revenue);
            }
            profit = profit.add(costedTaxable.subtract(cost));
        }

        PeriodRow row(LocalDate date, Integer month) {
            return new PeriodRow(date, month, onlineUnits, offlineUnits, onlineUnits + offlineUnits,
                    money(onlineRevenue), money(offlineRevenue), money(onlineRevenue.add(offlineRevenue)), money(profit), money(purchase));
        }
    }
}

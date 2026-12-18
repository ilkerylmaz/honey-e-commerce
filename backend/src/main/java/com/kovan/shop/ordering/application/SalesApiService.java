package com.kovan.shop.ordering.application;

import com.kovan.shop.common.domain.ShopTime;
import com.kovan.shop.ordering.OrderStatus;
import com.kovan.shop.ordering.SalesApi;
import com.kovan.shop.ordering.SalesOverview;
import com.kovan.shop.ordering.SalesOverview.DailyRevenue;
import com.kovan.shop.ordering.SalesOverview.Period;
import com.kovan.shop.ordering.SalesOverview.StatusCount;
import com.kovan.shop.ordering.infrastructure.SalesQueries;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** {@link SalesApi}: fills the gaps the queries leave and adds the days up to periods. */
@Service
class SalesApiService implements SalesApi {

    private static final int DAYS = 30;
    private static final int TOP_VARIANTS = 5;
    private static final int RECENT_ORDERS = 10;

    private final SalesQueries queries;
    private final Clock clock;

    SalesApiService(SalesQueries queries, Clock clock) {
        this.queries = queries;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public SalesOverview overview() {
        LocalDate today = LocalDate.ofInstant(clock.instant(), ShopTime.ZONE);
        LocalDate first = today.minusDays(DAYS - 1);
        List<DailyRevenue> days = everyDay(first, today);
        return new SalesOverview(
                lastDays(days, 1),
                lastDays(days, 7),
                lastDays(days, DAYS),
                days,
                everyStatus(first, today),
                queries.attention(),
                queries.topVariants(first, today, TOP_VARIANTS),
                queries.recentOrders(RECENT_ORDERS));
    }

    private List<DailyRevenue> everyDay(LocalDate first, LocalDate today) {
        Map<LocalDate, DailyRevenue> sold = queries.dailyRevenue(first, today).stream()
                .collect(Collectors.toMap(DailyRevenue::day, Function.identity()));
        return first.datesUntil(today.plusDays(1))
                .map(day -> sold.getOrDefault(day, new DailyRevenue(day, BigDecimal.ZERO, 0)))
                .toList();
    }

    private List<StatusCount> everyStatus(LocalDate first, LocalDate today) {
        Map<OrderStatus, Integer> counts = queries.statusCounts(first, today).stream()
                .collect(Collectors.toMap(StatusCount::status, StatusCount::count));
        return Arrays.stream(OrderStatus.values())
                .map(status -> new StatusCount(status, counts.getOrDefault(status, 0)))
                .toList();
    }

    /** From the same days the chart shows, so that the two always agree. */
    private static Period lastDays(List<DailyRevenue> days, int count) {
        List<DailyRevenue> period = days.subList(days.size() - count, days.size());
        BigDecimal revenue = period.stream().map(DailyRevenue::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
        int orders = period.stream().mapToInt(DailyRevenue::orderCount).sum();
        return new Period(
                revenue,
                orders,
                orders == 0 ? null : revenue.divide(BigDecimal.valueOf(orders), 2, RoundingMode.HALF_UP));
    }
}

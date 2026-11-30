package josef.marketwatch.service;

import josef.marketwatch.dto.SentimentDtos.BreadthRow;
import josef.marketwatch.dto.SentimentDtos.FillResponse;
import josef.marketwatch.dto.SentimentDtos.RateLimitStatus;
import josef.marketwatch.dto.SentimentDtos.SentimentPageData;
import josef.marketwatch.model.AppState;
import josef.marketwatch.model.MarketBreadth;
import josef.marketwatch.repository.AppStateRepository;
import josef.marketwatch.repository.MarketBreadthRepository;
import josef.marketwatch.repository.StockTickerRepository;
import josef.marketwatch.service.MassiveClient.GroupedBar;
import josef.marketwatch.service.MassiveClient.RateLimitExceededException;
import josef.marketwatch.service.MassiveClient.TickersPage;
import josef.marketwatch.service.RateLimitService.WindowStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SentimentService {

    private static final ZoneId NY_ZONE = ZoneId.of("America/New_York");
    private static final String STATE_TICKERS_SYNCED = "tickers_synced";
    private static final String STATE_TICKERS_NEXT_URL = "tickers_next_url";
    private static final int DEFAULT_DISPLAY_LIMIT = 90;
    private static final long MAX_TRADING_DAYS_HISTORY = 400;

    private static final String BREADTH_CALC_SQL = """
        WITH recent_dates AS (
            SELECT trade_date,
                   ROW_NUMBER() OVER (ORDER BY trade_date DESC) AS rn
            FROM market_breadth
            WHERE has_data = true AND trade_date <= ?
            ORDER BY trade_date DESC
            LIMIT 200
        ),
        bars AS (
            SELECT b.ticker, b.close_price, d.rn
            FROM daily_bars b
            JOIN recent_dates d ON b.trade_date = d.trade_date
        ),
        agg AS (
            SELECT ticker,
                   MAX(CASE WHEN rn = 1 THEN close_price END) AS cur_close,
                   COUNT(*) FILTER (WHERE rn <= 10) AS cnt10,
                   AVG(close_price) FILTER (WHERE rn <= 10) AS sma10,
                   COUNT(*) FILTER (WHERE rn <= 20) AS cnt20,
                   AVG(close_price) FILTER (WHERE rn <= 20) AS sma20,
                   COUNT(*) FILTER (WHERE rn <= 50) AS cnt50,
                   AVG(close_price) FILTER (WHERE rn <= 50) AS sma50,
                   COUNT(*) FILTER (WHERE rn <= 200) AS cnt200,
                   AVG(close_price) FILTER (WHERE rn <= 200) AS sma200
            FROM bars
            GROUP BY ticker
        )
        SELECT
            COALESCE(COUNT(*) FILTER (WHERE cur_close IS NOT NULL AND cnt10 = 10), 0) AS total10,
            COALESCE(COUNT(*) FILTER (WHERE cur_close IS NOT NULL AND cnt10 = 10 AND cur_close > sma10), 0) AS above10,
            COALESCE(COUNT(*) FILTER (WHERE cur_close IS NOT NULL AND cnt20 = 20), 0) AS total20,
            COALESCE(COUNT(*) FILTER (WHERE cur_close IS NOT NULL AND cnt20 = 20 AND cur_close > sma20), 0) AS above20,
            COALESCE(COUNT(*) FILTER (WHERE cur_close IS NOT NULL AND cnt50 = 50), 0) AS total50,
            COALESCE(COUNT(*) FILTER (WHERE cur_close IS NOT NULL AND cnt50 = 50 AND cur_close > sma50), 0) AS above50,
            COALESCE(COUNT(*) FILTER (WHERE cur_close IS NOT NULL AND cnt200 = 200), 0) AS total200,
            COALESCE(COUNT(*) FILTER (WHERE cur_close IS NOT NULL AND cnt200 = 200 AND cur_close > sma200), 0) AS above200
        FROM agg
        """;

    private final MassiveClient massiveClient;
    private final RateLimitService rateLimitService;
    private final StockTickerRepository stockTickerRepository;
    private final MarketBreadthRepository marketBreadthRepository;
    private final AppStateRepository appStateRepository;
    private final JdbcTemplate jdbcTemplate;

    public SentimentPageData getPageData(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        return new SentimentPageData(buildRateLimitStatus(), loadRows(safeLimit));
    }

    public synchronized FillResponse fillNew(int limit) {
        return executeFill(true, limit);
    }

    public synchronized FillResponse fillOld(int limit) {
        return executeFill(false, limit);
    }

    private FillResponse executeFill(boolean forwardNew, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 500));
        WindowStatus window = rateLimitService.getWindowStatus();
        if (window.remainingCalls() == 0) {
            return new FillResponse(
                0,
                0,
                "Rate limit reached. Next call available in " + window.secondsUntilNextCall() + "s.",
                buildRateLimitStatus(),
                loadRows(safeLimit)
            );
        }

        int callsMade = 0;
        int daysFetched = 0;
        Set<LocalDate> datesToRecompute = new LinkedHashSet<>();

        try {
            if (!isTickersSynced()) {
                int tickerCalls = syncTickers(window.remainingCalls());
                callsMade += tickerCalls;
                if (!isTickersSynced()) {
                    return new FillResponse(
                        callsMade,
                        0,
                        "Synced part of US stock ticker list (" + stockTickerRepository.count() + " tickers so far). Wait for cooldown to finish.",
                        buildRateLimitStatus(),
                        loadRows(safeLimit)
                    );
                }
            }

            int remaining = rateLimitService.getWindowStatus().remainingCalls();
            if (remaining > 0) {
                Set<String> csTickers = loadCommonStockSet();
                LocalDate latestMarketDay = onOrBeforeWeekday(LocalDate.now(NY_ZONE).minusDays(1));
                LocalDate minHistoryDay = LocalDate.now(NY_ZONE).minusYears(2).plusDays(1);

                if (forwardNew) {
                    LocalDate maxDbDate = marketBreadthRepository.findMaxTradeDate().orElse(null);
                    LocalDate cursor = (maxDbDate == null) ? latestMarketDay : nextWeekday(maxDbDate);

                    if (cursor.isAfter(latestMarketDay)) {
                        String msg = callsMade > 0
                            ? "Ticker list synced. Up to date."
                            : "Up to date.";
                        return new FillResponse(callsMade, 0, msg, buildRateLimitStatus(), loadRows(safeLimit));
                    }

                    while (!cursor.isAfter(latestMarketDay) && remaining > 0) {
                        boolean hasData = fetchAndStoreDay(cursor, csTickers);
                        callsMade++;
                        remaining--;
                        if (hasData) {
                            daysFetched++;
                            datesToRecompute.add(cursor);
                        }
                        cursor = nextWeekday(cursor);
                    }
                } else {
                    long currentDays = countTradingDays();
                    if (currentDays >= MAX_TRADING_DAYS_HISTORY) {
                        return new FillResponse(
                            callsMade,
                            0,
                            "History full (" + MAX_TRADING_DAYS_HISTORY + " days).",
                            buildRateLimitStatus(),
                            loadRows(safeLimit)
                        );
                    }

                    LocalDate minDbDate = marketBreadthRepository.findMinTradeDate().orElse(null);
                    LocalDate cursor = (minDbDate == null) ? latestMarketDay : previousWeekday(minDbDate);

                    if (cursor.isBefore(minHistoryDay)) {
                        return new FillResponse(
                            callsMade,
                            0,
                            "Reached the 2-year free-tier history limit.",
                            buildRateLimitStatus(),
                            loadRows(safeLimit)
                        );
                    }

                    while (currentDays < MAX_TRADING_DAYS_HISTORY && !cursor.isBefore(minHistoryDay) && remaining > 0) {
                        boolean hasData = fetchAndStoreDay(cursor, csTickers);
                        callsMade++;
                        remaining--;
                        if (hasData) {
                            daysFetched++;
                            currentDays++;
                            datesToRecompute.add(cursor);
                        }
                        cursor = previousWeekday(cursor);
                    }
                }
            }
        } catch (RateLimitExceededException e) {
            rateLimitService.recordRateLimitHit();
            recomputePendingBreadth(datesToRecompute);
        if (forwardNew && daysFetched > 0) {
            pruneOldestBeyondLimit();
        }
            return new FillResponse(
                callsMade,
                daysFetched,
                "Massive API returned 429 rate limit. Cooldown started.",
                buildRateLimitStatus(),
                loadRows(safeLimit)
            );
        }

        recomputePendingBreadth(datesToRecompute);
        if (forwardNew && daysFetched > 0) {
            pruneOldestBeyondLimit();
        }

        String message = daysFetched > 0
            ? "Fetched " + daysFetched + " trading day(s) using " + callsMade + " API call(s)."
            : "Used " + callsMade + " API call(s) (skipped holiday/empty market day).";

        return new FillResponse(
            callsMade,
            daysFetched,
            message,
            buildRateLimitStatus(),
            loadRows(safeLimit)
        );
    }

    private boolean fetchAndStoreDay(LocalDate date, Set<String> csTickers) {
        List<GroupedBar> bars = massiveClient.fetchGroupedDailyBars(date);
        rateLimitService.recordCall();

        List<GroupedBar> filtered = bars.stream()
            .filter(b -> b.T() != null && csTickers.contains(b.T()) && b.c() > 0)
            .toList();

        MarketBreadth breadth = new MarketBreadth();
        breadth.setTradeDate(date);
        breadth.setHasData(!filtered.isEmpty());
        marketBreadthRepository.save(breadth);

        if (filtered.isEmpty()) {
            return false;
        }

        jdbcTemplate.batchUpdate(
            "INSERT INTO daily_bars (ticker, trade_date, close_price) VALUES (?, ?, ?) ON CONFLICT (ticker, trade_date) DO NOTHING",
            filtered,
            1000,
            (ps, bar) -> {
                ps.setString(1, bar.T());
                ps.setDate(2, Date.valueOf(date));
                ps.setDouble(3, bar.c());
            }
        );
        return true;
    }

    private void recomputePendingBreadth(Set<LocalDate> newlyAddedDates) {
        Set<LocalDate> toCompute = new LinkedHashSet<>(newlyAddedDates);
        marketBreadthRepository.findByHasDataTrueAndTotalStocks200OrderByTradeDateAsc(0)
            .forEach(m -> toCompute.add(m.getTradeDate()));

        for (LocalDate date : toCompute) {
            computeAndSaveBreadth(date);
        }
    }

    private void computeAndSaveBreadth(LocalDate date) {
        Map<String, Object> row = jdbcTemplate.queryForMap(BREADTH_CALC_SQL, Date.valueOf(date));

        MarketBreadth breadth = marketBreadthRepository.findById(date).orElseGet(() -> {
            MarketBreadth b = new MarketBreadth();
            b.setTradeDate(date);
            b.setHasData(true);
            return b;
        });

        breadth.setTotalStocks10(((Number) row.get("total10")).intValue());
        breadth.setAbove10(((Number) row.get("above10")).intValue());
        breadth.setTotalStocks20(((Number) row.get("total20")).intValue());
        breadth.setAbove20(((Number) row.get("above20")).intValue());
        breadth.setTotalStocks50(((Number) row.get("total50")).intValue());
        breadth.setAbove50(((Number) row.get("above50")).intValue());
        breadth.setTotalStocks200(((Number) row.get("total200")).intValue());
        breadth.setAbove200(((Number) row.get("above200")).intValue());

        marketBreadthRepository.save(breadth);
    }

    private int syncTickers(int maxCalls) {
        int calls = 0;
        while (calls < maxCalls && !isTickersSynced()) {
            String nextUrl = appStateRepository.findById(STATE_TICKERS_NEXT_URL)
                .map(AppState::getStateValue)
                .orElse(null);

            TickersPage page = massiveClient.fetchCommonStocksPage(nextUrl);
            rateLimitService.recordCall();
            calls++;

            if (!page.tickers().isEmpty()) {
                jdbcTemplate.batchUpdate(
                    "INSERT INTO stock_tickers (ticker) VALUES (?) ON CONFLICT DO NOTHING",
                    page.tickers(),
                    1000,
                    (ps, ticker) -> ps.setString(1, ticker)
                );
            }

            if (page.nextUrl() == null || page.nextUrl().isBlank()) {
                appStateRepository.save(new AppState(STATE_TICKERS_SYNCED, "true"));
                appStateRepository.deleteById(STATE_TICKERS_NEXT_URL);
            } else {
                appStateRepository.save(new AppState(STATE_TICKERS_NEXT_URL, page.nextUrl()));
            }
        }
        return calls;
    }

    private boolean isTickersSynced() {
        return appStateRepository.findById(STATE_TICKERS_SYNCED)
            .map(s -> "true".equals(s.getStateValue()))
            .orElse(false);
    }

    private Set<String> loadCommonStockSet() {
        List<String> tickers = jdbcTemplate.queryForList("SELECT ticker FROM stock_tickers", String.class);
        return new HashSet<>(tickers);
    }

    private void pruneOldestBeyondLimit() {
        List<LocalDate> excessDates = jdbcTemplate.queryForList(
            """
            SELECT trade_date
            FROM market_breadth
            WHERE has_data = true
            ORDER BY trade_date DESC
            OFFSET ?
            """,
            LocalDate.class,
            MAX_TRADING_DAYS_HISTORY
        );
        if (excessDates.isEmpty()) {
            return;
        }
        LocalDate oldestKept = jdbcTemplate.queryForObject(
            """
            SELECT MIN(trade_date) FROM (
                SELECT trade_date
                FROM market_breadth
                WHERE has_data = true
                ORDER BY trade_date DESC
                LIMIT ?
            ) t
            """,
            LocalDate.class,
            MAX_TRADING_DAYS_HISTORY
        );
        if (oldestKept != null) {
            jdbcTemplate.update("DELETE FROM daily_bars WHERE trade_date < ?", Date.valueOf(oldestKept));
            jdbcTemplate.update("DELETE FROM market_breadth WHERE trade_date < ?", Date.valueOf(oldestKept));
        }
    }

    private long countTradingDays() {
        Long daysCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM market_breadth WHERE has_data = true",
            Long.class
        );
        return daysCount != null ? daysCount : 0L;
    }

    private RateLimitStatus buildRateLimitStatus() {
        WindowStatus window = rateLimitService.getWindowStatus();
        long daysCount = countTradingDays();
        LocalDate oldest = jdbcTemplate.queryForObject(
            "SELECT MIN(trade_date) FROM market_breadth WHERE has_data = true",
            LocalDate.class
        );
        LocalDate newest = jdbcTemplate.queryForObject(
            "SELECT MAX(trade_date) FROM market_breadth WHERE has_data = true",
            LocalDate.class
        );
        Long lastFetchCount = 0L;
        if (newest != null) {
            Long cnt = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM daily_bars WHERE trade_date = ?",
                Long.class,
                Date.valueOf(newest)
            );
            lastFetchCount = cnt != null ? cnt : 0L;
        }
        return new RateLimitStatus(
            window.remainingCalls(),
            window.maxCallsPerMinute(),
            window.secondsUntilNextCall(),
            isTickersSynced(),
            lastFetchCount,
            oldest,
            newest,
            daysCount
        );
    }

    private List<BreadthRow> loadRows(int limit) {
        return marketBreadthRepository.findByHasDataTrueOrderByTradeDateDesc(PageRequest.of(0, limit))
            .stream()
            .map(m -> new BreadthRow(
                m.getTradeDate(),
                m.getTotalStocks10(),
                m.getAbove10(),
                m.getTotalStocks20(),
                m.getAbove20(),
                m.getTotalStocks50(),
                m.getAbove50(),
                m.getTotalStocks200(),
                m.getAbove200()
            ))
            .toList();
    }

    private static LocalDate onOrBeforeWeekday(LocalDate date) {
        LocalDate d = date;
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            d = d.minusDays(1);
        }
        return d;
    }

    private static LocalDate previousWeekday(LocalDate date) {
        return onOrBeforeWeekday(date.minusDays(1));
    }

    private static LocalDate nextWeekday(LocalDate date) {
        LocalDate d = date.plusDays(1);
        while (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            d = d.plusDays(1);
        }
        return d;
    }
}

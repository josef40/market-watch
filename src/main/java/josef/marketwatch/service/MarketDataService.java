package josef.marketwatch.service;

import josef.marketwatch.dto.MarketDtos.MarketChartsResponse;
import josef.marketwatch.dto.MarketDtos.OhlcvBar;
import josef.marketwatch.dto.MarketDtos.TickerSeries;
import josef.marketwatch.model.EtfDailyBar;
import josef.marketwatch.repository.EtfDailyBarRepository;
import josef.marketwatch.service.TwelveDataClient.DailyOhlcv;
import josef.marketwatch.service.TwelveDataClient.RateLimitExceededException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class MarketDataService {

    private static final ZoneId NY_ZONE = ZoneId.of("America/New_York");
    private static final int MAX_CALLS_PER_MINUTE = 8;
    private static final int WINDOW_SECONDS = 61;
    private static final int INITIAL_OUTPUT_SIZE = 250;
    private static final int INCREMENTAL_OUTPUT_SIZE = 30;

    private final EtfDailyBarRepository barRepository;
    private final TwelveDataClient twelveDataClient;
    private final JdbcTemplate jdbcTemplate;

    private final Deque<Instant> callTimestamps = new ArrayDeque<>();

    public MarketChartsResponse getCharts(List<String> rawSymbols, int days) {
        List<String> symbols = normalizeSymbols(rawSymbols);
        int safeDays = clampDays(days);
        LocalDate targetMarketDay = latestCompletedMarketDay();

        Map<String, TickerSeries> seriesMap = buildSeriesMap(symbols, safeDays);
        List<String> stale = findStaleSymbols(symbols, targetMarketDay);
        RateWindow rate = getRateWindow();

        String message = stale.isEmpty()
            ? "Up to date."
            : stale.size() + " symbol(s) need sync.";

        return new MarketChartsResponse(
            seriesMap,
            stale,
            rate.remainingCalls(),
            MAX_CALLS_PER_MINUTE,
            rate.secondsUntilNextCall(),
            message
        );
    }

    public synchronized MarketChartsResponse syncSymbols(List<String> rawSymbols, int days) {
        List<String> symbols = normalizeSymbols(rawSymbols);
        int safeDays = clampDays(days);
        LocalDate targetMarketDay = latestCompletedMarketDay();

        List<String> stale = findStaleSymbols(symbols, targetMarketDay);
        if (stale.isEmpty()) {
            RateWindow rate = getRateWindow();
            return new MarketChartsResponse(
                buildSeriesMap(symbols, safeDays),
                List.of(),
                rate.remainingCalls(),
                MAX_CALLS_PER_MINUTE,
                rate.secondsUntilNextCall(),
                "All symbols are already up to date."
            );
        }

        int syncedCount = 0;
        boolean hitRateLimit = false;
        String errorMsg = null;

        for (String symbol : stale) {
            if (getRateWindow().remainingCalls() <= 0) {
                hitRateLimit = true;
                break;
            }

            try {
                LocalDate maxDate = barRepository.findMaxTradeDateByTicker(symbol).orElse(null);
                int outputSize = (maxDate == null) ? INITIAL_OUTPUT_SIZE : INCREMENTAL_OUTPUT_SIZE;

                recordCall();
                List<DailyOhlcv> bars = twelveDataClient.fetchDailyTimeSeries(symbol, outputSize);
                if (!bars.isEmpty()) {
                    upsertBars(symbol, bars);
                }
                syncedCount++;
            } catch (RateLimitExceededException e) {
                markRateLimitExhausted();
                hitRateLimit = true;
                break;
            } catch (Exception e) {
                errorMsg = e.getMessage();
            }
        }

        List<String> remainingStale = findStaleSymbols(symbols, targetMarketDay);
        RateWindow rate = getRateWindow();

        String message;
        if (errorMsg != null && syncedCount == 0) {
            message = "Sync error: " + errorMsg;
        } else if (hitRateLimit && !remainingStale.isEmpty()) {
            message = "Synced " + syncedCount + " symbol(s). Rate limit reached (" + remainingStale.size()
                + " remaining) — next batch available in " + rate.secondsUntilNextCall() + "s.";
        } else if (remainingStale.isEmpty()) {
            message = syncedCount > 0
                ? "Synced " + syncedCount + " symbol(s). Up to date."
                : "Up to date.";
        } else {
            message = "Synced " + syncedCount + " symbol(s). " + remainingStale.size() + " remaining.";
        }

        return new MarketChartsResponse(
            buildSeriesMap(symbols, safeDays),
            remainingStale,
            rate.remainingCalls(),
            MAX_CALLS_PER_MINUTE,
            rate.secondsUntilNextCall(),
            message
        );
    }

    private Map<String, TickerSeries> buildSeriesMap(List<String> symbols, int days) {
        Map<String, TickerSeries> result = new LinkedHashMap<>();
        for (String symbol : symbols) {
            List<EtfDailyBar> allBars = barRepository.findByTickerOrderByTradeDateAsc(symbol);
            int fromIdx = Math.max(0, allBars.size() - days);
            List<EtfDailyBar> sliced = allBars.subList(fromIdx, allBars.size());

            List<OhlcvBar> ohlcv = sliced.stream()
                .map(b -> new OhlcvBar(
                    b.getTradeDate().toString(),
                    b.getOpenPrice(),
                    b.getHighPrice(),
                    b.getLowPrice(),
                    b.getClosePrice(),
                    b.getVolume()
                ))
                .toList();

            Double latestClose = null;
            Double changePercent = null;
            String lastDate = null;

            if (!sliced.isEmpty()) {
                EtfDailyBar last = sliced.getLast();
                latestClose = last.getClosePrice();
                lastDate = last.getTradeDate().toString();
                if (sliced.size() >= 2) {
                    double prevClose = sliced.get(sliced.size() - 2).getClosePrice();
                    if (prevClose > 0) {
                        changePercent = ((latestClose - prevClose) / prevClose) * 100.0;
                    }
                }
            }

            result.put(symbol, new TickerSeries(symbol, ohlcv, latestClose, changePercent, lastDate));
        }
        return result;
    }

    private List<String> findStaleSymbols(List<String> symbols, LocalDate targetMarketDay) {
        List<String> stale = new ArrayList<>();
        for (String symbol : symbols) {
            LocalDate maxDate = barRepository.findMaxTradeDateByTicker(symbol).orElse(null);
            if (maxDate == null || maxDate.isBefore(targetMarketDay)) {
                stale.add(symbol);
            }
        }
        return stale;
    }

    private void upsertBars(String symbol, List<DailyOhlcv> bars) {
        jdbcTemplate.batchUpdate(
            """
            INSERT INTO etf_daily_bars (ticker, trade_date, open_price, high_price, low_price, close_price, volume)
            VALUES (?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (ticker, trade_date) DO UPDATE SET
                open_price = EXCLUDED.open_price,
                high_price = EXCLUDED.high_price,
                low_price = EXCLUDED.low_price,
                close_price = EXCLUDED.close_price,
                volume = EXCLUDED.volume
            """,
            bars,
            500,
            (ps, bar) -> {
                ps.setString(1, symbol);
                ps.setDate(2, Date.valueOf(bar.date()));
                ps.setDouble(3, bar.open());
                ps.setDouble(4, bar.high());
                ps.setDouble(5, bar.low());
                ps.setDouble(6, bar.close());
                ps.setLong(7, bar.volume());
            }
        );
    }

    private synchronized void recordCall() {
        pruneExpiredCalls(Instant.now());
        callTimestamps.addLast(Instant.now());
    }

    private synchronized void markRateLimitExhausted() {
        Instant now = Instant.now();
        pruneExpiredCalls(now);
        while (callTimestamps.size() < MAX_CALLS_PER_MINUTE) {
            callTimestamps.addLast(now);
        }
    }

    private synchronized RateWindow getRateWindow() {
        Instant now = Instant.now();
        pruneExpiredCalls(now);
        int remaining = Math.max(0, MAX_CALLS_PER_MINUTE - callTimestamps.size());
        long secondsUntilNext = 0;
        if (remaining == 0 && !callTimestamps.isEmpty()) {
            long elapsed = Duration.between(callTimestamps.peekFirst(), now).getSeconds();
            secondsUntilNext = Math.max(1, WINDOW_SECONDS - elapsed);
        }
        return new RateWindow(remaining, secondsUntilNext);
    }

    private void pruneExpiredCalls(Instant now) {
        Instant cutoff = now.minusSeconds(WINDOW_SECONDS);
        while (!callTimestamps.isEmpty() && callTimestamps.peekFirst().isBefore(cutoff)) {
            callTimestamps.removeFirst();
        }
    }

    private static List<String> normalizeSymbols(List<String> rawSymbols) {
        if (rawSymbols == null) return List.of();
        return rawSymbols.stream()
            .filter(s -> s != null && !s.isBlank())
            .map(s -> s.trim().toUpperCase())
            .filter(s -> s.length() <= 16 && s.matches("[A-Z0-9.\\-]+"))
            .distinct()
            .toList();
    }

    private static int clampDays(int days) {
        return Math.max(10, Math.min(days, 250));
    }

    private static LocalDate latestCompletedMarketDay() {
        ZonedDateTime nyNow = ZonedDateTime.now(NY_ZONE);
        LocalDate base = nyNow.getHour() >= 17
            ? nyNow.toLocalDate()
            : nyNow.toLocalDate().minusDays(1);
        while (base.getDayOfWeek() == DayOfWeek.SATURDAY || base.getDayOfWeek() == DayOfWeek.SUNDAY) {
            base = base.minusDays(1);
        }
        return base;
    }

    private record RateWindow(int remainingCalls, long secondsUntilNextCall) {}
}

package josef.marketwatch.dto;

import java.time.LocalDate;
import java.util.List;

public class SentimentDtos {

    public record RateLimitStatus(
        int remainingCalls,
        int maxCallsPerMinute,
        long secondsUntilNextCall,
        boolean tickersSynced,
        long totalTrackedTickers,
        LocalDate oldestDate,
        LocalDate newestDate,
        long tradingDaysCount
    ) {}

    public record BreadthRow(
        LocalDate date,
        int total10,
        int above10,
        int total20,
        int above20,
        int total50,
        int above50,
        int total200,
        int above200
    ) {}

    public record SentimentPageData(
        RateLimitStatus rateLimit,
        List<BreadthRow> rows
    ) {}

    public record FillResponse(
        int callsMade,
        int daysFetched,
        String message,
        RateLimitStatus rateLimit,
        List<BreadthRow> rows
    ) {}
}

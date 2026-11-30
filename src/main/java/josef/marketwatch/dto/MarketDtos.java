package josef.marketwatch.dto;

import java.util.List;
import java.util.Map;

public final class MarketDtos {

    private MarketDtos() {}

    public record OhlcvBar(
        String time,
        double open,
        double high,
        double low,
        double close,
        long volume
    ) {}

    public record TickerSeries(
        String symbol,
        List<OhlcvBar> bars,
        Double latestClose,
        Double changePercent,
        String lastDate
    ) {}

    public record MarketChartsResponse(
        Map<String, TickerSeries> series,
        List<String> staleSymbols,
        int remainingCalls,
        int maxCallsPerMinute,
        long secondsUntilNextCall,
        String message
    ) {}
}

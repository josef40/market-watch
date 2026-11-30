package josef.marketwatch.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

@Service
public class TwelveDataClient {

    private final RestClient restClient;
    private final String apiKey;

    public TwelveDataClient(@Value("${twelvedata.api.key:}") String apiKey) {
        this.restClient = RestClient.create();
        this.apiKey = apiKey;
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    public List<DailyOhlcv> fetchDailyTimeSeries(String symbol, int outputsize) {
        if (!hasApiKey()) {
            throw new IllegalStateException("TWELVEDATA_API_KEY is not configured.");
        }

        String url = "https://api.twelvedata.com/time_series?symbol=" + symbol
            + "&interval=1day&outputsize=" + outputsize
            + "&apikey=" + apiKey;

        try {
            TimeSeriesResponse response = restClient.get()
                .uri(url)
                .retrieve()
                .body(TimeSeriesResponse.class);

            if (response == null) {
                return Collections.emptyList();
            }
            if ("error".equalsIgnoreCase(response.status())) {
                if (response.code() != null && response.code() == 429) {
                    throw new RateLimitExceededException(
                        response.message() != null ? response.message() : "Twelve Data rate limit exceeded"
                    );
                }
                throw new IllegalStateException(
                    response.message() != null ? response.message() : "Twelve Data API error for " + symbol
                );
            }
            if (response.values() == null) {
                return Collections.emptyList();
            }

            return response.values().stream()
                .filter(v -> v.datetime() != null && v.open() != null && v.high() != null
                    && v.low() != null && v.close() != null)
                .map(v -> new DailyOhlcv(
                    LocalDate.parse(v.datetime().substring(0, 10)),
                    Double.parseDouble(v.open()),
                    Double.parseDouble(v.high()),
                    Double.parseDouble(v.low()),
                    Double.parseDouble(v.close()),
                    v.volume() != null && !v.volume().isBlank() ? Long.parseLong(v.volume()) : 0L
                ))
                .toList();
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new RateLimitExceededException("Twelve Data rate limit exceeded (429)", e);
        }
    }

    public record DailyOhlcv(
        LocalDate date,
        double open,
        double high,
        double low,
        double close,
        long volume
    ) {}

    public record TimeSeriesResponse(
        String status,
        Integer code,
        String message,
        List<TimeSeriesValue> values
    ) {}

    public record TimeSeriesValue(
        String datetime,
        String open,
        String high,
        String low,
        String close,
        String volume
    ) {}

    public static class RateLimitExceededException extends RuntimeException {
        public RateLimitExceededException(String message) {
            super(message);
        }

        public RateLimitExceededException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

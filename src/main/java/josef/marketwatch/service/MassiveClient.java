package josef.marketwatch.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

@Service
public class MassiveClient {

    private final RestClient restClient;
    private final String apiKey;

    public MassiveClient(@Value("${massive.api.key:}") String apiKey) {
        this.restClient = RestClient.create();
        this.apiKey = apiKey;
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    public TickersPage fetchCommonStocksPage(String nextUrl) {
        ensureApiKey();
        String url;
        if (nextUrl == null || nextUrl.isBlank()) {
            url = "https://api.massive.com/v3/reference/tickers?type=CS&market=stocks&active=true&limit=1000&apiKey=" + apiKey;
        } else {
            url = nextUrl.contains("apiKey=")
                ? nextUrl
                : nextUrl + (nextUrl.contains("?") ? "&" : "?") + "apiKey=" + apiKey;
        }

        try {
            MassiveTickersResponse response = restClient.get()
                .uri(url)
                .retrieve()
                .body(MassiveTickersResponse.class);

            if (response == null || response.results() == null) {
                return new TickersPage(Collections.emptyList(), null);
            }
            List<String> tickers = response.results().stream()
                .map(TickerItem::ticker)
                .filter(t -> t != null && !t.isBlank() && t.length() <= 16)
                .toList();
            return new TickersPage(tickers, response.next_url());
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new RateLimitExceededException("Massive API rate limit exceeded (429)", e);
        }
    }

    public List<GroupedBar> fetchGroupedDailyBars(LocalDate date) {
        ensureApiKey();
        String url = "https://api.massive.com/v2/aggs/grouped/locale/us/market/stocks/"
            + date + "?adjusted=true&apiKey=" + apiKey;

        try {
            MassiveGroupedResponse response = restClient.get()
                .uri(url)
                .retrieve()
                .body(MassiveGroupedResponse.class);

            if (response == null || response.results() == null) {
                return Collections.emptyList();
            }
            return response.results();
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new RateLimitExceededException("Massive API rate limit exceeded (429)", e);
        }
    }

    private void ensureApiKey() {
        if (!hasApiKey()) {
            throw new IllegalStateException("MASSIVE_API_KEY is not configured.");
        }
    }

    public record TickersPage(List<String> tickers, String nextUrl) {}

    public record MassiveTickersResponse(List<TickerItem> results, String next_url) {}

    public record TickerItem(String ticker) {}

    public record MassiveGroupedResponse(List<GroupedBar> results) {}

    public record GroupedBar(String T, double c) {}

    public static class RateLimitExceededException extends RuntimeException {
        public RateLimitExceededException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}

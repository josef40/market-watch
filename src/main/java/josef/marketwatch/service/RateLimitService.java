package josef.marketwatch.service;

import josef.marketwatch.model.ApiCallLog;
import josef.marketwatch.repository.ApiCallLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class RateLimitService {

    public static final int MAX_CALLS_PER_MINUTE = 5;
    public static final int WINDOW_SECONDS = 60;

    private final ApiCallLogRepository apiCallLogRepository;

    public WindowStatus getWindowStatus() {
        Instant now = Instant.now();
        apiCallLogRepository.deleteByCalledAtBefore(now.minusSeconds(300));

        List<ApiCallLog> recent = apiCallLogRepository.findByCalledAtAfterOrderByCalledAtAsc(
            now.minusSeconds(WINDOW_SECONDS)
        );

        int used = recent.size();
        int remaining = Math.max(0, MAX_CALLS_PER_MINUTE - used);
        long secondsUntilNext = 0;

        if (remaining == 0 && !recent.isEmpty()) {
            Instant oldest = recent.getFirst().getCalledAt();
            long elapsed = Duration.between(oldest, now).getSeconds();
            secondsUntilNext = Math.max(1, WINDOW_SECONDS - elapsed);
        }

        return new WindowStatus(remaining, MAX_CALLS_PER_MINUTE, secondsUntilNext);
    }

    public void recordCall() {
        apiCallLogRepository.save(new ApiCallLog(Instant.now()));
    }

    public void recordRateLimitHit() {
        Instant now = Instant.now();
        int remaining = getWindowStatus().remainingCalls();
        for (int i = 0; i < remaining; i++) {
            apiCallLogRepository.save(new ApiCallLog(now));
        }
    }

    public record WindowStatus(int remainingCalls, int maxCallsPerMinute, long secondsUntilNextCall) {}
}

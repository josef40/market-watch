package josef.marketwatch.repository;

import josef.marketwatch.model.ApiCallLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface ApiCallLogRepository extends JpaRepository<ApiCallLog, Long> {

    List<ApiCallLog> findByCalledAtAfterOrderByCalledAtAsc(Instant cutoff);

    @Transactional
    void deleteByCalledAtBefore(Instant cutoff);
}

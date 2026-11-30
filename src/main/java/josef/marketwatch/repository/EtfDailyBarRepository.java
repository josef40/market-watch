package josef.marketwatch.repository;

import josef.marketwatch.model.EtfDailyBar;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface EtfDailyBarRepository extends JpaRepository<EtfDailyBar, Long> {

    List<EtfDailyBar> findByTickerOrderByTradeDateAsc(String ticker);

    @Query("SELECT MAX(b.tradeDate) FROM EtfDailyBar b WHERE b.ticker = :ticker")
    Optional<LocalDate> findMaxTradeDateByTicker(@Param("ticker") String ticker);
}

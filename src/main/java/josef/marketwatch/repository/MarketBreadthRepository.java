package josef.marketwatch.repository;

import josef.marketwatch.model.MarketBreadth;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface MarketBreadthRepository extends JpaRepository<MarketBreadth, LocalDate> {

    List<MarketBreadth> findByHasDataTrueOrderByTradeDateDesc(Pageable pageable);

    @Query("SELECT MAX(m.tradeDate) FROM MarketBreadth m")
    Optional<LocalDate> findMaxTradeDate();

    @Query("SELECT MIN(m.tradeDate) FROM MarketBreadth m")
    Optional<LocalDate> findMinTradeDate();

    List<MarketBreadth> findByHasDataTrueAndTotalStocks200OrderByTradeDateAsc(int totalStocks200);
}

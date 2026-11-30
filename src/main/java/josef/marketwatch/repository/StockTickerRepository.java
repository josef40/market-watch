package josef.marketwatch.repository;

import josef.marketwatch.model.StockTicker;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockTickerRepository extends JpaRepository<StockTicker, String> {
}

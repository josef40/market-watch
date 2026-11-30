package josef.marketwatch.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(
    name = "daily_bars",
    uniqueConstraints = @UniqueConstraint(name = "uk_daily_bars_ticker_date", columnNames = {"ticker", "trade_date"}),
    indexes = {
        @Index(name = "idx_daily_bars_date", columnList = "trade_date"),
        @Index(name = "idx_daily_bars_ticker_date", columnList = "ticker, trade_date")
    }
)
@Data
@NoArgsConstructor
public class DailyBar {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 16, nullable = false)
    private String ticker;

    @Column(name = "trade_date", nullable = false)
    private LocalDate tradeDate;

    @Column(name = "close_price", nullable = false)
    private double closePrice;
}

package josef.marketwatch.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "market_breadth")
@Data
@NoArgsConstructor
public class MarketBreadth {

    @Id
    @Column(name = "trade_date", nullable = false)
    private LocalDate tradeDate;

    @Column(name = "has_data", nullable = false)
    private boolean hasData;

    @Column(name = "total_stocks_10", nullable = false)
    private int totalStocks10;

    @Column(name = "above_10", nullable = false)
    private int above10;

    @Column(name = "total_stocks_20", nullable = false)
    private int totalStocks20;

    @Column(name = "above_20", nullable = false)
    private int above20;

    @Column(name = "total_stocks_50", nullable = false)
    private int totalStocks50;

    @Column(name = "above_50", nullable = false)
    private int above50;

    @Column(name = "total_stocks_200", nullable = false)
    private int totalStocks200;

    @Column(name = "above_200", nullable = false)
    private int above200;
}

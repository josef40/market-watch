package josef.marketwatch.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "stock_tickers")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StockTicker {

    @Id
    @Column(length = 16, nullable = false)
    private String ticker;
}

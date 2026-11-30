package josef.marketwatch.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "app_state")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AppState {

    @Id
    @Column(name = "state_key", length = 64, nullable = false)
    private String stateKey;

    @Column(name = "state_value", length = 2048)
    private String stateValue;
}

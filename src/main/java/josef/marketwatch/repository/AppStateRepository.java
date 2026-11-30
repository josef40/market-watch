package josef.marketwatch.repository;

import josef.marketwatch.model.AppState;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppStateRepository extends JpaRepository<AppState, String> {
}

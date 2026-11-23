package ph.tapost.media;
import java.util.UUID;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PrivateAssetRepository extends JpaRepository<PrivateAsset,UUID> {
    Optional<PrivateAsset> findByOrderId(UUID orderId);
    boolean existsByOrderId(UUID orderId);
}

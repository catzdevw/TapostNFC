package ph.tapost.orders;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
public interface OrderRepository extends JpaRepository<OrderInquiry, UUID> {
    Optional<OrderInquiry> findByIdempotencyKey(String key);
    Page<OrderInquiry> findAllByOrderByCreatedAtDesc(Pageable pageable);
}

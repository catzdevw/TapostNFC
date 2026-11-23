package ph.tapost.profiles;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ProfileRepository extends JpaRepository<Profile,UUID> {
    Optional<Profile> findByOwnerId(UUID ownerId);
    Optional<Profile> findBySlugAndStatus(String slug,String status);
    boolean existsBySlug(String slug);
}

package ph.tapost.profiles;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ProfileAssetRepository extends JpaRepository<ProfileAsset,UUID> {
    Optional<ProfileAsset> findByProfileId(UUID profileId);
}

package ph.tapost.profiles;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface ProfileLinkRepository extends JpaRepository<ProfileLink,UUID> {
    List<ProfileLink> findByProfileIdOrderBySortOrderAsc(UUID profileId);
    void deleteByProfileId(UUID profileId);
}

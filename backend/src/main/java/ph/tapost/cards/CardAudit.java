package ph.tapost.cards;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

@Service
public class CardAudit {
    private final JdbcTemplate jdbc;
    public CardAudit(JdbcTemplate jdbc){this.jdbc=jdbc;}
    @Transactional(propagation=Propagation.REQUIRES_NEW)
    public void attempt(UUID card,UUID actor,String outcome){
        jdbc.update("insert into card_activation_attempts(id,card_id,actor_user_id,outcome) values(?,?,?,?)",
            UUID.randomUUID(),card,actor,outcome);
    }
}

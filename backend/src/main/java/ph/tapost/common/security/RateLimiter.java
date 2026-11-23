package ph.tapost.common.security;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import ph.tapost.common.web.ApiFailure;

/** Persistent, transactional PostgreSQL rate limits. Keys are HMAC hashed, never stored raw. */
@Service
public class RateLimiter {
    private final JdbcTemplate jdbc;
    private final byte[] key;
    public RateLimiter(JdbcTemplate jdbc, @Value("${tapost.rate-limit.pepper:}") String pepper) {
        this.jdbc=jdbc;
        // Developers may use an ephemeral local key; production must set TAPOST_RATE_LIMIT_PEPPER.
        this.key=(pepper.isBlank()?java.util.UUID.randomUUID().toString():pepper).getBytes(StandardCharsets.UTF_8);
    }
    private String hmac(String value) {
        try {
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key,"HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) { throw new IllegalStateException(ex); }
    }
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void check(String category,String identity,int capacity,Duration duration) {
        String hash=hmac(identity);
        // Serialize concurrent attempts for this identity within the transaction.
        jdbc.query("select pg_advisory_xact_lock(hashtext(?))",rs -> {},category+hash);
        Long count=jdbc.queryForObject(
            "select count(*) from rate_limit_events where category=? and key_hash=? and created_at > now() - (? * interval '1 second')",
            Long.class,category,hash,duration.toSeconds());
        if (count != null && count >= capacity) throw new ApiFailure(HttpStatus.TOO_MANY_REQUESTS,
            "RATE_LIMITED","Too many requests. Please try again later.");
        jdbc.update("insert into rate_limit_events(category,key_hash) values(?,?)",category,hash);
    }
}

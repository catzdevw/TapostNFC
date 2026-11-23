package ph.tapost.accounts;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "email_tokens")
public class EmailToken {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "user_id", nullable = false) private UUID userId;
    @Column(nullable = false, length = 30) private String purpose;
    @Column(name = "token_hash", nullable = false, unique = true, columnDefinition = "char(64)") private String tokenHash;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();
    @Column(name = "expires_at", nullable = false) private Instant expiresAt;
    @Column(name = "used_at") private Instant usedAt;
    protected EmailToken() {}
    public EmailToken(UUID userId, String purpose, String tokenHash, Instant expiresAt) {
        this.userId = userId; this.purpose = purpose; this.tokenHash = tokenHash; this.expiresAt = expiresAt;
    }
    public UUID getUserId() { return userId; }
    public boolean isUsable() { return usedAt == null && Instant.now().isBefore(expiresAt); }
    public void consume() { usedAt = Instant.now(); }
}

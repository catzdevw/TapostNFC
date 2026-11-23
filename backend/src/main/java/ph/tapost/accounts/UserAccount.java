package ph.tapost.accounts;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class UserAccount {
    @Id private UUID id = UUID.randomUUID();
    @Column(nullable = false, unique = true, length = 320) private String email;
    @Column(name = "password_hash", nullable = false) private String passwordHash;
    @Column(name = "display_name", nullable = false, length = 120) private String displayName;
    @Column(nullable = false, length = 20) private String role = "CUSTOMER";
    @Column(name = "account_status", nullable = false, length = 30) private String status = "PENDING_VERIFICATION";
    @Column(name = "email_verified_at") private Instant emailVerifiedAt;
    @Column(name = "created_at", nullable = false) private Instant createdAt = Instant.now();
    @Column(name = "updated_at", nullable = false) private Instant updatedAt = Instant.now();
    @Version private long version;
    protected UserAccount() {}
    public UserAccount(String email, String displayName, String hash) {
        this.email = email; this.displayName = displayName; this.passwordHash = hash;
    }
    @PreUpdate public void updating() { updatedAt = Instant.now(); }
    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getDisplayName() { return displayName; }
    public String getRole() { return role; }
    public String getStatus() { return status; }
    public Instant getEmailVerifiedAt() { return emailVerifiedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void verifyEmail() { this.emailVerifiedAt = Instant.now(); this.status = "ACTIVE"; }
    public void setPasswordHash(String hash) { this.passwordHash = hash; }
    public void grantAdmin() { this.role = "ADMIN"; this.status = "ACTIVE"; this.emailVerifiedAt = Instant.now(); }
}

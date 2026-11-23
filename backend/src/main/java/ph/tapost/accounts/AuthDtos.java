package ph.tapost.accounts;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}
    public record Register(
        @NotBlank @Size(max=120) String displayName,
        @NotBlank @Email @Size(max=320) String email,
        @NotBlank @Size(min=12,max=128) String password,
        @AssertTrue boolean acceptsTerms
    ) {}
    public record Login(
        @NotBlank @Email String email,
        @NotBlank String password,
        String portal
    ) {}
    public record Token(@NotBlank String token) {}
    public record EmailRequest(@NotBlank @Email String email) {}
    public record Reset(@NotBlank String token, @NotBlank @Size(min=12,max=128) String newPassword) {}
    public record Account(UUID id,String displayName,String email,String role,
                          boolean emailVerified,Instant createdAt) {
        public static Account from(UserAccount user) {
            return new Account(user.getId(),user.getDisplayName(),user.getEmail(),user.getRole(),
                user.getEmailVerifiedAt()!=null,user.getCreatedAt());
        }
    }
    public record Message(String message) {}
}

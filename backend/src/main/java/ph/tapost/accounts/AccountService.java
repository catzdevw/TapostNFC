package ph.tapost.accounts;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ph.tapost.common.security.RateLimiter;
import ph.tapost.common.security.TokenHashes;
import ph.tapost.common.web.ApiFailure;

@Service
public class AccountService {
    private final UserAccountRepository users;
    private final EmailTokenRepository tokens;
    private final PasswordEncoder passwords;
    private final SecurityContextRepository contexts;
    private final EmailDelivery mail;
    private final RateLimiter limits;
    private final JdbcTemplate jdbc;
    private final long verifyHours;
    private final long resetMinutes;

    public AccountService(UserAccountRepository users,EmailTokenRepository tokens,PasswordEncoder passwords,
        SecurityContextRepository contexts,EmailDelivery mail,RateLimiter limits,JdbcTemplate jdbc,
        @Value("${tapost.token.verification-hours:24}") long verifyHours,
        @Value("${tapost.token.reset-minutes:30}") long resetMinutes) {
        this.users=users;this.tokens=tokens;this.passwords=passwords;this.contexts=contexts;
        this.mail=mail;this.limits=limits;this.jdbc=jdbc;
        this.verifyHours=verifyHours;this.resetMinutes=resetMinutes;
    }

    private String normalize(String email) { return email.trim().toLowerCase(Locale.ROOT); }
    private String issue(UserAccount account,String purpose,Duration life) {
        String token=TokenHashes.randomToken();
        tokens.save(new EmailToken(account.getId(),purpose,TokenHashes.sha256(token),Instant.now().plus(life)));
        return token;
    }
    private UserAccount consume(String raw,String purpose) {
        if (raw==null || raw.length()>256) throw invalidToken();
        EmailToken token=tokens.findForConsumption(TokenHashes.sha256(raw),purpose).orElseThrow(this::invalidToken);
        if (!token.isUsable()) throw invalidToken();
        token.consume();
        return users.findById(token.getUserId()).orElseThrow(this::invalidToken);
    }
    private ApiFailure invalidToken() {
        return new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_TOKEN","This link is invalid or has expired.");
    }
    private void audit(String type,UUID subject) {
        jdbc.update("insert into audit_events(event_type,target_user_id) values(?,?)",type,subject);
    }
    @Transactional
    public void register(AuthDtos.Register request,String remoteIp) {
        limits.check("register",remoteIp,8,Duration.ofHours(1));
        String email=normalize(request.email());
        if (users.existsByEmail(email)) return; // non-enumerating registration response
        UserAccount created=users.saveAndFlush(new UserAccount(email,request.displayName().trim(),
            passwords.encode(request.password())));
        String token=issue(created,"VERIFY_EMAIL",Duration.ofHours(verifyHours));
        mail.send(email,"VERIFY_EMAIL",token);
        audit("ACCOUNT_REGISTERED",created.getId());
    }
    @Transactional
    public void resend(String email,String remoteIp) {
        limits.check("resend",remoteIp,8,Duration.ofHours(1));
        users.findByEmail(normalize(email)).ifPresent(user -> {
            if (user.getEmailVerifiedAt()==null && !user.getStatus().equals("SUSPENDED")) {
                String token=issue(user,"VERIFY_EMAIL",Duration.ofHours(verifyHours));
                mail.send(user.getEmail(),"VERIFY_EMAIL",token);
            }
        });
    }
    @Transactional
    public void verify(String token) {
        UserAccount user=consume(token,"VERIFY_EMAIL");
        if (!user.getStatus().equals("SUSPENDED")) {
            user.verifyEmail();
            audit("EMAIL_VERIFIED",user.getId());
        }
    }
    @Transactional
    public void forgot(String email,String remoteIp) {
        limits.check("forgot",remoteIp,8,Duration.ofHours(1));
        users.findByEmail(normalize(email)).ifPresent(user -> {
            if (!user.getStatus().equals("SUSPENDED")) {
                String token=issue(user,"RESET_PASSWORD",Duration.ofMinutes(resetMinutes));
                mail.send(user.getEmail(),"RESET_PASSWORD",token);
            }
        });
    }
    @Transactional
    public void reset(AuthDtos.Reset request) {
        UserAccount user=consume(request.token(),"RESET_PASSWORD");
        if (user.getStatus().equals("SUSPENDED")) throw invalidToken();
        user.setPasswordHash(passwords.encode(request.newPassword()));
        users.saveAndFlush(user);
        jdbc.update("delete from SPRING_SESSION where PRINCIPAL_NAME=?",user.getEmail());
        audit("PASSWORD_RESET",user.getId());
    }
    @Transactional(readOnly = true)
    public AuthDtos.Account current(String email) {
        return AuthDtos.Account.from(users.findByEmail(normalize(email))
            .filter(user -> !user.getStatus().equals("SUSPENDED"))
            .orElseThrow(() -> new ApiFailure(HttpStatus.UNAUTHORIZED,"UNAUTHORIZED","Please sign in.")));
    }
    @Transactional
    public AuthDtos.Account login(AuthDtos.Login request,HttpServletRequest servletRequest,
                                   jakarta.servlet.http.HttpServletResponse servletResponse) {
        String email=normalize(request.email());
        limits.check("login",servletRequest.getRemoteAddr()+"|"+email,12,Duration.ofMinutes(15));
        UserAccount user=users.findByEmail(email).orElse(null);
        // Run constant-time adaptive hash verification even when the user does not exist.
        boolean correct=passwords.matches(request.password(),user==null?
            "$2a$12$C6UzMDM.H6dfI/f/IKcEeOQKm8Xh7o4OrrSZtmO0rQxP3d0.06/a6":user.getPasswordHash());
        if (user==null || !correct || user.getStatus().equals("SUSPENDED")) {
            throw new ApiFailure(HttpStatus.UNAUTHORIZED,"INVALID_CREDENTIALS","Incorrect email or password.");
        }
        if ("admin".equals(request.portal()) && !"ADMIN".equals(user.getRole())) {
            throw new ApiFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Administrator access is required.");
        }
        Authentication authentication=UsernamePasswordAuthenticationToken.authenticated(
            user.getEmail(),null,java.util.List.of(new SimpleGrantedAuthority("ROLE_"+user.getRole())));
        SecurityContext context=SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        if (servletRequest.getSession(false)==null) servletRequest.getSession(true);
        else servletRequest.changeSessionId();
        contexts.saveContext(context,servletRequest,servletResponse);
        audit("LOGIN_SUCCESS",user.getId());
        return AuthDtos.Account.from(user);
    }
}

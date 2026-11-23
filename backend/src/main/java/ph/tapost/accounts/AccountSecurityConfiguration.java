package ph.tapost.accounts;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

@Configuration
public class AccountSecurityConfiguration {
    @Bean UserDetailsService userDetailsService(UserAccountRepository users) {
        return email -> users.findByEmail(email.toLowerCase(java.util.Locale.ROOT))
            .map(account -> User.withUsername(account.getEmail())
                .password(account.getPasswordHash())
                .authorities("ROLE_" + account.getRole())
                .disabled(account.getStatus().equals("SUSPENDED"))
                .build())
            .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }
}

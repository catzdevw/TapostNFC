package ph.tapost.accounts;

import java.util.Locale;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Restricted CLI profile, never a public HTTP registration endpoint. */
@Configuration
@Profile("provision-admin & !prod")
public class AdminProvisioner {
    @Bean ApplicationRunner provision(UserAccountRepository users,PasswordEncoder encoder) {
        return args -> {
            String email=System.getenv("TAPOST_ADMIN_PROVISION_EMAIL");
            String secret=System.getenv("TAPOST_ADMIN_PROVISION_PASSWORD");
            if (email==null || secret==null || secret.length()<16)
                throw new IllegalStateException("Provisioning requires email and password >=16 chars.");
            String normalized=email.trim().toLowerCase(Locale.ROOT);
            UserAccount user=users.findByEmail(normalized).orElseGet(() ->
                new UserAccount(normalized,"TAPOST Administrator",encoder.encode(secret)));
            if (!user.getRole().equals("ADMIN") && users.existsByEmail(normalized))
                throw new IllegalStateException("Refusing to promote an existing non-admin account.");
            user.setPasswordHash(encoder.encode(secret));
            user.grantAdmin();
            users.saveAndFlush(user);
            // Do not log email or password.
            System.out.println("TAPOST administrator provisioned; remove one-time environment values.");
        };
    }
}

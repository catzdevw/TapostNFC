package ph.tapost.common.security;

import java.net.URI;
import java.util.Locale;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Startup-only fail-closed configuration check for the prod profile.
 * This does NOT validate external legal/domain/payment ownership; those require
 * an authorized operator and remain independent of the default-off commerce gate.
 */
@Component @Profile("prod")
public class ProductionRequirements implements InitializingBean {
    private final Environment env;
    public ProductionRequirements(Environment env){this.env=env;}
    public static boolean publicHttpsOrigin(String raw){
        try{
            URI uri=URI.create(raw);
            String host=uri.getHost();
            if(!"https".equalsIgnoreCase(uri.getScheme())||host==null||
                uri.getRawUserInfo()!=null||uri.getPort()!=-1||uri.getQuery()!=null||
                uri.getFragment()!=null||!(uri.getPath().isEmpty()||uri.getPath().equals("/")))
                return false;
            host=host.toLowerCase(Locale.ROOT);
            return host.contains(".") && !host.matches("[0-9.]+") &&
                !host.equals("localhost") && !host.endsWith(".localhost") &&
                !host.endsWith(".test") && !host.endsWith(".invalid") &&
                !host.endsWith(".example") &&
                !host.equals("example.com") && !host.endsWith(".example.com") &&
                !host.equals("example.org") && !host.endsWith(".example.org") &&
                !host.equals("example.net") && !host.endsWith(".example.net");
        }catch(Exception ex){return false;}
    }
    private String value(String key){return env.getProperty(key,"").trim();}
    private boolean isTrue(String key){return Boolean.parseBoolean(value(key));}
    private static boolean configured(String value,int minLength){
        String text=value.trim().toLowerCase(Locale.ROOT);
        return value.length()>=minLength && !text.contains("replace") &&
            !text.contains("placeholder") && !text.contains("example") &&
            !text.contains("local-test") && !text.contains("ci-only");
    }
    private void require(boolean ok,String message){
        if(!ok)throw new IllegalStateException("TAPOST production configuration blocked: "+message);
    }
    @Override public void afterPropertiesSet(){
        require(publicHttpsOrigin(value("tapost.public-base-url")),
            "TAPOST_PUBLIC_BASE_URL must be a verified permanent HTTPS origin");
        require(isTrue("server.servlet.session.cookie.secure"),
            "secure session cookies required behind the trusted HTTPS proxy");
        require(isTrue("spring.mail.properties.mail.smtp.auth") &&
            isTrue("spring.mail.properties.mail.smtp.starttls.enable"),
            "authenticated STARTTLS SMTP is required");
        require(configured(value("spring.mail.username"),1) &&
            configured(value("spring.mail.password"),16) &&
            configured(value("spring.mail.host"),4) &&
            !value("spring.mail.host").contains("localhost"),
            "non-placeholder external SMTP host and credentials are required");
        require(value("tapost.mail-from").contains("@") &&
            !value("tapost.mail-from").endsWith(".invalid") &&
            configured(value("tapost.mail-from"),6),
            "a verified non-test sender address is required");
        require(isTrue("tapost.assets.enabled") && !isTrue("tapost.assets.create-bucket"),
            "private managed object storage must be configured, not auto-created");
        require(value("tapost.assets.endpoint").startsWith("https://") &&
            configured(value("tapost.assets.endpoint"),12),
            "object storage needs an approved non-placeholder HTTPS endpoint");
        require(configured(value("tapost.assets.access-key"),8) &&
            configured(value("tapost.assets.secret-key"),16),
            "managed non-placeholder object storage credentials required");
        require(value("tapost.rate-limit.pepper").length()>=32 &&
            !value("tapost.rate-limit.pepper").toLowerCase(Locale.ROOT).contains("replace"),
            "a stable, random rate-limit secret (32+ characters) is required");
        require(!isTrue("tapost.cards.demo-enabled"),
            "demo NFC issuance must be disabled in production");
        String db=value("spring.datasource.url");
        require(db.startsWith("jdbc:postgresql://") &&
            !db.contains("localhost") && !db.contains("127.0.0.1") &&
            db.contains("sslmode=verify-full") && !db.contains("example"),
            "managed external PostgreSQL with verified server TLS required");
        require(configured(value("spring.datasource.username"),3) &&
            configured(value("spring.datasource.password"),16),
            "managed PostgreSQL non-placeholder credentials required");
        // Commerce approval flags are NOT set by this validation; remain false
        // until an independent, signed operator release checklist is completed.
    }
}

package ph.tapost.cards;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import ph.tapost.common.web.ApiFailure;

/** Fail closed for production issuance until both domain ownership and payment gates are approved. */
@Component
public class CardUrlPolicy {
    private final String base;
    private final boolean demoAllowed;
    private final String approvedHost;
    private final boolean production;
    public CardUrlPolicy(@Value("${tapost.cards.public-base-url:}") String base,
        @Value("${tapost.cards.demo-enabled:false}") boolean demoAllowed,
        @Value("${tapost.cards.approved-host:}") String approvedHost,
        Environment env) {
        this.base=base.strip().replaceAll("/+$","");
        this.demoAllowed=demoAllowed;
        this.approvedHost=approvedHost.strip().toLowerCase(Locale.ROOT);
        this.production=env.acceptsProfiles(Profiles.of("prod"));
    }
    public boolean demoPermitted() { return !production && demoAllowed; }
    public void requireDemo() {
        if (!demoPermitted())
            throw new ApiFailure(HttpStatus.FORBIDDEN,"ISSUANCE_DISABLED",
                "Card issuance is disabled until production payment and domain approval gates are implemented.");
    }
    public String canonical(String token) {
        requireDemo();
        try {
            URI u=new URI(base);
            String host=u.getHost();
            if(host==null || host.isBlank() || u.getUserInfo()!=null || u.getQuery()!=null
                || u.getFragment()!=null || !u.getPath().isEmpty() && !u.getPath().equals("/")
                || u.getPort()< -1) throw new IllegalArgumentException();
            String scheme=u.getScheme()==null?"":u.getScheme().toLowerCase(Locale.ROOT);
            boolean local=host.equalsIgnoreCase("localhost") || host.equals("127.0.0.1");
            if (!scheme.equals("https") && !(scheme.equals("http") && local && !production))
                throw new IllegalArgumentException();
            // Non-loopback origins require explicit out-of-band domain approval.
            if (!local && (approvedHost.isBlank() || !host.equalsIgnoreCase(approvedHost)))
                throw new IllegalArgumentException();
            String url=base+"/t/"+token;
            // NTAG213 has 144 user bytes; use a conservative upper bound including Type-2 TLV
            // and uncompressed NDEF URI overhead. Actual card readback is required before QA.
            if(url.getBytes(StandardCharsets.UTF_8).length+16>144 || url.length()>256)
                throw new IllegalArgumentException();
            return url;
        } catch(Exception ex) {
            throw new ApiFailure(HttpStatus.SERVICE_UNAVAILABLE,"CARD_DOMAIN_UNAPPROVED",
                "A valid NFC card origin is not configured, or the URL exceeds NTAG213 capacity.");
        }
    }
}

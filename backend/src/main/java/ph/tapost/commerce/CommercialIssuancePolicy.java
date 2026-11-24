package ph.tapost.commerce;

import java.net.URI;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import ph.tapost.common.web.ApiFailure;

/**
 * Independent of the TAPOST-004 demo gate. All three owner-controlled release
 * approvals default false, plus a fixed verified HTTPS origin. No auto-enablement
 * from tests, successful payments, profiles, or active cards.
 */
@Component
public class CommercialIssuancePolicy {
    private final boolean enabled, domainApproved, operationsApproved;
    private final String verifiedOrigin;
    public CommercialIssuancePolicy(
        @Value("${tapost.commerce.enabled:false}") boolean enabled,
        @Value("${tapost.commerce.domain-approved:false}") boolean domainApproved,
        @Value("${tapost.commerce.operations-approved:false}") boolean operationsApproved,
        @Value("${tapost.commerce.verified-origin:}") String verifiedOrigin){
        this.enabled=enabled;this.domainApproved=domainApproved;
        this.operationsApproved=operationsApproved;this.verifiedOrigin=verifiedOrigin.strip();
    }
    public String authorizedOrigin(){
        if(!enabled || !domainApproved || !operationsApproved)
            throw new ApiFailure(HttpStatus.FORBIDDEN,"COMMERCIAL_ISSUANCE_DISABLED",
                "Commercial issuance requires separate domain, business and operations approval.");
        try{
            URI uri=URI.create(verifiedOrigin);
            String host=uri.getHost();
            if(!"https".equalsIgnoreCase(uri.getScheme()) || host==null || host.isBlank()
                || uri.getRawUserInfo()!=null || uri.getPort()!=-1 || uri.getQuery()!=null || uri.getFragment()!=null
                || !uri.getPath().isEmpty() && !uri.getPath().equals("/")
                || host.toLowerCase(Locale.ROOT).equals("localhost")
                || host.equals("127.0.0.1") || host.endsWith(".invalid")
                || host.endsWith(".test") || host.endsWith(".example"))
                throw new IllegalArgumentException();
            return verifiedOrigin.replaceAll("/+$","");
        }catch(Exception ex){
            throw new ApiFailure(HttpStatus.FORBIDDEN,"CARD_DOMAIN_UNVERIFIED",
                "A verified permanent HTTPS card origin is required.");
        }
    }
    public void require(){authorizedOrigin();}
}

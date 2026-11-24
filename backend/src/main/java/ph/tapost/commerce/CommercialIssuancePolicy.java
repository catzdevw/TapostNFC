package ph.tapost.commerce;

import ph.tapost.common.security.ProductionRequirements;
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
        if(!ProductionRequirements.publicHttpsOrigin(verifiedOrigin))
            throw new ApiFailure(HttpStatus.FORBIDDEN,"CARD_DOMAIN_UNVERIFIED",
                "A verified permanent HTTPS card origin is required.");
        return verifiedOrigin.replaceAll("/+$","");
    }
    public void require(){authorizedOrigin();}
}

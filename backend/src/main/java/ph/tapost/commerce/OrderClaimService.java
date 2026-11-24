package ph.tapost.commerce;

import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;
import ph.tapost.accounts.UserAccount;
import ph.tapost.accounts.UserAccountRepository;
import ph.tapost.common.security.RateLimiter;
import ph.tapost.common.security.TokenHashes;
import ph.tapost.common.web.ApiFailure;

@Service
public class OrderClaimService {
    private final JdbcTemplate db;private final UserAccountRepository users;
    private final JavaMailSender sender;private final RateLimiter limits;
    private final String base,from;
    public OrderClaimService(JdbcTemplate db,UserAccountRepository users,JavaMailSender sender,
        RateLimiter limits,@Value("${tapost.public-base-url}") String base,
        @Value("${tapost.mail-from}") String from){
        this.db=db;this.users=users;this.sender=sender;this.limits=limits;
        this.base=base.replaceAll("/+$","");this.from=from;
    }
    private UserAccount owner(String email){
        return users.findByEmail(email.toLowerCase(Locale.ROOT))
            .filter(u->u.getRole().equals("CUSTOMER") && u.getEmailVerifiedAt()!=null
                && "ACTIVE".equals(u.getStatus()))
            .orElseThrow(()->new ApiFailure(HttpStatus.FORBIDDEN,"VERIFIED_CUSTOMER_REQUIRED",
                "Verify your customer email before accessing orders."));
    }
    @Transactional
    public CommerceDtos.Message request(String principal,String reference,String ip){
        UserAccount user=owner(principal);
        limits.check("claim",ip+"|"+user.getEmail(),5,Duration.ofHours(1));
        // Generic response avoids disclosing reference existence or another buyer's email.
        var matches=db.query("select id,owner_user_id from orders where upper(reference)=?",
            (rs,n)->new Object[]{(UUID)rs.getObject(1),(UUID)rs.getObject(2)},
            reference.strip().toUpperCase(Locale.ROOT));
        if(matches.size()==1){
            UUID orderId=(UUID)matches.get(0)[0], assigned=(UUID)matches.get(0)[1];
            String orderEmail=db.queryForObject("select email from orders where id=?",String.class,orderId);
            if(user.getEmail().equals(orderEmail) && (assigned==null || assigned.equals(user.getId()))){
                String secret=TokenHashes.randomToken();
                db.update("insert into order_claim_tokens(id,order_id,user_id,token_hash,expires_at) values(?,?,?,?,?)",
                    UUID.randomUUID(),orderId,user.getId(),TokenHashes.sha256(secret),
                    java.sql.Timestamp.from(Instant.now().plus(Duration.ofHours(24))));
                SimpleMailMessage message=new SimpleMailMessage();message.setFrom(from);message.setTo(orderEmail);
                message.setSubject("Link your TAPOST order "+reference.strip().toUpperCase(Locale.ROOT)+" securely");
                message.setText("Open this private link while signed into your verified TAPOST account. "+
                    "It expires in 24 hours and works once.\n\n"+
                    UriComponentsBuilder.fromUriString(base+"/dashboard/orders")
                        .queryParam("claim",secret).build().encode().toUriString()+
                    "\n\nIgnore if you did not request this. Never share the token.");
                sender.send(message);
            }
        }
        return new CommerceDtos.Message("If the reference belongs to your verified email, a private linking email has been sent.");
    }
    @Transactional
    public CommerceDtos.Message redeem(String principal,String token){
        UserAccount user=owner(principal);
        if(token==null || !token.matches("[A-Za-z0-9_-]{43}"))
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_CLAIM","Invalid or expired order-link token.");
        var found=db.query("select id,order_id,expires_at,consumed_at,user_id from order_claim_tokens where token_hash=? for update",
            (rs,n)->new Object[]{(UUID)rs.getObject(1),(UUID)rs.getObject(2),
                rs.getTimestamp(3).toInstant(),rs.getTimestamp(4),(UUID)rs.getObject(5)},TokenHashes.sha256(token));
        if(found.size()!=1 || found.get(0)[3]!=null || !user.getId().equals(found.get(0)[4]) || !((Instant)found.get(0)[2]).isAfter(Instant.now()))
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_CLAIM","Invalid or expired order-link token.");
        UUID orderId=(UUID)found.get(0)[1];
        int changed=db.update("update orders set owner_user_id=?,updated_at=now(),version=version+1 "+
            "where id=? and (owner_user_id is null or owner_user_id=?) and email=?",
            user.getId(),orderId,user.getId(),user.getEmail());
        if(changed!=1)throw new ApiFailure(HttpStatus.FORBIDDEN,"CLAIM_FORBIDDEN","Order cannot be linked to this account.");
        db.update("update order_claim_tokens set consumed_at=now() where id=?",found.get(0)[0]);
        db.update("insert into order_events(id,order_id,actor_user_id,event_type,details) "+
            "values(?,?,?,'ORDER_LINKED','Verified email token consumed')",UUID.randomUUID(),orderId,user.getId());
        return new CommerceDtos.Message("Order linked to your account.");
    }
}

package ph.tapost.commerce;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ph.tapost.accounts.UserAccountRepository;
import ph.tapost.common.web.ApiFailure;

@Service
public class CommercialInventoryService {
    private final JdbcTemplate db;
    private final CommercialIssuancePolicy policy;
    private final UserAccountRepository users;
    private static final SecureRandom RNG=new SecureRandom();
    public CommercialInventoryService(JdbcTemplate db,CommercialIssuancePolicy policy,
        UserAccountRepository users){this.db=db;this.policy=policy;this.users=users;}
    private UUID admin(String principal){
        return users.findByEmail(principal.toLowerCase(Locale.ROOT)).filter(u->
            u.getRole().equals("ADMIN") && u.getStatus().equals("ACTIVE"))
            .orElseThrow(()->new ApiFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Admin required.")).getId();
    }
    private String url(String token){
        String u=policy.authorizedOrigin()+"/t/"+token;
        if(u.getBytes(StandardCharsets.UTF_8).length+16>144)
            throw new ApiFailure(HttpStatus.CONFLICT,"NFC_URL_TOO_LONG","The permanent URL exceeds NTAG213 capacity.");
        return u;
    }
    @Transactional
    public Map<String,Object> batch(String principal,CommerceDtos.Batch request){
        UUID actor=admin(principal);policy.require();
        String ref=request.reference().strip().toUpperCase(Locale.ROOT);
        if(!ref.matches("[A-Z0-9][A-Z0-9-]{2,49}"))
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_BATCH","Invalid batch reference.");
        UUID id=UUID.randomUUID();
        int updated=db.update("insert into inventory_batches(id,reference,supplier,chip_type,quantity_received,created_by,mode) "+
            "values(?,?,?,'NTAG213',?,?,'COMMERCIAL') on conflict(reference) do nothing",
            id,ref,request.supplier().strip(),request.quantityReceived(),actor);
        if(updated==0)throw new ApiFailure(HttpStatus.CONFLICT,"BATCH_EXISTS","Batch already exists.");
        return Map.of("id",id,"reference",ref,"mode","COMMERCIAL");
    }
    @Transactional
    public Map<String,Object> register(String principal,UUID batch){
        UUID actor=admin(principal);policy.require();
        var max=db.query("select quantity_received from inventory_batches where id=? and mode='COMMERCIAL' for update",
            (rs,n)->rs.getInt(1),batch);
        if(max.isEmpty())throw new ApiFailure(HttpStatus.NOT_FOUND,"BATCH_NOT_FOUND","Commercial batch not found.");
        int used=db.queryForObject("select count(*) from cards where batch_id=?",Integer.class,batch);
        if(used>=max.get(0))
            throw new ApiFailure(HttpStatus.CONFLICT,"BATCH_FULL","No remaining physical blanks in this batch.");
        for(int i=0;i<8;i++){
            byte[] entropy=new byte[16];RNG.nextBytes(entropy);
            String token=Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
            String canonical=url(token);
            UUID id=UUID.randomUUID();
            String reference="TP-"+UUID.randomUUID().toString().replace("-","").substring(0,12).toUpperCase(Locale.ROOT);
            int n=db.update("insert into cards(id,public_token,reference,batch_id,chip_type,canonical_url,demo) "+
                "values(?,?,?,?,'NTAG213',?,false) on conflict do nothing",
                id,token,reference,batch,canonical);
            if(n==1){
                db.update("insert into card_events(id,card_id,actor_user_id,event_type,next_status,details) "+
                    "values(?,?,?,'COMMERCIAL_STOCK_REGISTERED','IN_STOCK','Commercial identity gate approved')",
                    UUID.randomUUID(),id,actor);
                return Map.of("id",id,"reference",reference,"canonicalUrl",canonical,"demo",false,"status","IN_STOCK");
            }
        }
        throw new ApiFailure(HttpStatus.CONFLICT,"IDENTITY_COLLISION","Unable to allocate a unique card identity.");
    }
}

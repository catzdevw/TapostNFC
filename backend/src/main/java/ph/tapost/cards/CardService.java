package ph.tapost.cards;

import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ph.tapost.accounts.UserAccount;
import ph.tapost.accounts.UserAccountRepository;
import ph.tapost.common.security.RateLimiter;
import ph.tapost.common.security.TokenHashes;
import ph.tapost.common.web.ApiFailure;
import ph.tapost.profiles.Profile;
import ph.tapost.profiles.ProfileRepository;

@Service
public class CardService {
    private final JdbcTemplate db;
    private final UserAccountRepository users;
    private final ProfileRepository profiles;
    private final CardUrlPolicy policy;
    private final CardEmailDelivery mail;
    private final CardAudit audit;
    private final RateLimiter rate;
    private final int invitationHours;
    private final ph.tapost.commerce.CommercialIssuancePolicy commercial;
    private static final SecureRandom RNG=new SecureRandom();
    private static final Pattern EMAIL=Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
    private static final Pattern TOKEN=Pattern.compile("^[A-Za-z0-9_-]{43}$");
    private static final String SELECT="select c.*,b.reference as batch_reference from cards c join inventory_batches b on c.batch_id=b.id";

    public CardService(JdbcTemplate db,UserAccountRepository users,ProfileRepository profiles,
        CardUrlPolicy policy,CardEmailDelivery mail,CardAudit audit,RateLimiter rate,
        ph.tapost.commerce.CommercialIssuancePolicy commercial,
        @Value("${tapost.cards.invitation-hours:48}") int invitationHours) {
        this.db=db;this.users=users;this.profiles=profiles;this.policy=policy;
        this.mail=mail;this.audit=audit;this.rate=rate;this.invitationHours=invitationHours;this.commercial=commercial;
        if(invitationHours<1 || invitationHours>72)
            throw new IllegalStateException("Invitation validity must be 1 to 72 hours.");
    }
    private ApiFailure conflict(String code,String message){return new ApiFailure(HttpStatus.CONFLICT,code,message);}
    private ApiFailure denied(){return new ApiFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Access denied.");}
    private ApiFailure notFound(){return new ApiFailure(HttpStatus.NOT_FOUND,"CARD_UNAVAILABLE","Card is not available.");}
    private UserAccount principal(String email,String role) {
        return users.findByEmail(email.toLowerCase(Locale.ROOT)).filter(x ->
            x.getRole().equals(role) && !x.getStatus().equals("SUSPENDED")).orElseThrow(this::denied);
    }
    private UserAccount admin(String email){return principal(email,"ADMIN");}
    private UserAccount customer(String email){return principal(email,"CUSTOMER");}

    private record Row(UUID id,String token,String reference,String batchReference,String chipType,
        String url,String status,boolean demo,UUID orderId,UUID userId,UUID profileId,
        Instant createdAt,Instant activatedAt,int qaCycle,long version){}
    private Row read(java.sql.ResultSet rs,int n)throws java.sql.SQLException{
        var activated=rs.getTimestamp("activated_at");
        return new Row((UUID)rs.getObject("id"),rs.getString("public_token"),
            rs.getString("reference"),rs.getString("batch_reference"),rs.getString("chip_type"),
            rs.getString("canonical_url"),rs.getString("status"),rs.getBoolean("demo"),
            (UUID)rs.getObject("order_id"),(UUID)rs.getObject("assigned_user_id"),
            (UUID)rs.getObject("profile_id"),rs.getTimestamp("created_at").toInstant(),
            activated==null?null:activated.toInstant(),rs.getInt("qa_cycle"),rs.getLong("version"));
    }
    private CardDtos.Card dto(Row r){
        return new CardDtos.Card(r.id,r.reference,r.batchReference,r.chipType,r.url,r.status,
            r.demo,r.orderId,r.userId,r.profileId,r.createdAt,r.activatedAt,r.qaCycle,r.version);
    }
    private Row find(UUID id,boolean lock) {
        String sql=SELECT+" where c.id=?"+(lock?" for update of c":"");
        return db.query(sql,this::read,id).stream().findFirst().orElseThrow(this::notFound);
    }
    private Row byToken(String token) {
        return db.query(SELECT+" where c.public_token=?",this::read,token).stream().findFirst().orElse(null);
    }
    private void event(UUID id,UUID actor,String type,String before,String after,String details){
        db.update("insert into card_events(id,card_id,actor_user_id,event_type,previous_status,next_status,details) values(?,?,?,?,?,?,?)",
            UUID.randomUUID(),id,actor,type,before,after,details==null?"":details.substring(0,Math.min(300,details.length())));
    }
    private void advance(Row row,UUID actor,String next,String eventType,String details,int cycleDelta) {
        int changed=db.update("update cards set status=?,qa_cycle=qa_cycle+?,updated_at=now(),version=version+1 where id=? and version=? and status=?",
            next,cycleDelta,row.id,row.version,row.status);
        if(changed!=1)throw conflict("CARD_CHANGED","Card changed during this operation. Reload and retry.");
        event(row.id,actor,eventType,row.status,next,details);
    }
    // A paid, reserved, non-demo order is required before manufacturing. Activation
    // additionally requires shipment and explicit ownership of the associated order.
    private void commercialGuard(Row card,String phase,UUID intendedUser) {
        if(card.demo){policy.requireDemo();return;}
        commercial.require();
        if(card.orderId==null)throw conflict("ORDER_REQUIRED","A commercial card must be allocated to a paid order.");
        var orders=db.query("select payment_status,fulfillment_status,owner_user_id from orders where id=?",
            (rs,n)->new Object[]{rs.getString(1),rs.getString(2),(UUID)rs.getObject(3)},card.orderId);
        if(orders.size()!=1 || !"PAID".equals(orders.get(0)[0]))
            throw conflict("PAYMENT_REQUIRED","Verified payment is required.");
        String state=(String)orders.get(0)[1];
        if("PRODUCTION".equals(phase)) {
            if(!"IN_PRODUCTION".equals(state) && !"QA_BLOCKED".equals(state))
                throw conflict("ORDER_NOT_IN_PRODUCTION","This order is not authorized for production.");
        } else {
            if(!"SHIPPED".equals(state) && !"DELIVERED".equals(state))
                throw conflict("SHIPMENT_REQUIRED","Commercial cards may be activated only after shipping.");
            if(orders.get(0)[2]==null || (intendedUser!=null && !intendedUser.equals(orders.get(0)[2])))
                throw new ApiFailure(HttpStatus.FORBIDDEN,"ORDER_OWNER_REQUIRED",
                    "Card recipient must own the verified linked order.");
        }
    }

    private static String secureToken(){
        byte[] b=new byte[16]; RNG.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    @Transactional
    public CardDtos.Batch createBatch(String principal,CardDtos.BatchCreate request){
        policy.requireDemo();
        UUID who=admin(principal).getId();
        String ref=request.reference().strip().toUpperCase(Locale.ROOT);
        if(!ref.matches("[A-Z0-9][A-Z0-9-]{2,49}"))
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_BATCH","Use an uppercase batch reference with letters, digits or hyphens.");
        UUID id=UUID.randomUUID();
        int inserted=db.update("insert into inventory_batches(id,reference,supplier,chip_type,quantity_received,created_by) values(?,?,?,'NTAG213',?,?) on conflict(reference) do nothing",
            id,ref,request.supplier().strip(),request.quantityReceived(),who);
        if(inserted==0)throw conflict("BATCH_EXISTS","This batch reference already exists.");
        return new CardDtos.Batch(id,ref,request.supplier().strip(),"NTAG213",request.quantityReceived());
    }
    @Transactional(readOnly=true)
    public List<CardDtos.Batch> batches(String who){
        admin(who);
        return db.query("select id,reference,supplier,chip_type,quantity_received from inventory_batches order by received_at desc limit 100",
            (rs,n)->new CardDtos.Batch((UUID)rs.getObject(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getInt(5)));
    }
    @Transactional
    public CardDtos.Card register(String principal,CardDtos.Register request) {
        policy.requireDemo();
        UUID who=admin(principal).getId();
        if(!request.demo())throw new ApiFailure(HttpStatus.BAD_REQUEST,"DEMO_REQUIRED",
            "TAPOST-004 accepts explicitly marked non-production demonstration cards only.");
        // Lock batch row: simultaneous registration cannot exceed physically received stock count.
        List<Integer> counts=db.query("select quantity_received from inventory_batches where id=? for update",
            (rs,n)->rs.getInt(1),request.batchId());
        if(counts.isEmpty())throw new ApiFailure(HttpStatus.NOT_FOUND,"BATCH_NOT_FOUND","Inventory batch does not exist.");
        Integer used=db.queryForObject("select count(*) from cards where batch_id=?",Integer.class,request.batchId());
        if(used!=null && used>=counts.get(0))throw conflict("BATCH_FULL","No unregistered blanks remain in this batch.");
        for(int i=0;i<8;i++){
            UUID id=UUID.randomUUID();
            String token=secureToken();
            String url=policy.canonical(token);
            String ref="TP-"+UUID.randomUUID().toString().replace("-","").substring(0,12).toUpperCase(Locale.ROOT);
            int inserted=db.update("insert into cards(id,public_token,reference,batch_id,chip_type,canonical_url,demo) "+
                "values(?,?,?,?,'NTAG213',?,true) on conflict do nothing",id,token,ref,request.batchId(),url);
            if(inserted==1){
                event(id,who,"CARD_REGISTERED",null,"IN_STOCK","DEMO card created for physical provisioning");
                return dto(find(id,false));
            }
        }
        throw new ApiFailure(HttpStatus.CONFLICT,"TOKEN_COLLISION","Could not allocate unique card identity. Retry.");
    }
    @Transactional(readOnly=true)
    public Page<CardDtos.Card> adminCards(String principal,int page,int size){
        admin(principal);validatePaging(page,size);
        long count=db.queryForObject("select count(*) from cards",Long.class);
        var result=db.query(SELECT+" order by c.created_at desc,c.id desc limit ? offset ?",
            this::read,size,page*size).stream().map(this::dto).toList();
        return new PageImpl<>(result,PageRequest.of(page,size),count);
    }
    @Transactional(readOnly=true)
    public CardDtos.CardDetail detail(String principal,UUID id){
        admin(principal); Row r=find(id,false);
        var history=db.query("select id,actor_user_id,event_type,previous_status,next_status,details,created_at from card_events where card_id=? order by created_at,id",
            (rs,n)->new CardDtos.Event((UUID)rs.getObject(1),(UUID)rs.getObject(2),rs.getString(3),rs.getString(4),
                rs.getString(5),rs.getString(6),rs.getTimestamp(7).toInstant()),id);
        var qa=db.query("select admin_user_id,qa_cycle,test_type,passed,observed_url,tested_at from card_qa_events where card_id=? order by tested_at,id",
            (rs,n)->new CardDtos.QaEvent((UUID)rs.getObject(1),rs.getInt(2),rs.getString(3),rs.getBoolean(4),
                rs.getBoolean(4)&&r.url.equals(rs.getString(5)),rs.getString(5),rs.getTimestamp(6).toInstant()),id);
        return new CardDtos.CardDetail(dto(r),history,qa);
    }
    private void validatePaging(int page,int size){
        if(page<0 || size<1 || size>100 || page>100000)
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_PAGE","Invalid page or page size.");
    }
    private static String nextFor(String status,String action) {
        return switch(action) {
            case "RESERVE" -> status.equals("IN_STOCK")?"RESERVED":null;
            case "PRINT" -> status.equals("RESERVED")?"PRINTED":null;
            case "ENCODE" -> status.equals("PRINTED")?"ENCODED":null;
            case "REWORK" -> status.equals("ENCODED") || status.equals("QA_PASSED")?"ENCODED":null;
            case "FINAL_PASS" -> status.equals("ENCODED")?"QA_PASSED":null;
            default -> null;
        };
    }
    private boolean passed(Row card,String type){
        return db.query("select passed,observed_url from card_qa_events where card_id=? and qa_cycle=? and test_type=? "+
            "order by tested_at desc,id desc limit 1",
            (rs,n)->rs.getBoolean(1) && card.url.equals(rs.getString(2)),
            card.id,card.qaCycle,type).stream().findFirst().orElse(false);
    }
    @Transactional
    public CardDtos.Card provision(String principal,UUID id,CardDtos.Provision request){
        UUID who=admin(principal).getId();Row card=find(id,true);
        if(!card.demo)commercialGuard(card,"PRODUCTION",null);
        String next=nextFor(card.status,request.action());
        if(next==null)throw conflict("INVALID_TRANSITION","Cannot perform this provisioning step from the current card state.");
        if(request.action().equals("FINAL_PASS") &&
            !(passed(card,"NFC_READBACK") && passed(card,"QR_SCAN")))
            throw conflict("QA_EVIDENCE_REQUIRED","Record matching NFC readback and QR scan results in this QA cycle.");
        advance(card,who,next,request.action(),request.notes(),request.action().equals("REWORK")?1:0);
        return dto(find(id,false));
    }
    @Transactional
    public CardDtos.Card qa(String principal,UUID id,CardDtos.Qa request){
        UUID who=admin(principal).getId();Row card=find(id,true);
        if(!card.demo)commercialGuard(card,"PRODUCTION",null);
        if(!card.status.equals("ENCODED"))throw conflict("INVALID_QA_STATE","Finish NFC writing before QA testing.");
        String observed=request.observedUrl()==null?"":request.observedUrl().strip();
        boolean match=card.url.equals(observed);
        if(request.passed() && !match)throw new ApiFailure(HttpStatus.BAD_REQUEST,"QA_URL_MISMATCH",
            "A passing test must contain the exact stored canonical URL.");
        db.update("insert into card_qa_events(id,card_id,admin_user_id,qa_cycle,test_type,passed,observed_url,notes) "+
            "values(?,?,?,?,?,?,?,?)", UUID.randomUUID(),id,who,card.qaCycle,request.testType(),
            request.passed(),observed,request.notes()==null?"":request.notes().strip());
        event(id,who,"QA_"+request.testType(),card.status,card.status,
            request.passed() && match?"MATCH":"FAIL_OR_MISMATCH");
        return dto(find(id,false));
    }
    private void revokeActive(UUID cardId) {
        db.update("update card_activations set revoked_at=now() where card_id=? and consumed_at is null and revoked_at is null",
            cardId);
    }
    private String email(String value){
        String normalized=value.strip().toLowerCase(Locale.ROOT);
        if(!EMAIL.matcher(normalized).matches())throw new ApiFailure(HttpStatus.BAD_REQUEST,
            "INVALID_EMAIL","Use a valid intended recipient email.");
        return normalized;
    }
    @Transactional
    public CardDtos.Message invite(String principal,UUID id,CardDtos.Invite request){
        UUID who=admin(principal).getId();Row card=find(id,true);
        if(!card.demo) {
            commercialGuard(card,"ACTIVATION",null);
            var recipients=db.query("select u.email from orders o join users u on u.id=o.owner_user_id where o.id=?",
                (rs,n)->rs.getString(1),card.orderId);
            if(recipients.size()!=1 || !recipients.get(0).equalsIgnoreCase(request.email().strip()))
                throw new ApiFailure(HttpStatus.FORBIDDEN,"RECIPIENT_MISMATCH",
                    "Commercial activation must be addressed to the order's verified owner.");
        }else policy.requireDemo();
        if(!(card.status.equals("QA_PASSED") || card.status.equals("ASSIGNED")))
            throw conflict("INVITATION_NOT_ALLOWED","The card needs a passed physical QA before invitation.");
        String recipient=email(request.email());
        revokeActive(id);
        String raw=TokenHashes.randomToken();
        db.update("insert into card_activations(id,card_id,intended_email,token_hash,issued_by,expires_at) "+
            "values(?,?,?,?,?,?)",UUID.randomUUID(),id,recipient,TokenHashes.sha256(raw),who,
            java.sql.Timestamp.from(Instant.now().plus(Duration.ofHours(invitationHours))));
        if(card.status.equals("QA_PASSED"))advance(card,who,"ASSIGNED","INVITATION_ISSUED","Recipient identity withheld from event",0);
        else event(id,who,"INVITATION_REISSUED",card.status,card.status,"Prior invitation revoked");
        mail.invitation(recipient,raw,card.reference);
        return new CardDtos.Message("Invitation sent to the intended recipient.");
    }
    @Transactional
    public CardDtos.Message revoke(String principal,UUID id){
        UUID who=admin(principal).getId();Row card=find(id,true);
        if(!card.status.equals("ASSIGNED"))throw conflict("INVALID_TRANSITION","No pending card invitation.");
        revokeActive(id);
        advance(card,who,"QA_PASSED","INVITATION_REVOKED","Activation invitation cancelled",0);
        return new CardDtos.Message("Invitation revoked.");
    }
    private record Invitation(UUID cardId,String recipient,Instant expiry,boolean consumed,boolean revoked){}
    private Invitation invitation(String raw,boolean lock) {
        if(raw==null || !TOKEN.matcher(raw).matches())return null;
        var rows=db.query("select card_id,intended_email,expires_at,consumed_at,revoked_at from card_activations "+
            "where token_hash=?"+(lock?" for update":""),
            (rs,n)->new Invitation((UUID)rs.getObject(1),rs.getString(2),rs.getTimestamp(3).toInstant(),
                rs.getTimestamp(4)!=null,rs.getTimestamp(5)!=null),TokenHashes.sha256(raw));
        return rows.stream().findFirst().orElse(null);
    }
    private ApiFailure invalidInvitation(){
        return new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_INVITATION","Invitation is invalid, expired or already used.");
    }
    private void checkInvite(Invitation inv,UserAccount owner) {
        if(inv==null || inv.consumed || inv.revoked || !inv.expiry.isAfter(Instant.now()))
            throw invalidInvitation();
        if(!inv.recipient.equals(owner.getEmail()))
            throw new ApiFailure(HttpStatus.FORBIDDEN,"EMAIL_MISMATCH","Sign in using the email addressed by the invitation.");
        if(owner.getEmailVerifiedAt()==null)
            throw new ApiFailure(HttpStatus.FORBIDDEN,"EMAIL_UNVERIFIED","Verify your account email before activating.");
    }
    private void throttle(String email,String ip){
        rate.check("activation",ip+"|"+email,12,Duration.ofHours(1));
    }
    @Transactional(readOnly=true)
    public CardDtos.InvitationPreview preview(String principal,String token,String ip){
        UserAccount user=customer(principal);
        throttle(user.getEmail(),ip);
        Invitation inv=invitation(token,false);
        try {
            checkInvite(inv,user);
            Row card=find(inv.cardId,false);
            commercialGuard(card,"ACTIVATION",user.getId());
            if(!card.status.equals("ASSIGNED"))throw invalidInvitation();
            return new CardDtos.InvitationPreview(card.reference,user.getEmail(),card.status,
                inv.expiry,profiles.findByOwnerId(user.getId()).isPresent());
        }catch(ApiFailure ex){
            audit.attempt(null,user.getId(),"PREVIEW_REJECTED");
            throw ex;
        }
    }
    @Transactional
    public CardDtos.Card redeem(String principal,String token,String ip) {
        UserAccount user=customer(principal);
        throttle(user.getEmail(),ip);
        Invitation inv=invitation(token,true);
        try {
            checkInvite(inv,user);
            Row card=find(inv.cardId,true);
            commercialGuard(card,"ACTIVATION",user.getId());
            if(!card.status.equals("ASSIGNED") || card.userId!=null)throw invalidInvitation();
            Profile profile=profiles.findByOwnerId(user.getId()).orElseThrow(() ->
                new ApiFailure(HttpStatus.CONFLICT,"PROFILE_REQUIRED","Create your primary digital profile before activation."));
            if(profile.getStatus().equals("SUSPENDED"))
                throw new ApiFailure(HttpStatus.FORBIDDEN,"PROFILE_SUSPENDED","This profile cannot receive cards.");
            int changed=db.update("update cards set assigned_user_id=?,profile_id=?,status='ACTIVE',activated_at=now(),updated_at=now(),version=version+1 "+
                "where id=? and status='ASSIGNED' and version=?",
                user.getId(),profile.getId(),card.id,card.version);
            if(changed!=1)throw invalidInvitation();
            int used=db.update("update card_activations set consumed_at=now() where token_hash=? and consumed_at is null and revoked_at is null "+
                "and expires_at>now()",TokenHashes.sha256(token));
            if(used!=1)throw invalidInvitation();
            event(card.id,user.getId(),"CARD_ACTIVATED","ASSIGNED","ACTIVE","Verified recipient confirmed ownership");
            db.update("insert into card_activation_attempts(id,card_id,actor_user_id,outcome) values(?,?,?,?)",UUID.randomUUID(),card.id,user.getId(),"REDEEMED");
            return dto(find(card.id,false));
        }catch(ApiFailure ex){
            // Attempt records remain even when a redemption transaction rolls back.
            audit.attempt(null,user.getId(),"REDEEM_REJECTED");
            throw ex;
        }
    }
    @Transactional(readOnly=true)
    public List<CardDtos.Card> myCards(String principal){
        UUID owner=customer(principal).getId();
        return db.query(SELECT+" where c.assigned_user_id=? order by c.created_at desc",
            this::read,owner).stream().map(this::dto).toList();
    }
    @Transactional(readOnly=true)
    public byte[] qrAdmin(String principal,UUID id,CardQrService qr){
        admin(principal);return qr.png(find(id,false).url);
    }
    @Transactional(readOnly=true)
    public byte[] qrMine(String principal,UUID id,CardQrService qr){
        UUID owner=customer(principal).getId();Row card=find(id,false);
        if(!owner.equals(card.userId) || !card.status.equals("ACTIVE"))throw notFound();
        return qr.png(card.url);
    }
    @Transactional
    public CardDtos.Card disableAdmin(String principal,UUID id,String reason) {
        UUID who=admin(principal).getId();Row card=find(id,true);
        if(Set.of("DISABLED","LOST","REPLACED").contains(card.status))
            throw conflict("ALREADY_TERMINAL","This card has already been disabled.");
        revokeActive(id);
        advance(card,who,reason,"CARD_"+reason,"Administratively closed",0);
        return dto(find(id,false));
    }
    @Transactional
    public CardDtos.Card disableOwner(String principal,UUID id,String reason){
        UUID who=customer(principal).getId();Row card=find(id,true);
        if(!who.equals(card.userId))throw notFound();
        if(!card.status.equals("ACTIVE"))throw conflict("INVALID_TRANSITION","Only active cards can be disabled.");
        if(!Set.of("DISABLED","LOST").contains(reason))
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_STATUS","Customers may disable or report a lost card.");
        advance(card,who,reason,"CUSTOMER_"+reason,"Owner blocked this physical card",0);
        return dto(find(id,false));
    }
    @Transactional(readOnly=true)
    public String resolve(String publicToken) {
        if(publicToken==null || !publicToken.matches("^[A-Za-z0-9_-]{22}$"))return null;
        Row card=byToken(publicToken);
        if(card==null || (card.demo && !policy.demoPermitted()) || !card.status.equals("ACTIVE") || card.profileId==null)return null;
        var result=db.query("select p.slug from profiles p where p.id=? and p.owner_user_id=? and p.publication_status='PUBLISHED'",
            (rs,n)->rs.getString(1),card.profileId,card.userId);
        if(result.isEmpty())return null;
        // The origin is derived from the server-issued immutable canonical URL.
        return java.net.URI.create(card.url).resolve("/p/"+result.get(0)).toString();
    }
}

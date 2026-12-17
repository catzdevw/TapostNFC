package ph.tapost.commerce;

import java.net.URI;
import java.sql.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import ph.tapost.accounts.UserAccount;
import ph.tapost.accounts.UserAccountRepository;
import ph.tapost.common.web.ApiFailure;

@Service
public class OrderOperationsService {
    private final JdbcTemplate db;
    private final UserAccountRepository users;
    private final JavaMailSender sender;
    private final PaymentProofStorage proofs;
    private final CommercialIssuancePolicy release;
    private final String from, paymentInstructions;
    private final Set<String> methods;
    public OrderOperationsService(JdbcTemplate db,UserAccountRepository users,JavaMailSender sender,
        PaymentProofStorage proofs,CommercialIssuancePolicy release,
        @Value("${tapost.mail-from}") String from,
        @Value("${tapost.payments.instructions:}") String paymentInstructions,
        @Value("${tapost.payments.methods:}") String allowedMethods){
        this.db=db;this.users=users;this.sender=sender;this.proofs=proofs;this.release=release;
        this.from=from;this.paymentInstructions=paymentInstructions.strip();
        this.methods=Set.copyOf(Arrays.stream(allowedMethods.split(",")).map(String::strip)
            .filter(s->Set.of("BANK_TRANSFER","GCASH","MAYA","OTHER_APPROVED").contains(s)).toList());
    }
    private ApiFailure fail(HttpStatus status,String code,String message){return new ApiFailure(status,code,message);}
    private UserAccount actor(String email,String role){
        return users.findByEmail(email.toLowerCase(Locale.ROOT))
            .filter(u->role.equals(u.getRole()) && "ACTIVE".equals(u.getStatus()))
            .orElseThrow(()->fail(HttpStatus.FORBIDDEN,"ACCESS_DENIED","Account does not have permission."));
    }
    private UUID admin(String email){return actor(email,"ADMIN").getId();}
    private UUID customer(String email){
        var u=actor(email,"CUSTOMER");
        if(u.getEmailVerifiedAt()==null)throw fail(HttpStatus.FORBIDDEN,"EMAIL_UNVERIFIED","Verify your email.");
        return u.getId();
    }
    private static Instant instant(ResultSet rs,String key)throws SQLException{
        Timestamp ts=rs.getTimestamp(key);return ts==null?null:ts.toInstant();
    }
    private static Long money(ResultSet rs,String key)throws SQLException{
        long n=rs.getLong(key);return rs.wasNull()?null:n;
    }
    private CommerceDtos.OrderRow read(ResultSet rs,int n)throws SQLException{
        return new CommerceDtos.OrderRow((UUID)rs.getObject("id"),rs.getString("reference"),
            rs.getString("customer_name"),rs.getString("email"),rs.getString("contact_number"),
            rs.getString("product_code"),rs.getInt("quantity"),rs.getString("customization_preferences"),
            rs.getString("business_name"),rs.getString("delivery_details"),rs.getString("additional_message"),
            rs.getString("fulfillment_status"),rs.getString("payment_status"),
            money(rs,"total_centavos"),rs.getInt("quote_version"),(UUID)rs.getObject("owner_user_id"),
            rs.getInt("allocated_count"),rs.getBoolean("has_artwork"),instant(rs,"created_at"),
            rs.getLong("version"));
    }
    private static final String ORDERS="select o.*,"+
        "(select count(*) from order_card_allocations a where a.order_id=o.id and a.released_at is null) as allocated_count,"+
        "exists(select 1 from assets a where a.order_id=o.id) as has_artwork from orders o";
    private CommerceDtos.OrderRow locked(UUID id){
        return db.query(ORDERS+" where o.id=? for update of o",this::read,id)
            .stream().findFirst().orElseThrow(()->fail(HttpStatus.NOT_FOUND,"ORDER_NOT_FOUND","Order not found."));
    }
    private CommerceDtos.OrderRow fetch(UUID id){
        return db.query(ORDERS+" where o.id=?",this::read,id)
            .stream().findFirst().orElseThrow(()->fail(HttpStatus.NOT_FOUND,"ORDER_NOT_FOUND","Order not found."));
    }
    private CommerceDtos.OrderRow own(UUID id,UUID user){
        CommerceDtos.OrderRow o=fetch(id);
        if(!user.equals(o.ownerId()))throw fail(HttpStatus.NOT_FOUND,"ORDER_NOT_FOUND","Order not found.");
        return o;
    }
    private void must(boolean ok,String code,String message){
        if(!ok)throw fail(HttpStatus.CONFLICT,code,message);
    }
    private void update(UUID order,String field,String status,String expected){
        int changed=db.update("update orders set "+field+"=?,version=version+1,updated_at=now() "+
            "where id=? and "+field+"=?",status,order,expected);
        must(changed==1,"STATE_CHANGED","Order changed. Reload and retry.");
    }
    private void event(UUID order,UUID actor,String type,String before,String after,String details){
        db.update("insert into order_events(id,order_id,actor_user_id,event_type,previous_status,next_status,details) values(?,?,?,?,?,?,?)",
            UUID.randomUUID(),order,actor,type,before,after,details==null?"":details.substring(0,Math.min(300,details.length())));
    }
    private void paymentEvent(UUID order,UUID sub,UUID actor,String type,String old,String next,Long amount,String details){
        db.update("insert into payment_events(id,order_id,submission_id,actor_user_id,event_type,previous_status,next_status,amount_centavos,details) values(?,?,?,?,?,?,?,?,?)",
            UUID.randomUUID(),order,sub,actor,type,old,next,amount,details==null?"":details.substring(0,Math.min(300,details.length())));
    }
    private void pageCheck(int page,int size){
        if(page<0||page>100000||size<1||size>100)throw fail(HttpStatus.BAD_REQUEST,"INVALID_PAGE","Invalid page.");
    }

    @Transactional(readOnly=true)
    public Page<CommerceDtos.OrderRow> adminList(String email,int page,int size,String search,String state){
        admin(email);pageCheck(page,size);
        String q="%"+(search==null?"":search.strip().replace("%","\\%").replace("_","\\_"))+"%";
        String s=state==null?"":state.strip();
        String where=" where (o.reference ilike ? escape '\\' or o.email ilike ? escape '\\' or o.customer_name ilike ? escape '\\') "+
            "and (?='' or o.fulfillment_status=? or o.payment_status=?)";
        Long count=db.queryForObject("select count(*) from orders o"+where,Long.class,q,q,q,s,s,s);
        var rows=db.query(ORDERS+where+" order by o.created_at desc,o.id desc limit ? offset ?",
            this::read,q,q,q,s,s,s,size,page*size);
        return new PageImpl<>(rows,PageRequest.of(page,size),count==null?0:count);
    }
    @Transactional(readOnly=true)
    public CommerceDtos.OrderDetail detail(String principal,UUID id,boolean isAdmin){
        if(isAdmin)admin(principal);else own(id,customer(principal));
        CommerceDtos.OrderRow row=fetch(id);
        var quotes=db.query("select quotation_version,unit_price_centavos,quantity,items_centavos,shipping_centavos,"+
            "adjustment_centavos,total_centavos,notes,approved_at from order_quotations where order_id=? order by quotation_version desc",
            (rs,n)->new CommerceDtos.QuoteRow(rs.getInt(1),rs.getLong(2),rs.getInt(3),rs.getLong(4),
                rs.getLong(5),rs.getLong(6),rs.getLong(7),isAdmin?rs.getString(8):"",
                rs.getTimestamp(9).toInstant()),id);
        var payments=db.query("select id,method,payment_reference,claimed_centavos,review_status,proof_key,"+
            "created_at,reviewed_at,review_notes from payment_submissions where order_id=? order by created_at desc",
            (rs,n)->new CommerceDtos.PaymentRow((UUID)rs.getObject(1),rs.getString(2),rs.getString(3),
                rs.getLong(4),rs.getString(5),rs.getString(6)!=null,rs.getTimestamp(7).toInstant(),
                rs.getTimestamp(8)==null?null:rs.getTimestamp(8).toInstant(),
                isAdmin?rs.getString(9):null),id);
        var events=db.query("select event_type,previous_status,next_status,details,created_at from order_events where order_id=? order by created_at,id",
            (rs,n)->new CommerceDtos.Event(rs.getString(1),rs.getString(2),rs.getString(3),
                isAdmin?rs.getString(4):"",rs.getTimestamp(5).toInstant()),id);
        var moneyEvents=isAdmin?db.query("select event_type,previous_status,next_status,details,created_at "+
            "from payment_events where order_id=? order by created_at,id",
            (rs,n)->new CommerceDtos.Event(rs.getString(1),rs.getString(2),rs.getString(3),rs.getString(4),
                rs.getTimestamp(5).toInstant()),id):List.<CommerceDtos.Event>of();
        var cards=db.query("select card_id from order_card_allocations where order_id=? and released_at is null order by allocated_at",
            (rs,n)->(UUID)rs.getObject(1),id);
        return new CommerceDtos.OrderDetail(row,quotes,payments,events,moneyEvents,cards,shipment(id));
    }
    private CommerceDtos.ShipmentRow shipment(UUID id){
        return db.query("select courier,shipment_reference,tracking_url,shipped_at,delivered_at,notes "+
            "from order_shipments where order_id=?",
            (rs,n)->new CommerceDtos.ShipmentRow(rs.getString(1),rs.getString(2),rs.getString(3),
                rs.getTimestamp(4).toInstant(),rs.getTimestamp(5)==null?null:rs.getTimestamp(5).toInstant(),
                rs.getString(6)),id).stream().findFirst().orElse(null);
    }
    @Transactional(readOnly=true)
    public List<CommerceDtos.CustomerOrder> myOrders(String principal){
        UUID user=customer(principal);
        return db.query("select id,reference,product_code,quantity,fulfillment_status,payment_status,total_centavos,"+
            "currency,created_at from orders where owner_user_id=? order by created_at desc",
            (rs,n)->new CommerceDtos.CustomerOrder((UUID)rs.getObject(1),rs.getString(2),rs.getString(3),
                rs.getInt(4),rs.getString(5),rs.getString(6),money(rs,"total_centavos"),
                rs.getString(8),paymentInstructions,shipment((UUID)rs.getObject(1)),
                rs.getTimestamp(9).toInstant()),user);
    }
    @Transactional(readOnly=true)
    public CommerceDtos.OrderDetail myDetail(String principal,UUID id){return detail(principal,id,false);}
    @Transactional
    public CommerceDtos.OrderDetail quote(String principal,UUID id,CommerceDtos.Quote input){
        UUID actor=admin(principal);var o=locked(id);
        must(o.fulfillmentStatus().equals("PENDING_REVIEW") && o.paymentStatus().equals("UNPAID"),
            "QUOTE_LOCKED","Only unapproved, unpaid orders may be requoted.");
        long items,total;
        try{
            items=Math.multiplyExact(input.unitCentavos(),o.quantity());
            total=Math.addExact(Math.addExact(items,input.shippingCentavos()),input.adjustmentCentavos());
        }catch(ArithmeticException ex){throw fail(HttpStatus.BAD_REQUEST,"INVALID_AMOUNT","Amount overflow.");}
        if(total<=0 || total>100_000_000_000L || items>100_000_000_000L ||
            input.shippingCentavos()>100_000_000_000L ||
            input.adjustmentCentavos() < -Math.addExact(items,input.shippingCentavos()))
            throw fail(HttpStatus.BAD_REQUEST,"INVALID_AMOUNT","A positive, bounded quotation is required.");
        int next=o.quoteVersion()+1;
        db.update("insert into order_quotations(id,order_id,quotation_version,unit_price_centavos,quantity,items_centavos,"+
            "shipping_centavos,adjustment_centavos,total_centavos,notes,approved_by) values(?,?,?,?,?,?,?,?,?,?,?)",
            UUID.randomUUID(),id,next,input.unitCentavos(),o.quantity(),items,input.shippingCentavos(),
            input.adjustmentCentavos(),total,input.notes()==null?"":input.notes().strip(),actor);
        db.update("update orders set quote_version=?,total_centavos=?,quotation_approved_by=?,quotation_approved_at=now(),"+
            "updated_at=now(),version=version+1 where id=?",next,total,actor,id);
        event(id,actor,"QUOTATION_VERSIONED",o.fulfillmentStatus(),o.fulfillmentStatus(),"Version "+next);
        return detail(principal,id,true);
    }
    @Transactional
    public CommerceDtos.OrderDetail approve(String principal,UUID id){
        UUID actor=admin(principal);var o=locked(id);
        must(o.fulfillmentStatus().equals("PENDING_REVIEW") && o.paymentStatus().equals("UNPAID")
            && o.quoteVersion()>0 && o.totalCentavos()!=null && o.totalCentavos()>0,
            "QUOTE_REQUIRED","An approved quotation is required before payment instructions.");
        if(methods.isEmpty()||paymentInstructions.isBlank())
            throw fail(HttpStatus.CONFLICT,"PAYMENT_SETUP_MISSING","Configure approved manual payment methods and instructions.");
        update(id,"fulfillment_status","AWAITING_PAYMENT","PENDING_REVIEW");
        event(id,actor,"ORDER_APPROVED","PENDING_REVIEW","AWAITING_PAYMENT","Approved quote v"+o.quoteVersion());
        SimpleMailMessage email=new SimpleMailMessage();
        email.setFrom(from);email.setTo(o.email());
        email.setSubject("StraightUp quotation approved — "+o.reference());
        email.setText("Your StraightUp quotation totals PHP "+
            java.math.BigDecimal.valueOf(o.totalCentavos(),2).toPlainString()+
            ".\n\nPayment instructions:\n"+paymentInstructions+
            "\n\nPlease claim your order in your verified customer dashboard and submit a payment reference. "+
            "Payment claims will be independently verified; do not consider a screenshot proof of payment.");
        sender.send(email);
        return detail(principal,id,true);
    }
    @Transactional
    public CommerceDtos.OrderDetail submitPayment(String principal,UUID id,CommerceDtos.Payment request,MultipartFile proof){
        UUID actor=customer(principal);var o=locked(id);
        if(!actor.equals(o.ownerId()))throw fail(HttpStatus.NOT_FOUND,"ORDER_NOT_FOUND","Order not found.");
        var prior=db.query("select order_id,customer_user_id,quotation_version,method,payment_reference,"+
            "claimed_centavos from payment_submissions where idempotency_key=?",
            (rs,n)->new Object[]{(UUID)rs.getObject(1),(UUID)rs.getObject(2),rs.getInt(3),
                rs.getString(4),rs.getString(5),rs.getLong(6)},request.idempotencyKey());
        if(!prior.isEmpty()){
            Object[] p=prior.get(0);
            if(id.equals(p[0]) && actor.equals(p[1]) && ((Integer)p[2])==o.quoteVersion() &&
                p[3].equals(request.method()) && p[4].equals(request.reference().strip()) &&
                ((Long)p[5])==request.amountCentavos())
                return detail(principal,id,false);
            throw fail(HttpStatus.CONFLICT,"IDEMPOTENCY_CONFLICT",
                "This key already belongs to a different payment, customer, order or quotation.");
        }
        must(o.fulfillmentStatus().equals("AWAITING_PAYMENT") &&
            Set.of("UNPAID","REJECTED").contains(o.paymentStatus()) && o.totalCentavos()!=null,
            "PAYMENT_NOT_ALLOWED","Payment submission is not allowed in this order state.");
        if(!methods.contains(request.method()))
            throw fail(HttpStatus.BAD_REQUEST,"PAYMENT_METHOD_UNAVAILABLE","That payment method is not configured.");
        if(request.amountCentavos()!=o.totalCentavos())
            throw fail(HttpStatus.BAD_REQUEST,"AMOUNT_MISMATCH","Claimed payment must equal the approved quotation.");
        if(request.reference().strip().length()<4)
            throw fail(HttpStatus.BAD_REQUEST,"INVALID_REFERENCE","A payment reference is required.");
        PaymentProofStorage.Proof uploaded=proofs.save(id,proof);
        UUID submission=UUID.randomUUID();
        db.update("insert into payment_submissions(id,order_id,customer_user_id,quotation_version,method,"+
            "payment_reference,claimed_centavos,idempotency_key,proof_bucket,proof_key) values(?,?,?,?,?,?,?,?,?,?)",
            submission,id,actor,o.quoteVersion(),request.method(),request.reference().strip(),
            request.amountCentavos(),request.idempotencyKey(),
            uploaded==null?null:uploaded.bucket(),uploaded==null?null:uploaded.key());
        update(id,"payment_status","PENDING_CONFIRMATION",o.paymentStatus());
        paymentEvent(id,submission,actor,"PAYMENT_CLAIMED",o.paymentStatus(),"PENDING_CONFIRMATION",
            request.amountCentavos(),"Claim awaiting independent provider verification");
        return detail(principal,id,false);
    }
    private record Pending(UUID id,long amount,int quoteVersion,String method,String reference){}
    private Pending pending(UUID order,UUID id){
        return db.query("select id,claimed_centavos,quotation_version,method,payment_reference "+
            "from payment_submissions where order_id=? and id=? and review_status='PENDING' for update",
            (rs,n)->new Pending((UUID)rs.getObject(1),rs.getLong(2),rs.getInt(3),rs.getString(4),rs.getString(5)),
            order,id).stream().findFirst().orElseThrow(()->fail(HttpStatus.CONFLICT,"NO_PENDING_PAYMENT","No pending claim to review."));
    }
    @Transactional
    public CommerceDtos.OrderDetail reviewPayment(String principal,UUID order,CommerceDtos.Review input,boolean accepted){
        UUID actor=admin(principal);var o=locked(order);
        must(o.paymentStatus().equals("PENDING_CONFIRMATION") &&
            o.fulfillmentStatus().equals("AWAITING_PAYMENT"),
            "PAYMENT_NOT_REVIEWABLE","The payment claim is no longer pending.");
        if(accepted && !input.fundsConfirmed())
            throw fail(HttpStatus.BAD_REQUEST,"EXTERNAL_VERIFICATION_REQUIRED",
                "An administrator must attest checking settled funds with the actual provider.");
        Pending p=pending(order,input.submissionId());
        must(p.amount==o.totalCentavos() && p.quoteVersion==o.quoteVersion(),
            "QUOTE_MISMATCH","The claim does not match the approved quotation.");
        String state=accepted?"PAID":"REJECTED";
        db.update("update payment_submissions set review_status=?,reviewed_by=?,reviewed_at=now(),review_notes=? where id=?",
            accepted?"APPROVED":"REJECTED",actor,input.notes()==null?"":input.notes().strip(),p.id);
        update(order,"payment_status",state,"PENDING_CONFIRMATION");
        paymentEvent(order,p.id,actor,accepted?"PAYMENT_VERIFIED":"PAYMENT_REJECTED",
            "PENDING_CONFIRMATION",state,p.amount,
            accepted?"Administrator attested independent external funds verification":"Claim rejected after review");
        event(order,actor,accepted?"PAYMENT_VERIFIED":"PAYMENT_REJECTED",o.fulfillmentStatus(),o.fulfillmentStatus(),
            accepted?"Verified external funds":"Customer may resubmit after rejection");
        return detail(principal,order,true);
    }
    private List<UUID> allocations(UUID id){
        return db.query("select card_id from order_card_allocations where order_id=? and released_at is null",
            (rs,n)->(UUID)rs.getObject(1),id);
    }
    @Transactional
    public CommerceDtos.OrderDetail reserve(String principal,UUID id){
        UUID actor=admin(principal);release.require();
        var o=locked(id);
        must(o.paymentStatus().equals("PAID") &&
            Set.of("AWAITING_PAYMENT","IN_PRODUCTION","QA_BLOCKED").contains(o.fulfillmentStatus()),
            "PAYMENT_REQUIRED","Verified payment is required before commercial allocation.");
        must(allocations(id).isEmpty(),"ALREADY_ALLOCATED","This order already has reserved cards.");
        // Row locks and SKIP LOCKED prevent simultaneous administrators reserving one blank.
        var candidate=db.query("select c.id from cards c join inventory_batches b on b.id=c.batch_id "+
            "where c.demo=false and b.mode='COMMERCIAL' and c.status='IN_STOCK' and c.order_id is null "+
            "order by c.created_at,c.id limit ? for update of c skip locked",
            (rs,n)->(UUID)rs.getObject(1),o.quantity());
        must(candidate.size()==o.quantity(),"INSUFFICIENT_STOCK","Not enough registered commercial NTAG213 cards.");
        for(UUID card:candidate){
            int updated=db.update("update cards set status='RESERVED',order_id=?,version=version+1,updated_at=now() "+
                "where id=? and status='IN_STOCK' and order_id is null",id,card);
            must(updated==1,"STOCK_CHANGED","Card was reserved by another operator.");
            db.update("insert into order_card_allocations(id,order_id,card_id,allocated_by) values(?,?,?,?)",
                UUID.randomUUID(),id,card,actor);
            db.update("insert into order_allocation_events(id,order_id,card_id,actor_user_id,action) values(?,?,?,?,'ALLOCATED')",
                UUID.randomUUID(),id,card,actor);
            db.update("insert into card_events(id,card_id,actor_user_id,event_type,previous_status,next_status,details) "+
                "values(?,?,?,'ORDER_RESERVED','IN_STOCK','RESERVED','Commercial paid-order reservation')",
                UUID.randomUUID(),card,actor);
        }
        if(!o.fulfillmentStatus().equals("IN_PRODUCTION"))
            update(id,"fulfillment_status","IN_PRODUCTION",o.fulfillmentStatus());
        event(id,actor,"CARDS_ALLOCATED",o.fulfillmentStatus(),"IN_PRODUCTION",
            candidate.size()+" non-demo cards reserved");
        return detail(principal,id,true);
    }
    @Transactional
    public CommerceDtos.OrderDetail releaseReserved(String principal,UUID id){
        UUID actor=admin(principal);var o=locked(id);
        must(Set.of("IN_PRODUCTION","QA_BLOCKED").contains(o.fulfillmentStatus()),
            "INVALID_STATE","Only unprinted reservations can be released.");
        List<UUID> ids=allocations(id);must(!ids.isEmpty(),"NOT_ALLOCATED","Nothing reserved.");
        for(UUID card:ids){
            int count=db.update("update cards set status='IN_STOCK',order_id=null,version=version+1,updated_at=now() "+
                "where id=? and order_id=? and status='RESERVED'",card,id);
            must(count==1,"PRODUCTION_STARTED","Printed or encoded cards cannot be released for reuse.");
            db.update("update order_card_allocations set released_by=?,released_at=now() "+
                "where order_id=? and card_id=? and released_at is null",actor,id,card);
            db.update("insert into order_allocation_events(id,order_id,card_id,actor_user_id,action) "+
                "values(?,?,?,?,'RELEASED')",UUID.randomUUID(),id,card,actor);
            db.update("insert into card_events(id,card_id,actor_user_id,event_type,previous_status,next_status,details) "+
                "values(?,?,?,'ORDER_RELEASED','RESERVED','IN_STOCK','Pre-print allocation released')",
                UUID.randomUUID(),card,actor);
        }
        event(id,actor,"RESERVATION_RELEASED",o.fulfillmentStatus(),o.fulfillmentStatus(),
            ids.size()+" allocations returned to stock");
        return detail(principal,id,true);
    }
    @Transactional
    public CommerceDtos.OrderDetail qaBlocked(String principal,UUID id,CommerceDtos.Reason input){
        UUID actor=admin(principal);var o=locked(id);
        must(o.fulfillmentStatus().equals("IN_PRODUCTION"),"INVALID_STATE","Order is not in production.");
        update(id,"fulfillment_status","QA_BLOCKED","IN_PRODUCTION");
        event(id,actor,"QA_BLOCKED","IN_PRODUCTION","QA_BLOCKED",input.notes());
        return detail(principal,id,true);
    }
    @Transactional
    public CommerceDtos.OrderDetail ready(String principal,UUID id){
        UUID actor=admin(principal);var o=locked(id);
        must(o.paymentStatus().equals("PAID") &&
            Set.of("IN_PRODUCTION","QA_BLOCKED").contains(o.fulfillmentStatus()),
            "INVALID_STATE","Verified payment and active production are required.");
        List<UUID> ids=allocations(id);
        must(ids.size()==o.quantity(),"ALLOCATION_INCOMPLETE","Allocated card quantity does not match order.");
        for(UUID card:ids){
            var status=db.queryForObject("select status from cards where id=?",String.class,card);
            must("QA_PASSED".equals(status),"QA_INCOMPLETE","Every physical card must pass both NFC and QR QA.");
        }
        update(id,"fulfillment_status","READY_TO_SHIP",o.fulfillmentStatus());
        event(id,actor,"READY_TO_SHIP",o.fulfillmentStatus(),"READY_TO_SHIP","Paid, allocated, QA-passed quantity verified");
        return detail(principal,id,true);
    }
    private void validTracking(String url){
        if(url==null||url.isBlank())return;
        try{
            URI uri=URI.create(url);
            if(!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost()==null ||
                uri.getRawUserInfo()!=null)throw new IllegalArgumentException();
        }catch(Exception ex){throw fail(HttpStatus.BAD_REQUEST,"INVALID_TRACKING_URL","Use a secure HTTPS tracking URL.");}
    }
    @Transactional
    public CommerceDtos.OrderDetail ship(String principal,UUID id,CommerceDtos.Shipment input){
        UUID actor=admin(principal);var o=locked(id);
        must(o.fulfillmentStatus().equals("READY_TO_SHIP") && o.paymentStatus().equals("PAID"),
            "NOT_READY_TO_SHIP","Paid and QA-passed cards must be ready before dispatch.");
        release.require();validTracking(input.trackingUrl());
        db.update("insert into order_shipments(id,order_id,courier,shipment_reference,tracking_url,shipped_by,notes) "+
            "values(?,?,?,?,?,?,?)",UUID.randomUUID(),id,input.courier().strip(),
            input.reference().strip(),input.trackingUrl()==null?"":input.trackingUrl().strip(),actor,
            input.notes()==null?"":input.notes().strip());
        update(id,"fulfillment_status","SHIPPED","READY_TO_SHIP");
        event(id,actor,"ORDER_DISPATCHED","READY_TO_SHIP","SHIPPED","Courier and tracking stored privately");
        return detail(principal,id,true);
    }
    @Transactional
    public CommerceDtos.OrderDetail deliver(String principal,UUID id,CommerceDtos.Reason input){
        UUID actor=admin(principal);var o=locked(id);
        must(o.fulfillmentStatus().equals("SHIPPED"),"NOT_SHIPPED","Dispatch must precede delivery confirmation.");
        db.update("update order_shipments set delivered_by=?,delivered_at=now(),notes=? "+
            "where order_id=? and delivered_at is null",actor,input.notes(),id);
        update(id,"fulfillment_status","DELIVERED","SHIPPED");
        event(id,actor,"DELIVERY_CONFIRMED","SHIPPED","DELIVERED",input.notes());
        return detail(principal,id,true);
    }
    @Transactional
    public CommerceDtos.OrderDetail refund(String principal,UUID id,CommerceDtos.Reason input){
        UUID actor=admin(principal);var o=locked(id);
        if(!input.confirmedExternally())
            throw fail(HttpStatus.BAD_REQUEST,"REFUND_NOT_CONFIRMED","Confirm the actual external refund before recording it.");
        must(o.paymentStatus().equals("PAID") && 
            Set.of("AWAITING_PAYMENT","IN_PRODUCTION","QA_BLOCKED").contains(o.fulfillmentStatus()),
            "REFUND_REQUIRES_REVIEW","Only unshipped orders with verified payment may be marked refunded.");
        must(allocations(id).stream().allMatch(card->
            "RESERVED".equals(db.queryForObject("select status from cards where id=?",String.class,card))),
            "PRODUCTION_STARTED","Escalate production-stage refunds to a separately approved process.");
        update(id,"payment_status","REFUNDED","PAID");
        paymentEvent(id,null,actor,"EXTERNAL_REFUND_CONFIRMED","PAID","REFUNDED",o.totalCentavos(),
            "Administrator attested external full refund. "+input.notes());
        return detail(principal,id,true);
    }
    @Transactional
    public CommerceDtos.OrderDetail cancel(String principal,UUID id,CommerceDtos.Reason input){
        UUID actor=admin(principal);var o=locked(id);
        must(!Set.of("SHIPPED","DELIVERED","CANCELLED","READY_TO_SHIP").contains(o.fulfillmentStatus())
            && !Set.of("PAID","PENDING_CONFIRMATION").contains(o.paymentStatus()),
            "CANCELLATION_BLOCKED","Payment/refund and production checks must be resolved before cancellation.");
        for(UUID card:allocations(id)){
            must("RESERVED".equals(db.queryForObject("select status from cards where id=?",String.class,card)),
                "PRODUCTION_STARTED","A printed/encoded card requires a separate disposition.");
            db.update("update cards set status='IN_STOCK',order_id=null,version=version+1,updated_at=now() where id=?",
                card);
            db.update("update order_card_allocations set released_by=?,released_at=now() "+
                "where card_id=? and released_at is null",actor,card);
            db.update("insert into order_allocation_events(id,order_id,card_id,actor_user_id,action) values(?,?,?,?,'RELEASED')",
                UUID.randomUUID(),id,card,actor);
            db.update("insert into card_events(id,card_id,actor_user_id,event_type,previous_status,next_status,details) "+
                "values(?,?,?,'CANCELLED_ORDER_RELEASE','RESERVED','IN_STOCK','Unprinted reservation released by cancellation')",
                UUID.randomUUID(),card,actor);
        }
        update(id,"fulfillment_status","CANCELLED",o.fulfillmentStatus());
        event(id,actor,"ORDER_CANCELLED",o.fulfillmentStatus(),"CANCELLED",input.notes());
        return detail(principal,id,true);
    }

    @Transactional(readOnly=true)
    public CommerceDtos.Metrics metrics(String principal){
        admin(principal);
        Map<String,Long> m=new LinkedHashMap<>();
        for(String s:List.of("PENDING_REVIEW","AWAITING_PAYMENT","IN_PRODUCTION","QA_BLOCKED",
            "READY_TO_SHIP","SHIPPED","DELIVERED","CANCELLED")){
            Long n=db.queryForObject("select count(*) from orders where fulfillment_status=?",Long.class,s);
            m.put(s,n==null?0:n);
        }
        m.put("PENDING_CONFIRMATION",db.queryForObject(
            "select count(*) from orders where payment_status='PENDING_CONFIRMATION'",Long.class));
        m.put("CARDS_AWAITING_NFC",db.queryForObject(
            "select count(*) from cards where demo=false and status in ('RESERVED','PRINTED')",Long.class));
        m.put("CARDS_AWAITING_QA",db.queryForObject(
            "select count(*) from cards where demo=false and status='ENCODED'",Long.class));
        return new CommerceDtos.Metrics(m);
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> inventory(String principal){
        admin(principal);
        return db.queryForList("select b.id,b.reference,b.supplier,b.mode,b.quantity_received as received,"+
            "count(c.id) as registered,count(c.id) filter (where c.status='IN_STOCK') as available,"+
            "count(c.id) filter (where c.status='RESERVED') as reserved,"+
            "count(c.id) filter (where c.status in ('PRINTED','ENCODED','QA_PASSED','ASSIGNED')) as production,"+
            "count(c.id) filter (where c.status in ('LOST','DISABLED','REPLACED')) as terminal,"+
            "b.quantity_received-count(c.id) as unregistered "+
            "from inventory_batches b left join cards c on c.batch_id=b.id "+
            "group by b.id,b.reference,b.supplier,b.mode,b.quantity_received order by b.received_at desc limit 200");
    }
    @Transactional(readOnly=true)
    public String instructions(String principal){
        customer(principal);return paymentInstructions;
    }
    public Set<String> methods(String principal){customer(principal);return methods;}

    @Transactional(readOnly=true)
    public byte[] paymentProof(String principal,UUID order,UUID submission,boolean isAdmin){
        if(isAdmin)admin(principal);else own(order,customer(principal));
        var rows=db.query("select proof_bucket,proof_key from payment_submissions where id=? and order_id=?",
            (rs,n)->new PaymentProofStorage.Proof(rs.getString(1),rs.getString(2)),submission,order);
        if(rows.isEmpty()||rows.get(0).key()==null)
            throw fail(HttpStatus.NOT_FOUND,"PROOF_NOT_FOUND","Proof not found.");
        return proofs.read(rows.get(0));
    }
}

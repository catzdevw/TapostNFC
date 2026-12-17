package ph.tapost.orders;

import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import ph.tapost.media.PrivateArtworkStorage;
import ph.tapost.media.PrivateAssetRepository;
import ph.tapost.common.security.RateLimiter;
import ph.tapost.common.security.TokenHashes;
import ph.tapost.common.web.ApiFailure;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final PrivateAssetRepository assets;
    private final ObjectProvider<PrivateArtworkStorage> storage;
    private final JdbcTemplate jdbc;
    private final RateLimiter limits;
    public OrderService(OrderRepository orders,OrderItemRepository items,
        PrivateAssetRepository assets,ObjectProvider<PrivateArtworkStorage> storage,
        JdbcTemplate jdbc,RateLimiter limits) {
        this.orders=orders;this.items=items;this.assets=assets;this.storage=storage;
        this.jdbc=jdbc;this.limits=limits;
    }
    public record Receipt(String reference,String fulfillmentStatus,String paymentStatus) {
        public static Receipt from(OrderInquiry o) {
            return new Receipt(o.getReference(),o.getFulfillmentStatus(),o.getPaymentStatus());
        }
    }
    public record AdminRow(UUID id, boolean hasArtwork, String reference,String customerName,String email,String contactNumber,
        String productCode,int quantity,String businessName,String customizationPreferences,
        String deliveryDetails,String additionalMessage,String fulfillmentStatus,
        String paymentStatus,java.time.Instant createdAt) {
        public static AdminRow from(OrderInquiry o, boolean hasArtwork) {
            return new AdminRow(o.getId(), hasArtwork, o.getReference(),o.getCustomerName(),o.getEmail(),o.getContactNumber(),
                o.getProductCode(),o.getQuantity(),o.getBusinessName(),o.getCustomizationPreferences(),
                o.getDeliveryDetails(),o.getAdditionalMessage(),o.getFulfillmentStatus(),
                o.getPaymentStatus(),o.getCreatedAt());
        }
    }
    private static String framed(String s) {
        String v=s==null?"":s.trim();
        return v.length()+":"+v;
    }
    private String fingerprint(OrderRequest r,String artworkHash) {
        String s=framed(r.customerName())+framed(r.email().toLowerCase(Locale.ROOT))+
            framed(r.contactNumber())+framed(r.productCode())+framed(Integer.toString(r.quantity()))+
            framed(r.customizationPreferences())+framed(r.businessName())+
            framed(r.deliveryDetails())+framed(r.additionalMessage())+framed(artworkHash);
        return TokenHashes.sha256(s);
    }
    @Transactional
    public Receipt submit(OrderRequest request,String key,String remoteIp,MultipartFile artwork) {
        try { if (!UUID.fromString(key).toString().equals(key)) throw new IllegalArgumentException(); }
        catch (Exception ex) {
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_IDEMPOTENCY_KEY",
                "Provide a UUID Idempotency-Key header.");
        }
        if (!"TAPOST_STANDARD".equals(request.productCode()))
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_PRODUCT","Please choose a listed StraightUp product.");
        if (!request.privacyAccepted())
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"PRIVACY_REQUIRED","Privacy acknowledgement is required.");
        String artHash="";
        if (artwork!=null && !artwork.isEmpty()) {
            if (artwork.getSize()>5L*1024*1024)
                throw new ApiFailure(HttpStatus.UNPROCESSABLE_ENTITY,"INVALID_ARTWORK","Artwork exceeds 5 MB.");
            try { artHash=TokenHashes.sha256(java.util.HexFormat.of().formatHex(artwork.getBytes())); }
            catch (java.io.IOException ex) { throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_ARTWORK","Invalid artwork."); }
        }
        String hash=fingerprint(request,artHash);
        // Transaction-locked idempotency prevents duplicate creation even under concurrency.
        jdbc.query("select pg_advisory_xact_lock(hashtext(?))",rs->{},key);
        var existing=orders.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            if (!hash.equals(existing.get().getPayloadSha256()))
                throw new ApiFailure(HttpStatus.CONFLICT,"IDEMPOTENCY_CONFLICT",
                    "This request key was already used for different details.");
            return Receipt.from(existing.get());
        }
        limits.check("order",remoteIp,12,Duration.ofHours(1));
        String reference="TP-"+UUID.randomUUID().toString().replace("-","").substring(0,14).toUpperCase(Locale.ROOT);
        OrderInquiry order=orders.saveAndFlush(new OrderInquiry(reference,request,key,hash));
        items.save(new OrderItem(order.getId(),request.productCode(),request.quantity()));
        if (artwork!=null && !artwork.isEmpty()) {
            PrivateArtworkStorage store=storage.getIfAvailable();
            if (store==null) throw new ApiFailure(HttpStatus.UNPROCESSABLE_ENTITY,"ARTWORK_UNAVAILABLE",
                "Artwork upload is not configured for this environment.");
            assets.save(store.store(order.getId(),artwork));
        }
        jdbc.update("insert into audit_events(event_type) values('ORDER_INQUIRY_CREATED')");
        return Receipt.from(order);
    }
    @Transactional(readOnly=true)
    public org.springframework.data.domain.Page<AdminRow> list(int page,int size) {
        if (page<0 || size<1 || size>100)
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_PAGE","Invalid page or page size.");
        return orders.findAllByOrderByCreatedAtDesc(
            org.springframework.data.domain.PageRequest.of(page,size)).map(order -> AdminRow.from(order, assets.existsByOrderId(order.getId())));
    }
}

package ph.tapost.orders;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "orders")
public class OrderInquiry {
    @Id private UUID id = UUID.randomUUID();
    @Column(nullable = false, unique = true, length = 24) private String reference;
    @Column(name="customer_name", nullable=false, length=120) private String customerName;
    @Column(nullable=false, length=320) private String email;
    @Column(name="contact_number", nullable=false, length=35) private String contactNumber;
    @Column(name="product_code", nullable=false, length=40) private String productCode;
    @Column(nullable=false) private int quantity;
    @Column(name="customization_preferences", nullable=false, length=1000) private String customizationPreferences;
    @Column(name="business_name", length=140) private String businessName;
    @Column(name="delivery_details", nullable=false, length=500) private String deliveryDetails;
    @Column(name="additional_message", length=1500) private String additionalMessage;
    @Column(name="privacy_accepted_at", nullable=false) private Instant privacyAcceptedAt;
    @Column(name="fulfillment_status", nullable=false, length=30) private String fulfillmentStatus = "PENDING_REVIEW";
    @Column(name="payment_status", nullable=false, length=30) private String paymentStatus = "UNPAID";
    @Column(name="idempotency_key", nullable=false, unique=true, length=120) private String idempotencyKey;
    @Column(name="payload_sha256", nullable=false, columnDefinition="char(64)") private String payloadSha256;
    @Column(name="created_at", nullable=false) private Instant createdAt = Instant.now();
    protected OrderInquiry() {}
    public OrderInquiry(String reference, OrderRequest req, String key, String payloadHash) {
        this.reference = reference; this.customerName = req.customerName().trim();
        this.email = req.email().trim().toLowerCase(java.util.Locale.ROOT);
        this.contactNumber = req.contactNumber().trim();
        this.productCode = req.productCode(); this.quantity = req.quantity();
        this.customizationPreferences = req.customizationPreferences().trim();
        this.businessName = req.businessName(); this.deliveryDetails = req.deliveryDetails().trim();
        this.additionalMessage = req.additionalMessage();
        this.privacyAcceptedAt = Instant.now(); this.idempotencyKey = key; this.payloadSha256 = payloadHash;
    }
    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public String getCustomerName() { return customerName; }
    public String getEmail() { return email; }
    public String getContactNumber() { return contactNumber; }
    public String getProductCode() { return productCode; }
    public int getQuantity() { return quantity; }
    public String getCustomizationPreferences() { return customizationPreferences; }
    public String getBusinessName() { return businessName; }
    public String getDeliveryDetails() { return deliveryDetails; }
    public String getAdditionalMessage() { return additionalMessage; }
    public Instant getCreatedAt() { return createdAt; }
    public String getFulfillmentStatus() { return fulfillmentStatus; }
    public String getPaymentStatus() { return paymentStatus; }
    public String getPayloadSha256() { return payloadSha256; }
}

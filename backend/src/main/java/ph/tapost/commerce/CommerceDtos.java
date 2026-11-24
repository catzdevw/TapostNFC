package ph.tapost.commerce;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public final class CommerceDtos {
    private CommerceDtos(){}
    public record Quote(@Min(1) long unitCentavos,@Min(0) long shippingCentavos,
        long adjustmentCentavos,@Size(max=500) String notes){}
    public record ClaimRequest(@NotBlank String reference){}
    public record ClaimRedeem(@NotBlank String token){}
    public record Payment(@NotBlank String method,@NotBlank @Size(max=100) String reference,
        @Min(1) long amountCentavos,@NotNull UUID idempotencyKey){}
    public record Review(@NotNull UUID submissionId,@Size(max=500) String notes,boolean fundsConfirmed){}
    public record Reason(@NotBlank @Size(max=500) String notes,boolean confirmedExternally){}
    public record Shipment(@NotBlank @Size(max=120) String courier,
        @NotBlank @Size(max=120) String reference,@Size(max=500) String trackingUrl,
        @Size(max=500) String notes){}
    public record Stock(@NotNull UUID batchId){}
    public record Batch(@NotBlank @Size(max=50) String reference,
        @NotBlank @Size(max=160) String supplier,@Min(1) @Max(10000) int quantityReceived){}
    public record Message(String message){}
    public record Metrics(Map<String,Long> counts){}
    public record OrderRow(UUID id,String reference,String customerName,String email,
        String contactNumber,String productCode,int quantity,String customizationPreferences,
        String businessName,String deliveryDetails,String additionalMessage,
        String fulfillmentStatus,String paymentStatus,Long totalCentavos,int quoteVersion,
        UUID ownerId,int allocatedCount,boolean hasArtwork,Instant createdAt,long version){}
    public record PaymentRow(UUID id,String method,String reference,long claimedCentavos,
        String reviewStatus,boolean hasProof,Instant createdAt,Instant reviewedAt,String reviewNotes){}
    public record QuoteRow(int version,long unitCentavos,int quantity,long itemsCentavos,
        long shippingCentavos,long adjustmentCentavos,long totalCentavos,
        String notes,Instant approvedAt){}
    public record Event(String type,String before,String after,String details,Instant at){}
    public record ShipmentRow(String courier,String reference,String trackingUrl,
        Instant shippedAt,Instant deliveredAt,String notes){}
    public record OrderDetail(OrderRow order,List<QuoteRow> quotes,List<PaymentRow> payments,
        List<Event> events,List<Event> paymentEvents,List<UUID> cards,ShipmentRow shipment){}
    public record CustomerOrder(UUID id,String reference,String productCode,int quantity,
        String fulfillmentStatus,String paymentStatus,Long totalCentavos,
        String currency,String paymentInstructions,ShipmentRow shipment,Instant createdAt){}
}

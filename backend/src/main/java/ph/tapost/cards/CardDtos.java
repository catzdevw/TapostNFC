package ph.tapost.cards;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;

public final class CardDtos {
    private CardDtos(){}
    public record BatchCreate(@NotBlank @Size(max=50) String reference,
        @NotBlank @Size(max=160) String supplier,
        @Min(1) @Max(10000) int quantityReceived){}
    public record Batch(UUID id,String reference,String supplier,String chipType,int quantityReceived){}
    public record Register(@NotNull UUID batchId, boolean demo){}
    public record Provision(@NotBlank @Pattern(regexp="RESERVE|PRINT|ENCODE|REWORK|FINAL_PASS") String action,
        @Size(max=300) String notes){}
    public record Qa(@NotBlank @Pattern(regexp="NFC_READBACK|QR_SCAN") String testType,
        boolean passed,@Size(max=256) String observedUrl,@Size(max=500) String notes){}
    public record Invite(@NotBlank @Email @Size(max=320) String email){}
    public record Activate(@NotBlank String token){}
    public record Disable(@NotBlank @Pattern(regexp="DISABLED|LOST|REPLACED") String status){}
    public record Event(UUID id,UUID actorId,String type,String before,String after,String details,Instant at){}
    public record QaEvent(UUID adminId,int qaCycle,String testType,boolean passed,boolean matched,String observedUrl,Instant at){}
    public record Card(UUID id,String reference,String batchReference,String chipType,
        String canonicalUrl,String status,boolean demo,UUID orderId,UUID ownerId,
        UUID profileId,Instant createdAt,Instant activatedAt,int qaCycle,long version){}
    public record CardDetail(Card card,List<Event> history,List<QaEvent> qa){}
    public record InvitationPreview(String reference,String recipientEmail,
        String status,Instant expiresAt,boolean hasPrimaryProfile){}
    public record Message(String message){}
}

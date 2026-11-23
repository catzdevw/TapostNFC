package ph.tapost.orders;
import jakarta.validation.constraints.*;
public record OrderRequest(
    @NotBlank @Size(max=120) String customerName,
    @NotBlank @Email @Size(max=320) String email,
    @NotBlank @Size(min=7,max=35) String contactNumber,
    @NotBlank String productCode,
    @Min(1) @Max(100) int quantity,
    @NotBlank @Size(max=1000) String customizationPreferences,
    @Size(max=140) String businessName,
    @NotBlank @Size(max=500) String deliveryDetails,
    @Size(max=1500) String additionalMessage,
    @AssertTrue boolean privacyAccepted
) {}

package ph.tapost.profiles;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ProfileDtos {
    private ProfileDtos(){}
    public record LinkEdit(
        @NotBlank @Pattern(regexp="SOCIAL|WEBSITE|CUSTOM") String type,
        @NotBlank @Size(max=64) String label,
        @NotBlank @Size(max=500) String url,
        boolean isPublic
    ){}
    public record Edit(
        @NotBlank @Pattern(regexp="^[a-z][a-z0-9]*(?:-[a-z0-9]+)*$",message="Use lowercase letters, digits and single hyphens.") @Size(min=3,max=64) String slug,
        @NotBlank @Size(max=120) String displayName,
        @Size(max=120) String professionalTitle,
        @Size(max=140) String businessName,
        @Size(max=500) String biography,
        @Size(max=320) String contactEmail,
        @Size(max=35) String phoneNumber,
        @Size(max=500) String websiteUrl,
        @Size(max=300) String address,
        boolean titlePublic,boolean businessPublic,boolean biographyPublic,
        boolean emailPublic,boolean phonePublic,boolean websitePublic,boolean addressPublic,
        @NotNull @Size(max=20) List<@Valid LinkEdit> links,
        Long version
    ){}
    public record LinkPublic(String type,String label,String url){}
    public record PublicProfile(UUID id,String slug,String displayName,String professionalTitle,
        String businessName,String biography,String contactEmail,String phoneNumber,
        String websiteUrl,String address,String avatarUrl,List<LinkPublic> links){}
    public record PrivateProfile(UUID id,String slug,String displayName,String professionalTitle,
        String businessName,String biography,String contactEmail,String phoneNumber,
        String websiteUrl,String address,boolean titlePublic,boolean businessPublic,
        boolean biographyPublic,boolean emailPublic,boolean phonePublic,boolean websitePublic,
        boolean addressPublic,String status,long version,boolean hasAvatar,
        Instant createdAt,Instant updatedAt,List<LinkEdit> links){}
    public record Status(String status){}
}

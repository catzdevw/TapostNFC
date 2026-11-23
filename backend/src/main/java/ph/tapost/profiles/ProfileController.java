package ph.tapost.profiles;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class ProfileController {
    private final ProfileService profiles;
    private final ProfileAvatarService avatars;
    private final VcardService vcards;
    public ProfileController(ProfileService profiles,ProfileAvatarService avatars,VcardService vcards) {
        this.profiles=profiles;this.avatars=avatars;this.vcards=vcards;
    }
    @GetMapping("/me/profile")
    public ProfileDtos.PrivateProfile own(Principal principal){return profiles.readOwn(principal.getName());}
    @PostMapping("/me/profile")
    public ResponseEntity<ProfileDtos.PrivateProfile> create(Principal p,@Valid @RequestBody ProfileDtos.Edit input){
        return ResponseEntity.status(HttpStatus.CREATED).body(profiles.create(p.getName(),input));
    }
    @PatchMapping("/me/profile")
    public ProfileDtos.PrivateProfile update(Principal p,@Valid @RequestBody ProfileDtos.Edit input){
        return profiles.update(p.getName(),input);
    }
    @GetMapping("/me/profile/preview")
    public ProfileDtos.PublicProfile preview(Principal p){return profiles.preview(p.getName());}
    @PostMapping("/me/profile/publish")
    public ProfileDtos.PrivateProfile publish(Principal p){return profiles.publish(p.getName());}
    @PostMapping("/me/profile/unpublish")
    public ProfileDtos.PrivateProfile unpublish(Principal p){return profiles.unpublish(p.getName());}
    @GetMapping("/profiles/{slug}")
    public ProfileDtos.PublicProfile publicProfile(@PathVariable String slug){return profiles.publicProfile(slug);}
    @GetMapping(value="/profiles/{slug}/vcard",produces="text/vcard")
    public ResponseEntity<byte[]> vcard(@PathVariable String slug) {
        ProfileDtos.PublicProfile view=profiles.publicProfile(slug);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,
                "attachment; filename=\""+view.slug()+".vcf\"")
            .header(HttpHeaders.CACHE_CONTROL,"no-store")
            .contentType(MediaType.parseMediaType("text/vcard; charset=utf-8"))
            .body(vcards.generate(view));
    }
    @GetMapping(value="/profiles/{slug}/avatar",produces=MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> publicAvatar(@PathVariable String slug){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(MediaType.IMAGE_PNG).body(avatars.publicAvatar(slug));
    }
    @GetMapping(value="/me/profile/avatar",produces=MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> ownAvatar(Principal p) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(MediaType.IMAGE_PNG).body(avatars.ownAvatar(p.getName()));
    }
    @PostMapping(value="/me/profile/avatar",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProfileDtos.PrivateProfile upload(Principal p,@RequestPart("file") org.springframework.web.multipart.MultipartFile file) {
        avatars.upload(p.getName(),file);
        return profiles.readOwn(p.getName());
    }
    @DeleteMapping("/me/profile/avatar")
    public ResponseEntity<Void> deleteAvatar(Principal p) {
        avatars.remove(p.getName());
        return ResponseEntity.noContent().build();
    }
    @PostMapping("/admin/profiles/{id}/suspend")
    public ProfileDtos.Status suspend(@PathVariable UUID id) {
        profiles.adminStatus(id,true);
        return new ProfileDtos.Status("SUSPENDED");
    }
    @PostMapping("/admin/profiles/{id}/restore")
    public ProfileDtos.Status restore(@PathVariable UUID id) {
        profiles.adminStatus(id,false);
        return new ProfileDtos.Status("DRAFT");
    }
}

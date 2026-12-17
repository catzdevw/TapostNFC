package ph.tapost.profiles;

import java.net.URI;
import java.time.Instant;
import java.util.*;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ph.tapost.accounts.UserAccount;
import ph.tapost.accounts.UserAccountRepository;
import ph.tapost.common.web.ApiFailure;

@Service
public class ProfileService {
    private static final Set<String> RESERVED=Set.of("admin","api","auth","login","logout",
        "register","dashboard","order","orders","terms","privacy","products","profile",
        "profiles","support","help","faq","settings","verify-email","reset-password","tapost");
    private final ProfileRepository profiles;
    private final ProfileLinkRepository links;
    private final ProfileAssetRepository assets;
    private final UserAccountRepository users;

    public ProfileService(ProfileRepository profiles,ProfileLinkRepository links,
                          ProfileAssetRepository assets,UserAccountRepository users) {
        this.profiles=profiles;this.links=links;this.assets=assets;this.users=users;
    }
    UserAccount customer(String email) {
        return users.findByEmail(email.toLowerCase(Locale.ROOT))
            .filter(u -> u.getRole().equals("CUSTOMER") && !u.getStatus().equals("SUSPENDED"))
            .orElseThrow(() -> new ApiFailure(HttpStatus.FORBIDDEN,"FORBIDDEN","Customer access required."));
    }
    Profile own(String email) {
        UserAccount account=customer(email);
        return profiles.findByOwnerId(account.getId()).orElseThrow(() ->
            new ApiFailure(HttpStatus.NOT_FOUND,"PROFILE_NOT_FOUND","Create a profile to begin."));
    }
    private void validate(ProfileDtos.Edit request) {
        if (RESERVED.contains(request.slug())) throw new ApiFailure(HttpStatus.BAD_REQUEST,"RESERVED_SLUG","Please choose a different public URL.");
        if (request.contactEmail()!=null && !request.contactEmail().isBlank()
            && !request.contactEmail().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"))
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_EMAIL","Enter a valid public contact email.");
        if (request.phoneNumber()!=null && !request.phoneNumber().isBlank()
            && !request.phoneNumber().matches("^\\+?[0-9() .-]{7,35}$"))
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_PHONE","Enter a valid contact number.");
        if (request.websiteUrl()!=null && !request.websiteUrl().isBlank()) validateWebUrl(request.websiteUrl());
        for (var link:request.links()) validateWebUrl(link.url());
    }
    static void validateWebUrl(String url) {
        try {
            URI uri=new URI(url.trim());
            String scheme=uri.getScheme();
            if (scheme==null || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))
                || uri.getHost()==null || uri.getHost().isBlank() || uri.getRawUserInfo()!=null
                || uri.getHost().contains("..") || uri.getHost().equalsIgnoreCase("localhost"))
                throw new IllegalArgumentException();
        } catch (Exception ex) {
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"INVALID_URL","Use a valid http:// or https:// link without embedded credentials.");
        }
    }
    private void saveLinks(Profile profile,List<ProfileDtos.LinkEdit> incoming) {
        links.deleteByProfileId(profile.getId());
        links.flush();
        List<ProfileLink> result=new ArrayList<>();
        for(int i=0;i<incoming.size();i++) result.add(new ProfileLink(profile.getId(),incoming.get(i),i));
        links.saveAll(result);
    }
    private ProfileDtos.PrivateProfile privateDto(Profile p) {
        List<ProfileDtos.LinkEdit> linkRows=links.findByProfileIdOrderBySortOrderAsc(p.getId()).stream()
            .map(l -> new ProfileDtos.LinkEdit(l.getLinkType(),l.getLabel(),l.getUrl(),l.isPublic())).toList();
        return new ProfileDtos.PrivateProfile(p.getId(),p.getSlug(),p.getDisplayName(),p.getProfessionalTitle(),
            p.getBusinessName(),p.getBiography(),p.getContactEmail(),p.getPhoneNumber(),p.getWebsiteUrl(),
            p.getAddress(),p.isTitlePublic(),p.isBusinessPublic(),p.isBiographyPublic(),p.isEmailPublic(),
            p.isPhonePublic(),p.isWebsitePublic(),p.isAddressPublic(),p.getStatus(),p.getVersion(),
            assets.findByProfileId(p.getId()).isPresent(),p.getCreatedAt(),p.getUpdatedAt(),linkRows);
    }
    @Transactional(readOnly=true)
    public ProfileDtos.PrivateProfile readOwn(String email) {return privateDto(own(email));}

    @Transactional
    public ProfileDtos.PrivateProfile create(String email,ProfileDtos.Edit input) {
        UserAccount user=customer(email);
        validate(input);
        if(profiles.findByOwnerId(user.getId()).isPresent())
            throw new ApiFailure(HttpStatus.CONFLICT,"PROFILE_EXISTS","Your primary profile already exists.");
        if(profiles.existsBySlug(input.slug()))
            throw new ApiFailure(HttpStatus.CONFLICT,"SLUG_TAKEN","That public URL is already in use.");
        Profile profile=new Profile(user.getId(),input.slug(),input.displayName());
        profile.update(input);
        profiles.saveAndFlush(profile);
        saveLinks(profile,input.links());
        return privateDto(profile);
    }
    @Transactional
    public ProfileDtos.PrivateProfile update(String email,ProfileDtos.Edit input) {
        validate(input);
        Profile profile=own(email);
        if(profile.getStatus().equals("SUSPENDED"))
            throw new ApiFailure(HttpStatus.FORBIDDEN,"PROFILE_SUSPENDED","Contact StraightUp support about this profile.");
        if(input.version()==null || input.version()!=profile.getVersion())
            throw new ApiFailure(HttpStatus.CONFLICT,"STALE_PROFILE","Your profile changed. Reload before saving.");
        if(!profile.getSlug().equals(input.slug()) && profiles.existsBySlug(input.slug()))
            throw new ApiFailure(HttpStatus.CONFLICT,"SLUG_TAKEN","That public URL is already in use.");
        profile.update(input);
        profiles.saveAndFlush(profile);
        saveLinks(profile,input.links());
        return privateDto(profile);
    }
    private ProfileDtos.PublicProfile projection(Profile p) {
        var safeLinks=links.findByProfileIdOrderBySortOrderAsc(p.getId()).stream()
            .filter(ProfileLink::isPublic).map(l -> new ProfileDtos.LinkPublic(l.getLinkType(),l.getLabel(),l.getUrl())).toList();
        String avatar=assets.findByProfileId(p.getId()).isPresent()
            ? "/api/v1/profiles/"+p.getSlug()+"/avatar" : null;
        return new ProfileDtos.PublicProfile(p.getId(),p.getSlug(),p.getDisplayName(),
            p.isTitlePublic()?p.getProfessionalTitle():"",p.isBusinessPublic()?p.getBusinessName():"",
            p.isBiographyPublic()?p.getBiography():"",p.isEmailPublic()?p.getContactEmail():"",
            p.isPhonePublic()?p.getPhoneNumber():"",p.isWebsitePublic()?p.getWebsiteUrl():"",
            p.isAddressPublic()?p.getAddress():"",avatar,safeLinks);
    }
    @Transactional(readOnly=true)
    public ProfileDtos.PublicProfile preview(String email) {return projection(own(email));}
    public Profile published(String slug) {
        return profiles.findBySlugAndStatus(slug,"PUBLISHED").orElseThrow(() ->
            new ApiFailure(HttpStatus.NOT_FOUND,"PROFILE_UNAVAILABLE","This profile is not available."));
    }
    @Transactional(readOnly=true)
    public ProfileDtos.PublicProfile publicProfile(String slug){return projection(published(slug));}
    @Transactional
    public ProfileDtos.PrivateProfile publish(String email) {
        Profile p=own(email);
        if(p.getStatus().equals("SUSPENDED"))
            throw new ApiFailure(HttpStatus.FORBIDDEN,"PROFILE_SUSPENDED","Contact StraightUp support about this profile.");
        if(customer(email).getEmailVerifiedAt()==null)
            throw new ApiFailure(HttpStatus.FORBIDDEN,"EMAIL_NOT_VERIFIED","Verify your email before publishing.");
        boolean contact=(p.isEmailPublic() && !p.getContactEmail().isBlank())
            || (p.isPhonePublic() && !p.getPhoneNumber().isBlank())
            || (p.isWebsitePublic() && !p.getWebsiteUrl().isBlank())
            || links.findByProfileIdOrderBySortOrderAsc(p.getId()).stream().anyMatch(ProfileLink::isPublic);
        if(p.getDisplayName().isBlank() || !p.isTitlePublic() || p.getProfessionalTitle().isBlank() || !contact)
            throw new ApiFailure(HttpStatus.BAD_REQUEST,"PROFILE_INCOMPLETE",
                "Add a display name, visible professional title and at least one visible contact action.");
        p.publish();profiles.saveAndFlush(p);
        return privateDto(p);
    }
    @Transactional
    public ProfileDtos.PrivateProfile unpublish(String email) {
        Profile p=own(email);
        if(p.getStatus().equals("SUSPENDED"))
            throw new ApiFailure(HttpStatus.FORBIDDEN,"PROFILE_SUSPENDED","Contact StraightUp support about this profile.");
        p.unpublish();profiles.saveAndFlush(p);
        return privateDto(p);
    }
    @Transactional
    public void adminStatus(UUID id,boolean suspend) {
        Profile p=profiles.findById(id).orElseThrow(() ->
            new ApiFailure(HttpStatus.NOT_FOUND,"PROFILE_NOT_FOUND","Profile not found."));
        if(suspend)p.suspend();
        else if(p.getStatus().equals("SUSPENDED"))p.unpublish();
        profiles.saveAndFlush(p);
    }
}

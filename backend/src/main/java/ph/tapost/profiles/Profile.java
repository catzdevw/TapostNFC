package ph.tapost.profiles;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="profiles")
public class Profile {
    @Id private UUID id = UUID.randomUUID();
    @Column(name="owner_user_id", nullable=false, unique=true) private UUID ownerId;
    @Column(nullable=false,unique=true,length=64) private String slug;
    @Column(name="display_name",nullable=false,length=120) private String displayName;
    @Column(name="professional_title",nullable=false,length=120) private String professionalTitle = "";
    @Column(name="business_name",nullable=false,length=140) private String businessName = "";
    @Column(nullable=false,length=500) private String biography = "";
    @Column(name="contact_email",nullable=false,length=320) private String contactEmail = "";
    @Column(name="phone_number",nullable=false,length=35) private String phoneNumber = "";
    @Column(name="website_url",nullable=false,length=500) private String websiteUrl = "";
    @Column(nullable=false,length=300) private String address = "";
    @Column(name="title_public",nullable=false) private boolean titlePublic = true;
    @Column(name="business_public",nullable=false) private boolean businessPublic = true;
    @Column(name="biography_public",nullable=false) private boolean biographyPublic = true;
    @Column(name="email_public",nullable=false) private boolean emailPublic = false;
    @Column(name="phone_public",nullable=false) private boolean phonePublic = false;
    @Column(name="website_public",nullable=false) private boolean websitePublic = false;
    @Column(name="address_public",nullable=false) private boolean addressPublic = false;
    @Column(name="publication_status",nullable=false,length=16) private String status = "DRAFT";
    @Column(name="created_at",nullable=false) private Instant createdAt = Instant.now();
    @Column(name="updated_at",nullable=false) private Instant updatedAt = Instant.now();
    @Version private long version;
    protected Profile() {}
    public Profile(UUID ownerId,String slug,String displayName) {
        this.ownerId=ownerId;this.slug=slug;this.displayName=displayName;
    }
    public UUID getId(){return id;}
    public UUID getOwnerId(){return ownerId;}
    public String getSlug(){return slug;}
    public String getDisplayName(){return displayName;}
    public String getProfessionalTitle(){return professionalTitle;}
    public String getBusinessName(){return businessName;}
    public String getBiography(){return biography;}
    public String getContactEmail(){return contactEmail;}
    public String getPhoneNumber(){return phoneNumber;}
    public String getWebsiteUrl(){return websiteUrl;}
    public String getAddress(){return address;}
    public boolean isTitlePublic(){return titlePublic;}
    public boolean isBusinessPublic(){return businessPublic;}
    public boolean isBiographyPublic(){return biographyPublic;}
    public boolean isEmailPublic(){return emailPublic;}
    public boolean isPhonePublic(){return phonePublic;}
    public boolean isWebsitePublic(){return websitePublic;}
    public boolean isAddressPublic(){return addressPublic;}
    public String getStatus(){return status;}
    public long getVersion(){return version;}
    public Instant getCreatedAt(){return createdAt;}
    public Instant getUpdatedAt(){return updatedAt;}

    public void update(ProfileDtos.Edit input) {
        slug=input.slug().trim().toLowerCase(java.util.Locale.ROOT);
        displayName=input.displayName().trim();
        professionalTitle=clean(input.professionalTitle());
        businessName=clean(input.businessName());
        biography=clean(input.biography());
        contactEmail=clean(input.contactEmail()).toLowerCase(java.util.Locale.ROOT);
        phoneNumber=clean(input.phoneNumber());
        websiteUrl=clean(input.websiteUrl());
        address=clean(input.address());
        titlePublic=input.titlePublic();businessPublic=input.businessPublic();biographyPublic=input.biographyPublic();
        emailPublic=input.emailPublic();phonePublic=input.phonePublic();websitePublic=input.websitePublic();
        addressPublic=input.addressPublic();
        updatedAt=Instant.now();
    }
    public static String clean(String value) {return value==null?"":value.trim();}
    public void publish(){status="PUBLISHED";updatedAt=Instant.now();}
    public void unpublish(){status="DRAFT";updatedAt=Instant.now();}
    public void suspend(){status="SUSPENDED";updatedAt=Instant.now();}
}

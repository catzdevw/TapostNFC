package ph.tapost.profiles;
import jakarta.persistence.*;
import java.util.UUID;
@Entity @Table(name="profile_links")
public class ProfileLink {
    @Id private UUID id=UUID.randomUUID();
    @Column(name="profile_id",nullable=false) private UUID profileId;
    @Column(name="link_type",nullable=false,length=16) private String linkType;
    @Column(nullable=false,length=64) private String label;
    @Column(nullable=false,length=500) private String url;
    @Column(name="sort_order",nullable=false) private int sortOrder;
    @Column(name="is_public",nullable=false) private boolean isPublic;
    protected ProfileLink(){}
    public ProfileLink(UUID profileId,ProfileDtos.LinkEdit input,int order){
        this.profileId=profileId;this.linkType=input.type();this.label=input.label().trim();
        this.url=input.url().trim();this.sortOrder=order;this.isPublic=input.isPublic();
    }
    public String getLinkType(){return linkType;}
    public String getLabel(){return label;}
    public String getUrl(){return url;}
    public int getSortOrder(){return sortOrder;}
    public boolean isPublic(){return isPublic;}
}

package ph.tapost.profiles;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.HtmlUtils;
import ph.tapost.common.web.ApiFailure;

/**
 * Real server-rendered public profile route. Production edge forwards /p/*
 * directly to Spring Boot, rather than to the frontend SPA fallback.
 * Only ProfileService's visibility-filtered published projection is used.
 */
@RestController
public class ProfileShareController {
    private final ProfileService profiles;
    private final String origin;
    public ProfileShareController(ProfileService profiles,
        @Value("${tapost.public-base-url:http://localhost:5173}") String origin){
        this.profiles=profiles;
        this.origin=origin.replaceAll("/+$","");
    }
    private static String esc(String value){
        return HtmlUtils.htmlEscape(value==null?"":value);
    }
    private static String meta(String name,String value){
        return "<meta property=\""+name+"\" content=\""+esc(value)+"\">";
    }
    private static String twitter(String name,String value){
        return "<meta name=\""+name+"\" content=\""+esc(value)+"\">";
    }
    private ResponseEntity<String> html(String html,HttpStatus status,boolean indexable){
        return ResponseEntity.status(status)
            .contentType(MediaType.parseMediaType("text/html; charset=UTF-8"))
            .header(HttpHeaders.CACHE_CONTROL,"no-store, max-age=0")
            .header("X-Robots-Tag",indexable?"index, follow":"noindex, nofollow")
            .header("Content-Security-Policy","default-src 'none'; img-src 'self'; style-src 'self'; "+
                "base-uri 'none'; form-action 'none'; frame-ancestors 'none'")
            .header("Referrer-Policy","no-referrer")
            .header("X-Content-Type-Options","nosniff")
            .body(html);
    }
    @GetMapping(value="/p/{slug}",produces=MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> share(@PathVariable String slug){
        if(!slug.matches("[a-z][a-z0-9]*(?:-[a-z0-9]+)*") || slug.length()>64)
            return html(unavailable(),HttpStatus.NOT_FOUND,false);
        try{
            return html(render(profiles.publicProfile(slug),origin),HttpStatus.OK,true);
        }catch(ApiFailure ex){
            // Neutral 404 avoids disclosing whether a profile is draft, suspended or absent.
            if(ex.status()!=HttpStatus.NOT_FOUND)throw ex;
            return html(unavailable(),HttpStatus.NOT_FOUND,false);
        }
    }
    private static String headStart(String title){
        return "<!doctype html><html lang=\"en\"><head><meta charset=\"UTF-8\">"+
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"+
            "<meta name=\"referrer\" content=\"no-referrer\"><title>"+esc(title)+"</title>";
    }
    static String unavailable(){
        return headStart("Profile unavailable — StraightUp")+
            "<meta name=\"robots\" content=\"noindex,nofollow\">"+
            meta("og:title","Profile unavailable — StraightUp")+
            meta("og:description","This StraightUp profile is unavailable.")+
            "<link rel=\"stylesheet\" href=\"/public-profile.css\"></head>"+
            "<body><main class=\"share-shell\"><p class=\"eyebrow\">StraightUp</p>"+
            "<h1>Profile unavailable</h1><p>This profile cannot be viewed.</p>"+
            "<a href=\"/\">Return to StraightUp</a></main></body></html>";
    }
    static String render(ProfileDtos.PublicProfile p,String origin){
        String canonical=origin+"/p/"+p.slug();
        String title=p.displayName()+" | StraightUp";
        String description=firstNonblank(p.biography(),p.professionalTitle(),p.businessName(),
            "Connect with "+p.displayName()+" on StraightUp.");
        if(description.length()>180)description=description.substring(0,180);
        StringBuilder out=new StringBuilder(2048);
        out.append(headStart(title))
            .append("<meta name=\"description\" content=\"").append(esc(description)).append("\">")
            .append("<meta name=\"robots\" content=\"index,follow\">")
            .append("<link rel=\"canonical\" href=\"").append(esc(canonical)).append("\">")
            .append(meta("og:type","profile"))
            .append(meta("og:title",title))
            .append(meta("og:description",description))
            .append(meta("og:url",canonical))
            .append(meta("og:site_name","StraightUp"))
            .append(twitter("twitter:card",p.avatarUrl()==null?"summary":"summary_large_image"))
            .append(twitter("twitter:title",title))
            .append(twitter("twitter:description",description));
        if(p.avatarUrl()!=null)out.append(meta("og:image",origin+p.avatarUrl()));
        out.append("<link rel=\"stylesheet\" href=\"/public-profile.css\"></head>")
            .append("<body><main class=\"share-shell\"><a class=\"brand\" href=\"/\">StraightUp</a>")
            .append("<section class=\"identity\">");
        if(p.avatarUrl()!=null){
            out.append("<img class=\"avatar\" alt=\"Profile image\" src=\"")
                .append(esc(p.avatarUrl())).append("\">");
        }
        out.append("<p class=\"eyebrow\">Digital business card</p>")
            .append("<h1>").append(esc(p.displayName())).append("</h1>");
        if(!p.professionalTitle().isBlank())out.append("<p class=\"title\">").append(esc(p.professionalTitle())).append("</p>");
        if(!p.businessName().isBlank())out.append("<p>").append(esc(p.businessName())).append("</p>");
        if(!p.biography().isBlank())out.append("<p class=\"bio\">").append(esc(p.biography())).append("</p>");
        out.append("</section><section class=\"actions\" aria-label=\"Contact options\">");
        if(!p.contactEmail().isBlank())out.append("<a href=\"mailto:").append(esc(p.contactEmail()))
            .append("\">Email</a>");
        if(!p.phoneNumber().isBlank())out.append("<a href=\"tel:").append(esc(p.phoneNumber()))
            .append("\">Call</a>");
        if(!p.websiteUrl().isBlank())out.append("<a href=\"").append(esc(p.websiteUrl()))
            .append("\" rel=\"noopener noreferrer nofollow\">Website</a>");
        for(var link:p.links()){
            out.append("<a href=\"").append(esc(link.url())).append("\" rel=\"noopener noreferrer nofollow\">")
                .append(esc(link.label())).append("</a>");
        }
        out.append("<a href=\"/api/v1/profiles/").append(esc(p.slug()))
            .append("/vcard\">Save contact</a></section>");
        if(!p.address().isBlank())out.append("<p class=\"address\">").append(esc(p.address())).append("</p>");
        out.append("<footer>Powered by <a href=\"/\">StraightUp</a></footer></main></body></html>");
        return out.toString();
    }
    private static String firstNonblank(String... options){
        for(String s:options)if(s!=null&&!s.isBlank())return s;
        return "";
    }
}

export type LinkType = 'SOCIAL'|'WEBSITE'|'CUSTOM'
export type ProfileLinkInput = {type:LinkType;label:string;url:string;isPublic:boolean}
export type ProfileEdit = {
  slug:string;displayName:string;professionalTitle:string;businessName:string;biography:string;
  contactEmail:string;phoneNumber:string;websiteUrl:string;address:string;
  titlePublic:boolean;businessPublic:boolean;biographyPublic:boolean;emailPublic:boolean;
  phonePublic:boolean;websitePublic:boolean;addressPublic:boolean;
  links:ProfileLinkInput[];version:number|null
}
export type PrivateProfile = Omit<ProfileEdit,'version'> & {
  id:string;version:number;status:'DRAFT'|'PUBLISHED'|'SUSPENDED';hasAvatar:boolean;
  createdAt:string;updatedAt:string
}
export type PublicProfile = {
  id:string;slug:string;displayName:string;professionalTitle:string;
  businessName:string;biography:string;contactEmail:string;phoneNumber:string;
  websiteUrl:string;address:string;avatarUrl:string|null;
  links:{type:LinkType;label:string;url:string}[]
}
export function startingProfile(displayName:string):ProfileEdit{
  const slug=displayName.toLowerCase().normalize('NFKD').replace(/[^a-z0-9]+/g,'-')
    .replace(/^-|-$/g,'').slice(0,54)
  return {slug: slug.length>=3?slug:'my-profile',displayName,
    professionalTitle:'',businessName:'',biography:'',contactEmail:'',
    phoneNumber:'',websiteUrl:'',address:'',titlePublic:true,businessPublic:true,
    biographyPublic:true,emailPublic:false,phonePublic:false,websitePublic:false,
    addressPublic:false,links:[],version:null}
}
export function editFromProfile(profile:PrivateProfile):ProfileEdit {
  return {slug:profile.slug,displayName:profile.displayName,
    professionalTitle:profile.professionalTitle,businessName:profile.businessName,
    biography:profile.biography,contactEmail:profile.contactEmail,phoneNumber:profile.phoneNumber,
    websiteUrl:profile.websiteUrl,address:profile.address,titlePublic:profile.titlePublic,
    businessPublic:profile.businessPublic,biographyPublic:profile.biographyPublic,
    emailPublic:profile.emailPublic,phonePublic:profile.phonePublic,websitePublic:profile.websitePublic,
    addressPublic:profile.addressPublic,links:profile.links,version:profile.version}
}

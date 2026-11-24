export type CardStatus='IN_STOCK'|'RESERVED'|'PRINTED'|'ENCODED'|'QA_PASSED'|'ASSIGNED'|'ACTIVE'|'DISABLED'|'LOST'|'REPLACED'
export type TapostCard={
  id:string;reference:string;batchReference:string;chipType:string;canonicalUrl:string;
  status:CardStatus;demo:boolean;orderId:string|null;ownerId:string|null;
  profileId:string|null;createdAt:string;activatedAt:string|null;qaCycle:number;version:number
}
export type StockBatch={id:string;reference:string;supplier:string;chipType:string;quantityReceived:number}
export type CardEvent={id:string;actorId:string|null;type:string;before:string|null;after:string|null;details:string;at:string}
export type QaEvent={adminId:string;qaCycle:number;testType:string;passed:boolean;matched:boolean;observedUrl:string;at:string}
export type CardDetail={card:TapostCard;history:CardEvent[];qa:QaEvent[]}
export type CardPage={content:TapostCard[];totalElements:number;totalPages:number;number:number}
export type InvitationPreview={reference:string;recipientEmail:string;status:CardStatus;expiresAt:string;hasPrimaryProfile:boolean}

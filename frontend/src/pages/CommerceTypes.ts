export type Flow='PENDING_REVIEW'|'AWAITING_PAYMENT'|'IN_PRODUCTION'|'QA_BLOCKED'|
 'READY_TO_SHIP'|'SHIPPED'|'DELIVERED'|'CANCELLED'
export type Pay='UNPAID'|'PENDING_CONFIRMATION'|'PAID'|'REJECTED'|'REFUNDED'
export type OrderRow={
 id:string;reference:string;customerName:string;email:string;contactNumber:string;
 productCode:string;quantity:number;customizationPreferences:string;businessName:string|null;
 deliveryDetails:string;additionalMessage:string|null;fulfillmentStatus:Flow;paymentStatus:Pay;
 totalCentavos:number|null;quoteVersion:number;ownerId:string|null;allocatedCount:number;
 hasArtwork:boolean;createdAt:string;version:number
}
export type QuoteRow={version:number;unitCentavos:number;quantity:number;itemsCentavos:number;
 shippingCentavos:number;adjustmentCentavos:number;totalCentavos:number;notes:string;approvedAt:string}
export type PaymentRow={id:string;method:string;reference:string;claimedCentavos:number;
 reviewStatus:'PENDING'|'APPROVED'|'REJECTED';hasProof:boolean;createdAt:string;
 reviewedAt:string|null;reviewNotes:string|null}
export type EventRow={type:string;before:string|null;after:string|null;details:string;at:string}
export type Shipment={courier:string;reference:string;trackingUrl:string;shippedAt:string;
 deliveredAt:string|null;notes:string}
export type OrderDetail={order:OrderRow;quotes:QuoteRow[];payments:PaymentRow[];events:EventRow[];
 paymentEvents:EventRow[];cards:string[];shipment:Shipment|null}
export type Page<T>={content:T[];totalElements:number;totalPages:number;number:number}
export type Metrics={counts:Record<string,number>}
export type StockRow={id:string;reference:string;supplier:string;mode:string;received:number;
 registered:number;available:number;reserved:number;production:number;terminal:number;unregistered:number}
export type CustomerOrder={id:string;reference:string;productCode:string;quantity:number;
 fulfillmentStatus:Flow;paymentStatus:Pay;totalCentavos:number|null;currency:string;
 paymentInstructions:string;shipment:Shipment|null;createdAt:string}
export const peso=(centavos:number|null|undefined)=>centavos==null?'Not quoted':
 new Intl.NumberFormat('en-PH',{style:'currency',currency:'PHP'}).format(centavos/100)
export const pretty=(v:string)=>v.replaceAll('_',' ').toLowerCase().replace(/\b\w/g,c=>c.toUpperCase())

import { Link } from 'react-router-dom'
import { CardMockup } from '../components/CardMockup'
import { PrimaryLink, SecondaryLink, SectionIntro, SiteLayout } from '../components/SiteLayout'

const benefits = [
  { number: '01', title: 'Tap or scan', body: 'Open a digital introduction through a compatible NFC phone or the printed QR code.' },
  { number: '02', title: 'One permanent link', body: 'Your physical card points to one StraightUp URL, even when your online details change.' },
  { number: '03', title: 'Made for real meetings', body: 'A straightforward handoff from an in-person introduction to online contact.' },
]
const quickSteps = [
  { title: 'Request your card', body: 'Tell us about your card and preferred customization.' },
  { title: 'We prepare it', body: 'StraightUp reviews the order, confirms payment, customizes and programs your card.' },
  { title: 'Activate and connect', body: 'Verify ownership, publish your profile and share it by tap or QR.' },
]
export const faqs = [
  ['What is an NFC card?', 'A physical card containing a short-range chip. A compatible smartphone can read its stored URL when held close to the card.'],
  ['How does StraightUp work?', 'StraightUp plans to program your card and printed QR code to the same permanent StraightUp address, which resolves to your published digital profile.'],
  ['Do visitors need the StraightUp app?', 'No dedicated StraightUp mobile app is required. Visitors use their phone browser after tapping or scanning.'],
  ['Can I update my contact details?', 'The planned customer portal will let card owners update public details without reprogramming the card. Profile editing is an upcoming platform phase.'],
  ['What if a phone does not support NFC?', 'A printed QR code provides a scan-based alternative using a phone camera or compatible QR reader.'],
  ['How is a card activated?', 'Activation uses a verified customer account and a separate, single-use email invitation. Simply tapping or scanning a public card never claims ownership. Physical cards currently run through a test-only provisioning flow.'],
  ['What happens if my card is lost?', 'Owners can report an activated card lost in their customer dashboard. StraightUp disables its public destination; a replacement needs a new card identity.'],
  ['Are my details visible to everyone?', 'Only the information you choose to publish in a future digital profile should be public. Public profiles are not yet available at this stage.'],
  ['How do I contact support?', 'Use the support page for current information. Verified support contact details will be published once the business owner approves them.'],
]

export function FaqList({ limit }: { limit?: number }) {
  const list = limit ? faqs.slice(0, limit) : faqs
  return <div className="divide-y divide-neutral-200 border-y border-neutral-200">
    {list.map(([question, answer]) => <details key={question} className="group py-5">
      <summary className="flex cursor-pointer list-none items-center justify-between gap-6 text-base font-semibold marker:hidden">
        {question}<span className="text-2xl font-light text-neutral-500 transition group-open:rotate-45" aria-hidden>+</span>
      </summary>
      <p className="max-w-3xl pt-3 text-sm leading-7 text-neutral-600">{answer}</p>
    </details>)}
  </div>
}

export function HomePage() {
  return <SiteLayout>
    <section className="border-b border-[#101010]/10 bg-[#c8ff45] text-[#101010]">
      <div className="container-pad grid items-center gap-9 py-12 md:grid-cols-2 md:py-20 lg:gap-14">
        <div><p className="mb-6 text-sm font-bold uppercase tracking-[.12em]">StraightUp NFC</p>
          <h1 className="max-w-2xl text-5xl font-black leading-[.99] tracking-[-.065em] sm:text-7xl md:text-[6.5vw] xl:text-[5.2rem]">Make every<br/>connection count.</h1>
          <p className="mt-7 max-w-lg text-base leading-8 text-[#101010] sm:text-lg">StraightUp empowers businesses to grow through smart NFC products and connected digital experiences that simplify customer interactions, strengthen engagement, and create new business opportunities.</p>
          <div className="mt-9 flex flex-wrap gap-3"><PrimaryLink to="/products">Explore our products</PrimaryLink><Link to="/how-it-works" className="inline-flex min-h-12 items-center justify-center rounded-full border border-[#101010] px-7 py-3 text-sm font-semibold hover:bg-black/10">How It Works →</Link></div>
          <p className="mt-6 text-xs text-[#101010]">Card inquiries available now. Digital profile features are in development.</p>
        </div>
        <figure className="overflow-hidden rounded-[28px] bg-[#101010] text-white">
          <img src="/brand/review-at-counter.webp" width="1448" height="1086" fetchPriority="high"
            alt="A phone held near a StraightUp Google review card at a café counter" className="h-auto w-full"/>
          <figcaption className="px-6 py-4 text-sm">
            <span className="font-semibold text-[#c8ff45]">Design example</span> · Google reviews at checkout
          </figcaption>
        </figure>
      </div>
    </section>
    <section className="container-pad py-20 sm:py-28">
      <SectionIntro eyebrow="Why StraightUp" title="Turn everyday interactions into opportunities.">StraightUp connects smart NFC products with digital experiences built around customer engagement. A simple tap or scan can help people discover your business, explore your offerings and stay connected.</SectionIntro>
      <div className="mt-12 grid gap-5 md:grid-cols-3">
        {benefits.map(item=><div key={item.number} className="rounded-[24px] border border-neutral-200 p-7"><h3 className="mt-2 text-2xl font-semibold tracking-tight">{item.title}</h3><p className="mt-3 text-sm leading-7 text-neutral-600">{item.body}</p></div>)}
      </div>
    </section>
    <section className="brand-dark bg-[#101010] text-white">
      <div className="container-pad grid gap-14 py-20 md:grid-cols-2 md:items-center md:py-28">
        <div><SectionIntro eyebrow="How it works" title="A simple path from hello to connected.">A familiar physical card, a modern online connection, and no need to download a dedicated app.</SectionIntro><div className="mt-8"><Link to="/how-it-works" className="inline-flex rounded-full border border-white/40 px-6 py-3 text-sm font-semibold text-white hover:bg-white/10">See the full process →</Link></div></div>
        <ol className="space-y-0 divide-y divide-neutral-700">{quickSteps.map((item,i)=><li key={item.title} className="flex gap-5 py-6"><span className="pt-1 text-sm text-neutral-400">0{i+1}</span><div><h3 className="text-xl font-semibold">{item.title}</h3><p className="mt-2 max-w-sm text-sm leading-7 text-neutral-300">{item.body}</p></div></li>)}</ol>
      </div>
    </section>
    <section className="container-pad py-20 sm:py-28">
      <SectionIntro eyebrow="Our first offering" title="Designed to make a first impression.">Our first product brings your business and its digital presence together in one NFC-enabled card. Contact us to discuss customization and production options.</SectionIntro>
      <div className="mt-12 grid overflow-hidden rounded-[28px] border border-neutral-200 lg:grid-cols-2">
        <div className="flex items-center bg-[#c8ff45] p-10 sm:p-16"><CardMockup/></div>
        <div className="flex flex-col justify-center p-8 sm:p-12">
          <span className="w-fit rounded-full bg-neutral-100 px-3 py-1 text-xs font-semibold">REQUEST A QUOTE</span>
          <h3 className="mt-6 text-3xl font-semibold tracking-tight">StraightUp Standard Card</h3>
          <p className="mt-5 text-sm leading-8 text-neutral-600">An NFC-enabled physical business card with matching QR. Customization and fulfillment details are confirmed during inquiry.</p>
          <ul className="mt-6 space-y-3 text-sm text-neutral-700"><li>✓ NFC and QR compatibility</li><li>✓ Permanent StraightUp card URL (planned activation)</li><li>✓ Customization inquiry</li><li>✓ No app required for visitors</li></ul>
          <div className="mt-8"><PrimaryLink to="/order">Request a Quote</PrimaryLink></div>
        </div>
      </div>
    </section>
    <section className="border-y border-neutral-200 bg-neutral-50">
      <div className="container-pad grid items-center gap-12 py-20 md:grid-cols-2">
        <div><SectionIntro eyebrow="Digital destination" title="A business card with room to grow.">A planned StraightUp public profile can contain contact methods, links and business details. Editing the profile later will not change your card's stored URL.</SectionIntro><p className="mt-5 text-xs text-neutral-500">Illustrative future profile preview — not an active customer account.</p></div>
        <div className="mx-auto w-full max-w-sm rounded-[28px] border border-neutral-200 bg-white p-8 shadow-sm">
          <img src="/brand/icon.webp" alt="StraightUp" width="80" height="80" className="rounded-3xl"/>
          <h3 className="mt-7 text-2xl font-semibold">Your name</h3><p className="mt-1 text-sm text-neutral-500">Your business · Your role</p>
          <div className="mt-8 space-y-3">{['Contact', 'Website', 'Social links'].map(x=><div key={x} className="rounded-xl border border-neutral-200 px-5 py-4 text-sm font-medium">{x}<span className="float-right" aria-hidden>↗</span></div>)}</div>
        </div>
      </div>
    </section>
    <section className="container-pad py-20 sm:py-28">
      <div className="mb-9 flex flex-wrap items-end justify-between gap-5"><SectionIntro eyebrow="Common questions" title="Good questions. Simple answers."/><SecondaryLink to="/faq">All FAQs</SecondaryLink></div>
      <FaqList limit={5}/>
    </section>
    <section className="container-pad pb-20 sm:pb-28">
      <div className="rounded-[30px] bg-[#101010] px-8 py-14 text-center text-white sm:px-16 sm:py-20">
        <h2 className="text-4xl font-semibold tracking-[-.06em] sm:text-6xl">Make your next introduction count.</h2>
        <p className="mx-auto mt-5 max-w-lg text-sm leading-7 text-neutral-300">Tell StraightUp what you have in mind. We'll review your request and discuss available customization options.</p>
        <div className="mt-8"><Link to="/order" className="inline-flex min-h-12 items-center rounded-full bg-[#c8ff45] px-8 text-sm font-semibold text-black hover:bg-[#b4ed31]">Submit an inquiry ↗</Link></div>
      </div>
    </section>
  </SiteLayout>
}

export function ProductsPage() {
  return <SiteLayout><div className="container-pad py-16 sm:py-24">
    <SectionIntro eyebrow="Products" title="The StraightUp card collection.">Discover our first connected product: a smart NFC card designed to help businesses share their digital presence and strengthen customer engagement. Custom finishes, printing availability and pricing are discussed before confirmation.</SectionIntro>
    <section aria-label="Sample card designs" className="mt-10 grid gap-8 md:grid-cols-2">
      <figure>
        <img src="/brand/card-collection.webp" width="1536" height="1024" className="h-auto w-full rounded-[24px]"
          alt="Six NFC card concepts for Facebook, Google reviews, a website, Instagram, Wi-Fi and contact sharing"/>
        <figcaption className="mt-3 text-sm text-neutral-600"><strong className="text-neutral-950">At the counter</strong> · Bold designs for reviews and social pages</figcaption>
      </figure>
      <figure>
        <img src="/brand/card-collection-minimal.webp" width="1536" height="1024" className="h-auto w-full rounded-[24px]"
          alt="Minimal card designs for Facebook, Google reviews, a café menu, TikTok, LinkedIn and a collection of links"/>
        <figcaption className="mt-3 text-sm text-neutral-600"><strong className="text-neutral-950">At the table</strong> · Simple layouts for menus and business links</figcaption>
      </figure>
    </section>
    <div className="mt-12 grid gap-10 rounded-[28px] border border-neutral-200 p-6 sm:p-10 md:grid-cols-2 md:items-center">
      <div className="rounded-[24px] bg-[#c8ff45] p-8 sm:p-12"><CardMockup/></div>
      <div><span className="text-xs font-bold tracking-widest text-neutral-500">CARD 001</span>
        <h2 className="mt-5 text-3xl font-semibold tracking-tight">StraightUp Standard</h2>
        <p className="mt-4 text-sm leading-8 text-neutral-600">A smart NFC card with a printed QR code that gives customers a direct path to your digital presence. Customization and programming follow order confirmation.</p>
        <p className="mt-5 text-sm text-neutral-700">Package: physical NFC card, programmed StraightUp URL and matching QR. Profile editing and activation belong to upcoming platform releases.</p>
        <div className="mt-7 text-xl font-semibold">Request a Quote</div><p className="mt-2 text-xs text-neutral-500">No confirmed public pricing, stock availability or shipping cost is published yet.</p>
        <div className="mt-7"><PrimaryLink to="/order">Inquire about this card</PrimaryLink></div>
      </div>
    </div>
  </div></SiteLayout>
}

const detailedSteps = [
  ['Send your inquiry','Choose the initial card offering and describe your printing, quantity and delivery preferences. This creates a pending inquiry, not a completed purchase.'],
  ['Confirm the order','The StraightUp team reviews your requirements and provides available production options and manual payment instructions. Payment verification is handled outside the current online dashboard.'],
  ['Customize and program','StraightUp prepares the physical card, programs its permanent URL with NFC Tools and matches the QR code before a quality check.'],
  ['Activate ownership','After fulfillment, the future activation process will bind the card to a verified customer through a separate private invitation—not by tapping the public card link.'],
  ['Publish a digital profile','The owner will choose which contact details and links to show publicly. The profile editor and publishing features are scheduled for later phases.'],
  ['Tap or scan','Visitors use a compatible phone to tap the card or scan the printed QR code. No dedicated app is necessary.'],
  ['Update without reprogramming','When a published profile changes, the physical card can continue using its original permanent URL.'],
]
export function HowItWorksPage() {
  return <SiteLayout><div className="container-pad py-16 sm:py-24">
    <SectionIntro eyebrow="The process" title="A physical card. A lasting digital connection.">From the first inquiry to the first tap, here is how StraightUp is designed to work.</SectionIntro>
    <ol className="mt-12 grid gap-4 md:grid-cols-2">
      {detailedSteps.map(([title,body],i)=><li key={title} className="rounded-[22px] border border-neutral-200 p-7">
        <span className="text-sm font-bold text-neutral-400">STEP {String(i+1).padStart(2,'0')}</span>
        <h2 className="mt-6 text-xl font-semibold">{title}</h2><p className="mt-3 text-sm leading-7 text-neutral-600">{body}</p></li>)}
    </ol>
    <div className="mt-10 rounded-[22px] bg-neutral-100 p-7"><h2 className="text-lg font-semibold">NFC compatibility and QR fallback</h2><p className="mt-3 max-w-4xl text-sm leading-7 text-neutral-600">Some devices do not have NFC, have it switched off, or require an unlocked screen. QR provides a camera-based alternative when NFC is unavailable. Visitors also need a working internet connection to open the online destination.</p></div>
    <div className="mt-9"><PrimaryLink to="/order">Start an inquiry</PrimaryLink></div>
  </div></SiteLayout>
}
export function FAQPage() { return <SiteLayout><div className="container-pad max-w-5xl py-16 sm:py-24">
  <SectionIntro eyebrow="FAQ" title="Everything you need to know.">Our current answers reflect StraightUp’s initial card inquiry workflow and the planned customer platform.</SectionIntro>
  <div className="mt-12"><FaqList/></div>
  <div className="mt-10"><SecondaryLink to="/support">More support information</SecondaryLink></div>
</div></SiteLayout> }
export function SupportPage() { return <SiteLayout><div className="container-pad max-w-5xl py-16 sm:py-24">
  <SectionIntro eyebrow="Support" title="We're here to help you connect.">For order questions, begin with an inquiry. Verified StraightUp customer support channels will be listed here once the business owner approves them.</SectionIntro>
  <div className="mt-12 rounded-3xl border border-neutral-200 p-8"><h2 className="text-xl font-semibold">Card and order inquiries</h2>
    <p className="mt-3 max-w-xl text-sm leading-8 text-neutral-600">Submit your contact information and requirements through the secure inquiry form. Do not include passwords, card activation secrets or sensitive ID documents.</p>
    <div className="mt-7"><PrimaryLink to="/order">Submit an inquiry</PrimaryLink></div>
  </div>
</div></SiteLayout> }

export function PolicyPage({ kind }: { kind: 'privacy' | 'terms' }) {
  const privacy=kind==='privacy'
  return <SiteLayout><article className="container-pad max-w-4xl py-16 sm:py-24">
    <p className="mb-5 inline-flex rounded-full bg-neutral-100 px-4 py-2 text-xs font-bold uppercase tracking-widest">Draft — owner/legal approval required</p>
    <h1 className="text-5xl font-semibold tracking-[-.06em]">{privacy?'Privacy notice':'Terms of service'}</h1>
    <p className="mt-6 text-sm leading-8 text-neutral-600">This informational draft describes the planned StraightUp system; it is not a finalized or legally approved company policy. A published operator identity, business address, support contact, jurisdiction and effective date must be approved before production.</p>
    {privacy ? <>
      <h2 className="mt-12 text-2xl font-semibold">Information collected</h2>
      <p className="mt-4 text-sm leading-8 text-neutral-600">Order inquiries collect contact names, email addresses, phone numbers, product and delivery preferences, optional business details and optional privately stored artwork. Accounts collect names, email addresses and salted password hashes. Basic security records help limit misuse.</p>
      <h2 className="mt-9 text-2xl font-semibold">How it is used</h2>
      <p className="mt-4 text-sm leading-8 text-neutral-600">Information supports account security, email verification, password recovery, inquiries and StraightUp operations. Published digital profiles are planned for later phases and will have explicit visibility controls.</p>
      <h2 className="mt-9 text-2xl font-semibold">Retention and rights</h2>
      <p className="mt-4 text-sm leading-8 text-neutral-600">The business owner must approve retention periods, deletion and correction request channels, processors, cross-border transfers and legal basis before launch. Submitted inquiry data is visible to authorized administrators only.</p>
    </> : <>
      <h2 className="mt-12 text-2xl font-semibold">Inquiries are not purchases</h2>
      <p className="mt-4 text-sm leading-8 text-neutral-600">Submitting a form requests a quote or order discussion. It does not reserve inventory, establish a final price, confirm payment, or guarantee shipment.</p>
      <h2 className="mt-9 text-2xl font-semibold">Card compatibility</h2>
      <p className="mt-4 text-sm leading-8 text-neutral-600">NFC behavior depends on phone hardware and settings. Printed QR codes offer a fallback, but an internet connection is needed to open a digital destination.</p>
      <h2 className="mt-9 text-2xl font-semibold">Pending owner approval</h2>
      <p className="mt-4 text-sm leading-8 text-neutral-600">Warranty, refunds, shipping and delivery, dispute handling, permitted profile content, service continuity and local governing law must be defined before accepting production payments.</p>
    </>}
    <p className="mt-12 text-sm text-neutral-500">For the latest approved policies, check this page before placing a confirmed order. <Link to="/support" className="underline">Support information</Link>.</p>
  </article></SiteLayout>
}

export function CardMockup({ small = false }: { small?: boolean }) {
  return <div className={'relative mx-auto w-full ' + (small ? 'max-w-sm' : 'max-w-[570px]')}
    role="img" aria-label="Black TAPOST NFC business card concept with contactless symbol and QR demonstration">
    <div className="aspect-[1.62/1] overflow-hidden rounded-[24px] border border-white/15 bg-[#101010] text-white shadow-[0_28px_70px_-20px_rgba(0,0,0,.38)]">
      <div className="relative flex h-full flex-col justify-between overflow-hidden px-[8%] py-[8%]">
        <svg aria-hidden className="pointer-events-none absolute -right-[20%] -top-[55%] h-[180%] w-[125%] opacity-[.07]" viewBox="0 0 400 400" fill="none">
          {Array.from({length:7},(_,i)=><circle key={i} cx="200" cy="200" r={48+i*35} stroke="white" strokeWidth="2"/>)}
        </svg>
        <div className="relative flex items-start justify-between">
          <span className="text-2xl font-black tracking-[-.09em] sm:text-[2.1rem]">TAPOST<span className="text-neutral-500">.</span></span>
          <svg aria-label="Contactless" role="img" viewBox="0 0 32 32" width="35" height="35" fill="none" stroke="white" strokeWidth="2.2" strokeLinecap="round">
            <path d="M10 12c5 2 5 6 0 8M15 7c9 5 9 13 0 18M20 3c12 8 12 18 0 26M5 15v4"/>
          </svg>
        </div>
        <div className="relative flex items-end justify-between gap-4">
          <div><p className="mb-2 text-[9px] font-medium uppercase tracking-[.25em] text-neutral-400 sm:text-xs">Your introduction, simplified.</p>
            <span className="text-sm font-semibold tracking-wide sm:text-base">Tap · Scan · Connect</span></div>
          <div className="grid h-14 w-14 shrink-0 grid-cols-5 gap-[3px] rounded-lg bg-white p-[7px]" aria-hidden="true">
            {Array.from({length:25},(_,i)=><span key={i} className={(i%3===0 || [0,1,5,6,18,19,23,24,12,13,16].includes(i))?'bg-neutral-950':'bg-white'}/>)}
          </div>
        </div>
      </div>
    </div>
    {!small && <div className="mx-auto mt-5 flex items-center justify-center gap-2 text-xs font-medium text-neutral-500"><span className="h-2 w-2 rounded-full bg-neutral-950"/> Concept card · Physical appearance may vary</div>}
  </div>
}

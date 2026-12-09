import { screens, screenSrc, type ScreenKey } from "@/lib/screens";

type PhoneProps = {
  screen: ScreenKey;
  /** The hero's phones load first; every other one waits until it is near the viewport. */
  priority?: boolean;
  /** Rendered width of the phone, for picking the 360 or 720 px screenshot. */
  sizes?: string;
  className?: string;
};

/**
 * A real app screenshot inside a modern phone frame (drawn in CSS, so it stays sharp at
 * any size and costs no image download).
 */
export function Phone({ screen, priority = false, sizes = "(min-width: 1024px) 300px, 60vw", className = "" }: PhoneProps) {
  return (
    <div
      className={`relative rounded-[2.6rem] bg-linear-to-b from-[#2a2a38] to-[#101018] p-[3.2%] shadow-[0_40px_80px_-20px_rgb(20_20_60/0.45),0_0_0_1px_rgb(255_255_255/0.08)_inset] ${className}`}
    >
      {/* Side buttons */}
      <span aria-hidden className="absolute top-[18%] -right-[3px] h-[9%] w-[3px] rounded-r-sm bg-[#1d1d28]" />
      <span aria-hidden className="absolute top-[30%] -right-[3px] h-[14%] w-[3px] rounded-r-sm bg-[#1d1d28]" />
      <div className="relative aspect-[1/2] overflow-hidden rounded-[2.15rem] bg-white">
        {/* eslint-disable-next-line @next/next/no-img-element -- pre-optimized WebP with srcset */}
        <img
          src={screenSrc(screen, 720)}
          srcSet={`${screenSrc(screen, 360)} 360w, ${screenSrc(screen, 720)} 720w`}
          sizes={sizes}
          width={720}
          height={1440}
          alt={screens[screen].alt}
          loading={priority ? "eager" : "lazy"}
          fetchPriority={priority ? "high" : "auto"}
          decoding="async"
          className="h-full w-full object-cover"
        />
        {/* Camera punch-hole */}
        <span aria-hidden className="absolute top-[1.15%] left-1/2 h-[2.1%] w-[4.2%] -translate-x-1/2 rounded-full bg-[#0b0b10]" />
      </div>
    </div>
  );
}

/** The app's robot-coach icon (public/logo.png, from the app's own artwork). */
export function Logo({ size = 36, className = "" }: { size?: number; className?: string }) {
  return (
    // eslint-disable-next-line @next/next/no-img-element -- tiny static icon
    <img
      src="/logo.png"
      alt=""
      width={size}
      height={size}
      className={`rounded-[28%] shadow-[0_4px_14px_-4px_rgb(76_93_255/0.6)] ${className}`}
      style={{ width: size, height: size }}
    />
  );
}

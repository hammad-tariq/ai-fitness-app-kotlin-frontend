"use client";

import { usePathname } from "next/navigation";
import { useEffect, useRef } from "react";

/**
 * The mobile menu's <details>. The header stays mounted during client-side navigation, so
 * this closes the menu when a link inside it is tapped or the page changes.
 */
export function MenuDetails({ className, children }: { className?: string; children: React.ReactNode }) {
  const ref = useRef<HTMLDetailsElement>(null);
  const pathname = usePathname();

  useEffect(() => {
    if (ref.current) ref.current.open = false;
  }, [pathname]);

  return (
    <details
      ref={ref}
      className={className}
      onClick={(event) => {
        if (ref.current && (event.target as HTMLElement).closest("a")) ref.current.open = false;
      }}
    >
      {children}
    </details>
  );
}

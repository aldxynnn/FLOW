import type { SVGProps } from 'react';

interface TruckProps extends SVGProps<SVGSVGElement> {
  variant?: 'truck' | 'van' | 'maintenance';
}

/**
 * Bespoke isometric 3D cargo truck/van illustration matching the FLOW v3.0 Cargo Diorama aesthetic.
 * Consumes semantic CSS variables so zero raw hex sprawl is introduced.
 */
export function IsometricTruck({
  variant = 'truck',
  className = 'h-16 w-28',
  ...props
}: TruckProps) {
  const isVan = variant === 'van';
  const stripeColor =
    variant === 'maintenance'
      ? 'var(--color-diorama-amber)'
      : 'var(--color-diorama-coral)';

  return (
    <svg
      viewBox="0 0 144 92"
      fill="none"
      aria-hidden="true"
      className={className}
      {...props}
    >
      {/* Ground ambient shadow */}
      <ellipse
        cx="72"
        cy="78"
        rx="54"
        ry="10"
        fill="var(--color-diorama-ink)"
        fillOpacity="0.14"
      />

      {/* Cargo Box — left shaded ceramic wall */}
      <path
        d={isVan ? 'M26 36 L82 22 L82 58 L26 70 Z' : 'M18 28 L84 12 L84 54 L18 68 Z'}
        fill="var(--color-diorama-surface)"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.5"
        strokeLinejoin="round"
      />
      {/* Cargo Box — warm top roof */}
      <path
        d={
          isVan
            ? 'M26 36 L50 25 L106 11 L82 22 Z'
            : 'M18 28 L46 16 L112 2 L84 12 Z'
        }
        fill="var(--color-diorama-apricot)"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.2"
        strokeLinejoin="round"
      />
      {/* Cargo Box — right side face */}
      <path
        d={
          isVan
            ? 'M82 22 L106 11 L106 46 L82 58 Z'
            : 'M84 12 L112 2 L112 42 L84 54 Z'
        }
        fill="var(--color-diorama-canvas)"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.2"
        strokeLinejoin="round"
      />

      {/* Persimmon Coral livery stripe */}
      <path
        d={isVan ? 'M26 52 L82 39 L82 47 L26 60 Z' : 'M18 46 L84 31 L84 40 L18 55 Z'}
        fill={stripeColor}
      />
      <path
        d={isVan ? 'M82 39 L106 28 L106 36 L82 47 Z' : 'M84 31 L112 19 L112 28 L84 40 Z'}
        fill={stripeColor}
        fillOpacity="0.85"
      />

      {/* Cab chassis block */}
      <path
        d="M84 36 L116 28 L126 42 L126 60 L84 70 Z"
        fill="var(--color-diorama-surface)"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.4"
        strokeLinejoin="round"
      />
      {/* Cab roof */}
      <path
        d="M84 36 L102 27 L122 23 L116 28 Z"
        fill="var(--color-diorama-apricot)"
      />
      {/* Espresso windshield */}
      <path
        d="M95 38 L114 33 L121 43 L95 49 Z"
        fill="var(--color-diorama-ink)"
      />
      {/* Windshield gloss highlight */}
      <path
        d="M100 38 L107 36 L111 42 L104 44 Z"
        fill="var(--color-diorama-surface)"
        fillOpacity="0.22"
      />

      {/* Lower Espresso chassis skirt */}
      <path
        d="M22 68 L84 54 L126 58 L126 64 L84 73 L22 72 Z"
        fill="var(--color-diorama-ink)"
      />

      {/* Headlight coral/apricot dot */}
      <rect
        x="118"
        y="50"
        width="6"
        height="4"
        rx="2"
        fill={stripeColor}
      />

      {/* Rear wheel */}
      <circle cx="44" cy="70" r="9.5" fill="var(--color-diorama-ink)" />
      <circle cx="44" cy="70" r="4.5" fill="var(--color-diorama-surface)" />
      <circle cx="44" cy="70" r="1.8" fill="var(--color-diorama-coral)" />

      {/* Front wheel */}
      <circle cx="104" cy="66" r="9.5" fill="var(--color-diorama-ink)" />
      <circle cx="104" cy="66" r="4.5" fill="var(--color-diorama-surface)" />
      <circle cx="104" cy="66" r="1.8" fill="var(--color-diorama-coral)" />
    </svg>
  );
}

/**
 * Miniature 3D isometric port gantry crane for the left anchor of the Corridor Diorama Ribbon.
 */
export function IsometricPortCrane({
  className = 'h-9 w-9',
  ...props
}: SVGProps<SVGSVGElement>) {
  return (
    <svg
      viewBox="0 0 48 48"
      fill="none"
      aria-hidden="true"
      className={className}
      {...props}
    >
      {/* Pier ceramic plinth */}
      <path
        d="M6 34 L24 42 L42 34 L24 26 Z"
        fill="var(--color-diorama-canvas)"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.2"
      />
      {/* Stacked container */}
      <path d="M13 33 L21 37 L21 30 L13 26 Z" fill="var(--color-diorama-coral)" />
      <path d="M21 37 L29 33 L29 26 L21 30 Z" fill="var(--color-diorama-coral-ink)" />
      <path d="M13 26 L21 22 L29 26 L21 30 Z" fill="var(--color-diorama-apricot-deep)" />
      {/* Gantry crane legs */}
      <path
        d="M27 32 L27 12 L34 15 L34 31"
        stroke="var(--color-diorama-ink)"
        strokeWidth="2.4"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      {/* Gantry boom arm */}
      <path
        d="M11 16 L39 10"
        stroke="var(--color-diorama-ink)"
        strokeWidth="2.6"
        strokeLinecap="round"
      />
      {/* Hoist cable */}
      <path
        d="M18 15 L18 23"
        stroke="var(--color-diorama-coral)"
        strokeWidth="1.8"
        strokeLinecap="round"
      />
      <circle cx="18" cy="24" r="2" fill="var(--color-diorama-coral)" />
    </svg>
  );
}

/**
 * Miniature 3D isometric warehouse hub with verified mint badge for the right anchor of the Corridor Ribbon.
 */
export function IsometricWarehouseHub({
  className = 'h-9 w-9',
  verified = true,
  ...props
}: SVGProps<SVGSVGElement> & { verified?: boolean }) {
  return (
    <svg
      viewBox="0 0 48 48"
      fill="none"
      aria-hidden="true"
      className={className}
      {...props}
    >
      {/* Base slab */}
      <path
        d="M6 34 L24 42 L42 34 L24 26 Z"
        fill="var(--color-diorama-canvas)"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.2"
      />
      {/* Warehouse left wall */}
      <path
        d="M11 32 L24 38 L24 23 L11 17 Z"
        fill="var(--color-diorama-surface)"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.2"
      />
      {/* Warehouse right wall */}
      <path
        d="M24 38 L37 32 L37 17 L24 23 Z"
        fill="var(--color-diorama-apricot)"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.2"
      />
      {/* Roof */}
      <path
        d="M11 17 L24 11 L37 17 L24 23 Z"
        fill="var(--color-diorama-surface)"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.2"
      />
      {/* Loading dock bay */}
      <path d="M15 34 L20 36 L20 29 L15 27 Z" fill="var(--color-diorama-ink)" />
      {/* Mint verification badge */}
      {verified && (
        <g>
          <circle cx="36" cy="14" r="6.5" fill="var(--color-diorama-mint)" />
          <path
            d="M33 14.2 L35.1 16.3 L39.2 12.2"
            stroke="var(--color-diorama-surface)"
            strokeWidth="1.8"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
        </g>
      )}
    </svg>
  );
}

/**
 * FLOW brand emblem matching the Espresso Ink circular badge with Persimmon Coral "F".
 */
export function FlowBrandMark({
  className = 'h-9 w-9'
}: {
  className?: string;
}) {
  return (
    <span
      className={`inline-flex shrink-0 items-center justify-center rounded-full bg-diorama-ink font-extrabold text-diorama-coral ${className}`}
      aria-hidden="true"
    >
      F
    </span>
  );
}

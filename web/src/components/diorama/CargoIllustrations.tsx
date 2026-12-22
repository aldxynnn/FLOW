import type { SVGProps } from 'react';

interface BrandMarkProps extends SVGProps<SVGSVGElement> {
  inverted?: boolean;
}

/**
 * Official FLOW vector emblem — sweeping coral "F" motion ribbons over a cab-over cargo truck.
 * Adapts automatically to light ceramic or dark espresso surfaces with zero raster blur.
 */
export function FlowBrandMark({
  inverted = false,
  className = 'h-9 w-9',
  ...props
}: BrandMarkProps) {
  const bodyFill = inverted ? 'var(--color-diorama-surface)' : 'var(--color-diorama-ink)';
  const cutoutFill = inverted ? 'var(--color-diorama-ink)' : 'var(--color-diorama-surface)';

  return (
    <svg
      viewBox="0 0 128 128"
      fill="none"
      role="img"
      aria-label="FLOW"
      className={`shrink-0 ${className}`}
      {...props}
    >
      <path
        d="M22 44C26.5 23 41 12 66 12H114C116.6 12 118.1 14.9 116.5 17L105.6 31.8C102.6 35.8 97.9 38.2 92.9 38.2H56.5C43.5 38.2 33.8 43.2 26.8 52.5C24.9 55 21.1 53.3 21.7 50.2L22 44Z"
        fill="var(--color-diorama-coral)"
      />
      <path
        d="M17.5 76.5C23.5 55.5 37.5 46.5 60.5 46.5H95.5C98.1 46.5 99.6 49.4 98 51.5L89.6 62.6C86.9 66.2 82.6 68.3 78.1 68.3H51.5C39.2 68.3 29.8 73.8 21.8 84.8C20 87.3 16.5 85.4 17.5 76.5Z"
        fill="var(--color-diorama-coral-ink)"
      />
      <path
        d="M12.5 109.2L21.4 92.6C28.2 80.5 38.6 76 52.5 76H68.2C74.2 76 79.8 78.5 83.9 82.9L92.2 91.8C94.9 94.7 96.4 98.5 96.4 102.5V105.2C96.4 108.4 93.8 111 90.6 111H86.4C86.4 105.2 81.7 100.5 75.9 100.5C70.1 100.5 65.4 105.2 65.4 111H53.8C53.8 105.2 49.1 100.5 43.3 100.5C37.5 100.5 32.8 105.2 32.8 111H16.5C13.3 111 10.9 112.1 12.5 109.2Z"
        fill={bodyFill}
      />
      <path
        d="M70.5 83.5H77.8C80.3 83.5 82.7 84.6 84.4 86.5L89.1 91.8C89.8 92.6 89.2 93.8 88.1 93.8H70.5C69.4 93.8 68.5 92.9 68.5 91.8V85.5C68.5 84.4 69.4 83.5 70.5 83.5Z"
        fill={cutoutFill}
      />
      <rect x="28" y="88.5" width="21" height="3.8" rx="1.9" fill={cutoutFill} />
      <rect x="23" y="95.8" width="16" height="3.8" rx="1.9" fill="var(--color-diorama-coral)" />
      <circle cx="43.3" cy="110.5" r="7.8" fill={bodyFill} />
      <circle cx="43.3" cy="110.5" r="3.1" fill={cutoutFill} />
      <circle cx="75.9" cy="110.5" r="7.8" fill={bodyFill} />
      <circle cx="75.9" cy="110.5" r="3.1" fill={cutoutFill} />
    </svg>
  );
}

/**
 * Clean architectural side-profile fleet blueprint illustration for Vehicles garage cards.
 */
export function VehicleBlueprintSvg({
  bodyType,
  active = false,
  className = 'h-20 w-full'
}: {
  bodyType: string;
  active?: boolean;
  className?: string;
}) {
  const isVan = /van|pickup|blind|minibus/i.test(bodyType);
  const accent = active ? 'var(--color-diorama-coral)' : 'var(--color-diorama-ink-soft)';

  return (
    <svg
      viewBox="0 0 260 92"
      fill="none"
      aria-hidden="true"
      className={className}
    >
      {/* Subtle architectural datum ground line */}
      <line
        x1="18"
        y1="78"
        x2="242"
        y2="78"
        stroke="var(--color-diorama-border)"
        strokeWidth="1.5"
        strokeDasharray="3 3"
      />
      <ellipse cx="132" cy="79" rx="76" ry="4" fill="var(--color-diorama-ink)" fillOpacity="0.06" />

      {isVan ? (
        <g>
          {/* Delivery Van Body */}
          <path
            d="M46 28C46 24.7 48.7 22 52 22H166C174 22 181 26 186 32.5L204 52C207 55.3 209 59.5 209 64V68C209 70.2 207.2 72 205 72H52C48.7 72 46 69.3 46 66V28Z"
            fill="var(--color-diorama-surface)"
            stroke="var(--color-diorama-ink)"
            strokeWidth="2"
          />
          {/* Accent body stripe */}
          <rect x="47" y="54" width="128" height="4" fill={accent} />
          {/* Cab windshield */}
          <path
            d="M167 28H176L194 48H167V28Z"
            fill="var(--color-diorama-canvas)"
            stroke="var(--color-diorama-ink)"
            strokeWidth="1.5"
            strokeLinejoin="round"
          />
          {/* Cargo door panel line */}
          <line x1="118" y1="22" x2="118" y2="71" stroke="var(--color-diorama-border)" strokeWidth="1.5" />
          {/* Wheels */}
          <circle cx="84" cy="72" r="11" fill="var(--color-diorama-ink)" />
          <circle cx="84" cy="72" r="4.5" fill="var(--color-diorama-surface)" />
          <circle cx="176" cy="72" r="11" fill="var(--color-diorama-ink)" />
          <circle cx="176" cy="72" r="4.5" fill="var(--color-diorama-surface)" />
        </g>
      ) : (
        <g>
          {/* Box Cargo Container */}
          <rect
            x="38"
            y="14"
            width="116"
            height="50"
            rx="4"
            fill="var(--color-diorama-surface)"
            stroke="var(--color-diorama-ink)"
            strokeWidth="2"
          />
          {/* Container architectural ribs */}
          <line x1="68" y1="15" x2="68" y2="63" stroke="var(--color-diorama-divider)" strokeWidth="1.5" />
          <line x1="98" y1="15" x2="98" y2="63" stroke="var(--color-diorama-divider)" strokeWidth="1.5" />
          <line x1="128" y1="15" x2="128" y2="63" stroke="var(--color-diorama-divider)" strokeWidth="1.5" />
          {/* Coral Brand Stripe */}
          <rect x="39" y="52" width="114" height="5" fill={accent} />

          {/* Chassis Rail */}
          <rect x="44" y="64" width="170" height="7" rx="2" fill="var(--color-diorama-ink-soft)" />

          {/* Cab-over Tractor */}
          <path
            d="M160 28C160 25.8 161.8 24 164 24H192C197 24 201.5 26.8 204 31.2L214 48C215.3 50.2 216 52.8 216 55.4V64H160V28Z"
            fill="var(--color-diorama-surface)"
            stroke="var(--color-diorama-ink)"
            strokeWidth="2"
            strokeLinejoin="round"
          />
          {/* Cab Windshield */}
          <path
            d="M180 30H194L206 46H180V30Z"
            fill="var(--color-diorama-canvas)"
            stroke="var(--color-diorama-ink)"
            strokeWidth="1.5"
            strokeLinejoin="round"
          />
          {/* Front headlight */}
          <rect x="210" y="55" width="5" height="4" rx="1" fill="var(--color-diorama-coral)" />

          {/* Wheels */}
          <circle cx="76" cy="72" r="11" fill="var(--color-diorama-ink)" />
          <circle cx="76" cy="72" r="4.5" fill="var(--color-diorama-surface)" />
          <circle cx="104" cy="72" r="11" fill="var(--color-diorama-ink)" />
          <circle cx="104" cy="72" r="4.5" fill="var(--color-diorama-surface)" />
          <circle cx="186" cy="72" r="11" fill="var(--color-diorama-ink)" />
          <circle cx="186" cy="72" r="4.5" fill="var(--color-diorama-surface)" />
        </g>
      )}
    </svg>
  );
}

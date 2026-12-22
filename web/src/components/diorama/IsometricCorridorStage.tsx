import { useState, type MouseEvent } from 'react';
import { CheckCircle2, MapPin, Pentagon, Smartphone } from 'lucide-react';

interface WorkflowStage {
  id: 'dispatch' | 'driver' | 'geofence' | 'pod';
  code: string;
  label: string;
  title: string;
  detail: string;
  icon: typeof MapPin;
}

const STAGES: WorkflowStage[] = [
  {
    id: 'dispatch',
    code: '01',
    label: 'Dispatch',
    title: 'Pin real pickup & drop-off locations',
    detail: 'Search coordinates via Nominatim or pick a saved hub so distance and map pins stay exact.',
    icon: MapPin
  },
  {
    id: 'driver',
    code: '02',
    label: 'Driver GPS',
    title: 'Offline-first Android companion',
    detail: 'Drivers launch Google Maps, stream live GPS, and queue updates locally if signal drops.',
    icon: Smartphone
  },
  {
    id: 'geofence',
    code: '03',
    label: 'Geofences',
    title: 'PostGIS warehouse zone alerts',
    detail: 'Draw polygon zones directly on the 3D/2D map to log automatic vehicle entry, exit, and dwell time.',
    icon: Pentagon
  },
  {
    id: 'pod',
    code: '04',
    label: 'Verified POD',
    title: 'Proof of delivery & SHA-256 audit',
    detail: 'Capture recipient sign-off with photos, share customer tracking links, and verify the audit hash chain.',
    icon: CheckCircle2
  }
];

/**
 * Interactive 3D isometric architectural diorama showcasing FLOW's real four-stage fleet workflow.
 * Consumes FLOW design tokens exclusively (zero raw hex sprawl, zero fake telemetry).
 */
export function IsometricCorridorStage() {
  const [activeId, setActiveId] = useState<WorkflowStage['id']>('dispatch');
  const [tilt, setTilt] = useState({ x: 0, y: 0 });

  const activeStage = STAGES.find((s) => s.id === activeId) ?? STAGES[0]!;

  const handlePointerMove = (event: MouseEvent<HTMLDivElement>) => {
    const rect = event.currentTarget.getBoundingClientRect();
    if (!rect.width || !rect.height) return;
    const nx = (event.clientX - rect.left) / rect.width - 0.5;
    const ny = (event.clientY - rect.top) / rect.height - 0.5;
    setTilt({
      x: Number((-ny * 5).toFixed(2)),
      y: Number((nx * 6).toFixed(2))
    });
  };

  const resetTilt = () => setTilt({ x: 0, y: 0 });

  return (
    <div className="space-y-4">
      {/* Interactive 3D Perspective Stage */}
      <div
        onMouseMove={handlePointerMove}
        onMouseLeave={resetTilt}
        className="diorama-card flow-blueprint-grid relative overflow-hidden p-5 sm:p-6"
      >
        <div className="flex items-center justify-between gap-2">
          <div className="diorama-mono text-xs font-bold uppercase tracking-wider text-diorama-muted">
            Interactive corridor architecture
          </div>
          <div className="diorama-mono rounded-full border border-diorama-border bg-diorama-surface px-2.5 py-0.5 text-xs font-bold text-diorama-ink">
            {activeStage.code} · {activeStage.label}
          </div>
        </div>

        {/* 3D Isometric Board */}
        <div
          className="relative mx-auto mt-4 flex h-[230px] w-full items-center justify-center sm:h-[260px]"
          style={{ perspective: '1100px' }}
        >
          <div
            className="relative h-[220px] w-full max-w-[490px] transition-transform duration-300 ease-out"
            style={{
              transform: `rotateX(${12 + tilt.x}deg) rotateY(${-6 + tilt.y}deg)`,
              transformStyle: 'preserve-3d'
            }}
          >
            <svg
              viewBox="0 0 520 260"
              fill="none"
              role="img"
              aria-label="Interactive 3D architectural view of FLOW dispatch, GPS corridor, geofence zones, and delivery verification"
              className="h-full w-full drop-shadow-[0_18px_22px_rgba(20,18,16,0.12)]"
            >
              {/* Isometric Architectural Base Slab (extruded ceramic plate) */}
              <polygon
                points="260,26 496,118 260,224 24,118"
                fill="var(--color-diorama-surface)"
                stroke="var(--color-diorama-border)"
                strokeWidth="1.5"
              />
              <polygon
                points="24,118 260,224 260,238 24,132"
                fill="var(--color-diorama-border)"
              />
              <polygon
                points="496,118 260,224 260,238 496,132"
                fill="var(--color-diorama-ink)"
                fillOpacity="0.14"
              />

              {/* Subtle Road Grid Lines on Slab */}
              <g stroke="var(--color-diorama-divider)" strokeWidth="1">
                <line x1="84" y1="95" x2="320" y2="196" />
                <line x1="142" y1="72" x2="378" y2="173" />
                <line x1="202" y1="49" x2="438" y2="150" />
                <line x1="84" y1="145" x2="320" y2="50" />
                <line x1="142" y1="170" x2="378" y2="73" />
                <line x1="202" y1="196" x2="438" y2="96" />
              </g>

              {/* Origin Hub Geofence Polygon (Zone A) */}
              <polygon
                points="126,104 190,129 144,151 80,126"
                fill="var(--color-diorama-mint)"
                fillOpacity={activeId === 'dispatch' || activeId === 'geofence' ? '0.24' : '0.12'}
                stroke="var(--color-diorama-mint-ink)"
                strokeWidth={activeId === 'dispatch' || activeId === 'geofence' ? '2' : '1.2'}
                strokeDasharray="4 3"
              />

              {/* Extruded 3D Warehouse Buildings at Origin Hub A */}
              <g>
                <polygon
                  points="130,96 158,107 136,118 108,107"
                  fill="var(--color-diorama-surface)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="108,107 136,118 136,134 108,123"
                  fill="var(--color-diorama-canvas)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="158,107 136,118 136,134 158,123"
                  fill="var(--color-diorama-border)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="130,96 158,107 152,110 124,99"
                  fill={activeId === 'dispatch' ? 'var(--color-diorama-coral)' : 'var(--color-diorama-ink)'}
                />
              </g>

              {/* Mid-corridor Architectural City Blocks (3D Extrusions) */}
              <g opacity="0.92">
                <polygon
                  points="246,66 270,76 248,86 224,76"
                  fill="var(--color-diorama-surface)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="224,76 248,86 248,112 224,102"
                  fill="var(--color-diorama-canvas)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="270,76 248,86 248,112 270,102"
                  fill="var(--color-diorama-border)"
                  stroke="var(--color-diorama-border)"
                />

                <polygon
                  points="282,56 300,63 284,71 266,63"
                  fill="var(--color-diorama-surface)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="266,63 284,71 284,92 266,84"
                  fill="var(--color-diorama-canvas)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="300,63 284,71 284,92 300,84"
                  fill="var(--color-diorama-border)"
                  stroke="var(--color-diorama-border)"
                />

                <polygon
                  points="236,154 260,164 238,174 214,164"
                  fill="var(--color-diorama-surface)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="214,164 238,174 238,194 214,184"
                  fill="var(--color-diorama-canvas)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="260,164 238,174 238,194 260,184"
                  fill="var(--color-diorama-border)"
                  stroke="var(--color-diorama-border)"
                />
              </g>

              {/* Destination Hub Geofence Polygon (Zone B) */}
              <polygon
                points="366,102 440,130 390,154 316,126"
                fill={
                  activeId === 'geofence' || activeId === 'pod'
                    ? 'var(--color-diorama-coral)'
                    : 'var(--color-diorama-ink)'
                }
                fillOpacity={activeId === 'geofence' || activeId === 'pod' ? '0.2' : '0.09'}
                stroke={
                  activeId === 'geofence' || activeId === 'pod'
                    ? 'var(--color-diorama-coral-ink)'
                    : 'var(--color-diorama-ink-soft)'
                }
                strokeWidth={activeId === 'geofence' || activeId === 'pod' ? '2.2' : '1.2'}
                strokeDasharray="4 3"
              />

              {/* Extruded 3D Destination Distribution Center */}
              <g>
                <polygon
                  points="384,92 418,105 392,118 358,105"
                  fill="var(--color-diorama-surface)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="358,105 392,118 392,138 358,125"
                  fill="var(--color-diorama-canvas)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="418,105 392,118 392,138 418,125"
                  fill="var(--color-diorama-border)"
                  stroke="var(--color-diorama-border)"
                />
                <polygon
                  points="384,92 418,105 411,108 377,95"
                  fill={activeId === 'pod' ? 'var(--color-diorama-mint)' : 'var(--color-diorama-ink)'}
                />
              </g>

              {/* Real Corridor Route Path (Persimmon Coral) */}
              <path
                d="M150 128 C205 148 232 106 276 122 C314 136 334 132 374 126"
                stroke="var(--color-diorama-coral)"
                strokeWidth="9"
                strokeLinecap="round"
                strokeOpacity="0.16"
              />
              <path
                d="M150 128 C205 148 232 106 276 122 C314 136 334 132 374 126"
                stroke="var(--color-diorama-coral)"
                strokeWidth="3.5"
                strokeLinecap="round"
              />
              <path
                d="M150 128 C205 148 232 106 276 122 C314 136 334 132 374 126"
                stroke="var(--color-diorama-surface)"
                strokeWidth="1.5"
                strokeLinecap="round"
                className="flow-corridor-dash"
              />

              {/* Origin Pin A */}
              <g transform="translate(150, 128)">
                <circle
                  r="11"
                  fill="var(--color-diorama-mint)"
                  stroke="var(--color-diorama-surface)"
                  strokeWidth="2.5"
                />
                <text
                  textAnchor="middle"
                  dy="4"
                  fill="var(--color-diorama-surface)"
                  fontSize="10"
                  fontWeight="800"
                  fontFamily="JetBrains Mono, monospace"
                >
                  A
                </text>
              </g>

              {/* Live Moving Vehicle Marker with Radar Ring */}
              <g
                transform={
                  activeId === 'dispatch'
                    ? 'translate(198, 134)'
                    : activeId === 'driver'
                      ? 'translate(264, 118)'
                      : activeId === 'geofence'
                        ? 'translate(328, 130)'
                        : 'translate(366, 126)'
                }
                style={{ transition: 'transform 420ms cubic-bezier(0.22, 1, 0.36, 1)' }}
              >
                <circle r="20" fill="var(--color-diorama-coral)" fillOpacity="0.18" />
                <circle
                  r="12"
                  fill="var(--color-diorama-ink)"
                  stroke="var(--color-diorama-surface)"
                  strokeWidth="2.5"
                />
                <polygon points="0,-5 5,4 -5,4" fill="var(--color-diorama-coral)" />
              </g>

              {/* Destination Pin B */}
              <g transform="translate(378, 125)">
                <circle
                  r="11"
                  fill={activeId === 'pod' ? 'var(--color-diorama-mint)' : 'var(--color-diorama-ink)'}
                  stroke="var(--color-diorama-surface)"
                  strokeWidth="2.5"
                />
                <text
                  textAnchor="middle"
                  dy="4"
                  fill="var(--color-diorama-surface)"
                  fontSize="10"
                  fontWeight="800"
                  fontFamily="JetBrains Mono, monospace"
                >
                  B
                </text>
              </g>
            </svg>
          </div>
        </div>

        {/* Active Stage Readout Strip */}
        <div className="diorama-tile mt-2 flex items-start gap-3 border border-diorama-border bg-diorama-surface p-3.5">
          <div className="diorama-control flex h-9 w-9 shrink-0 items-center justify-center bg-diorama-ink text-diorama-surface">
            <activeStage.icon className="h-4 w-4 text-diorama-coral" />
          </div>
          <div className="min-w-0">
            <div className="text-sm font-extrabold tracking-tight text-diorama-ink">
              {activeStage.title}
            </div>
            <p className="mt-0.5 text-xs leading-relaxed text-diorama-ink-soft">
              {activeStage.detail}
            </p>
          </div>
        </div>
      </div>

      {/* 4 Interactive Stage Selector Pills */}
      <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-4">
        {STAGES.map((stage) => {
          const isActive = stage.id === activeId;
          return (
            <button
              key={stage.id}
              type="button"
              onMouseEnter={() => setActiveId(stage.id)}
              onFocus={() => setActiveId(stage.id)}
              onClick={() => setActiveId(stage.id)}
              className={`diorama-tile border px-3 py-2.5 text-left ${
                isActive
                  ? 'border-diorama-ink bg-diorama-ink text-diorama-surface shadow-sm'
                  : 'border-diorama-border bg-diorama-surface text-diorama-ink hover:border-diorama-coral'
              }`}
            >
              <div
                className={`diorama-mono text-xs font-bold ${
                  isActive ? 'text-diorama-coral' : 'text-diorama-muted'
                }`}
              >
                {stage.code}
              </div>
              <div className="mt-0.5 truncate text-xs font-extrabold">{stage.label}</div>
            </button>
          );
        })}
      </div>
    </div>
  );
}

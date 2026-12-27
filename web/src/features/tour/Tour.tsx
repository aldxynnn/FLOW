import { useEffect, useRef, useState } from 'react';
import {
  ArrowDown,
  ArrowRight,
  ArrowUpRight,
  ChevronLeft,
  ChevronRight,
  Menu,
  Rotate3D,
  ScanLine,
  X
} from 'lucide-react';
import { Wordmark } from '../../components/common/Wordmark';
import { TrackingDialog } from './TrackingDialog';
import type { Studio } from './studio';
import './tour.css';

const localApk = import.meta.env.DEV && import.meta.env.VITE_FLOW_LOCAL_APK === '1';
const chapters = [
  {
    name: 'Overview',
    label: 'Fleet operations platform',
    title: ['Freight', 'in motion'],
    body: 'Dispatch trucks, follow live routes and confirm deliveries in one workspace.',
    action: 'Try demo',
    href: '/demo',
    image: 'flow-hero',
    caption: 'Fleet vehicle',
    code: 'B 9204 FLW'
  },
  {
    name: 'Dispatch',
    label: 'Trip planning',
    title: ['Ready', 'to roll'],
    body: 'Choose a truck and driver. Send the route straight to the driver’s Android phone.',
    action: 'Explore dispatch',
    href: '/demo?view=trips',
    image: 'stage-1',
    caption: 'Origin',
    code: 'Soekarno-Hatta'
  },
  {
    name: 'In transit',
    label: 'Live tracking',
    title: ['Along', 'the route'],
    body: 'Follow each vehicle on the map. See when the GPS goes quiet or a truck reaches a delivery zone.',
    action: 'View fleet map',
    href: '/demo',
    image: 'stage-2',
    caption: 'Route',
    code: 'CGK — JKT'
  },
  {
    name: 'Offline',
    label: 'Driver app',
    title: ['Work', 'offline'],
    body: 'Start or finish trips and record GPS points without a signal. FLOW syncs them in order when you reconnect.',
    action: 'Get the Android app',
    href: localApk
      ? '/local-preview/FLOW-Online.apk'
      : 'https://github.com/aldxynnn/FLOW/releases/latest',
    image: 'stage-3',
    caption: 'Arrival',
    code: 'Tanjung Priok'
  },
  {
    name: 'Delivery',
    label: 'Proof of delivery',
    title: ['Signed', '& delivered'],
    body: 'Share a tracking link so customers can see who received the shipment, when it arrived and the delivery photo.',
    action: 'View sample delivery',
    href: '/demo/track/4',
    image: 'stage-4',
    caption: 'Waybill',
    code: 'FLW-2404'
  }
] as const;
const last = chapters.length - 1;
const clamp = (v: number) => Math.min(1, Math.max(0, v));

export default function Tour() {
  const reel = useRef<HTMLElement>(null);
  const stage = useRef<HTMLDivElement>(null);
  const canvas = useRef<HTMLCanvasElement>(null);
  const tracking = useRef<HTMLDialogElement>(null);
  const [current, setCurrent] = useState(0);
  const [menu, setMenu] = useState(false);
  const [interactive, setInteractive] = useState(false);
  const chapter = chapters[current]!;

  function go(index: number) {
    const height = reel.current!.offsetHeight - stage.current!.offsetHeight;
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    window.scrollTo({ top: (height * index) / last, behavior: reduced ? 'instant' : 'smooth' });
    setMenu(false);
  }

  useEffect(() => {
    const surface = stage.current!,
      sheet = reel.current!,
      screen = canvas.current!;
    const motion = window.matchMedia('(prefers-reduced-motion: reduce)');
    let studio: Studio | undefined;
    let loading = false,
      disposed = false,
      failed = false;
    let frame = 0,
      progress = 0,
      target = 0,
      angle = 0,
      goal = 0,
      previous = performance.now();
    let drag: { id: number; start: number; angle: number } | undefined;
    function fallback() {
      setInteractive(false);
      studio?.dispose();
      studio = undefined;
    }
    function lost() {
      failed = true;
      fallback();
    }
    async function loadStudio() {
      if (loading || studio || failed || motion.matches || !window.WebGL2RenderingContext) return;
      loading = true;
      try {
        const { createStudio } = await import('./studio');
        if (disposed || motion.matches) return;
        studio = createStudio(screen);
        studio.resize();
        angle = progress === 0 ? 0.26 : 0;
        studio.render(progress, angle);
        schedule();
        setInteractive(true);
      } catch {
        lost();
      } finally {
        loading = false;
      }
    }
    function tick(time: number) {
      const dt = Math.min(90, Math.max(1, time - previous));
      previous = time;
      const smooth = 1 - Math.exp(-dt / 64);
      progress += (target - progress) * smooth;
      angle += (goal - angle) * (drag ? smooth : 1 - Math.exp(-dt / 180));
      if (motion.matches || Math.abs(target - progress) < 0.001) progress = target;
      if (Math.abs(angle - goal) < 0.001) angle = goal;
      const p = motion.matches ? Math.round(progress) : progress;
      const page = Math.round(p);
      setCurrent(page);
      surface.style.setProperty(
        '--copy',
        String(1 - 0.57 * clamp((Math.abs(p - page) - 0.19) * 3.25))
      );
      surface.style.setProperty('--journey', String(p));
      if (studio) {
        try {
          studio.render(p, angle);
        } catch {
          lost();
        }
      }
      frame = target === progress && goal === angle ? 0 : requestAnimationFrame(tick);
    }
    function schedule() {
      if (!frame) frame = requestAnimationFrame(tick);
    }
    function scroll() {
      const next =
        last * clamp(window.scrollY / Math.max(1, sheet.offsetHeight - surface.offsetHeight));
      if (Math.abs(next - target) > 0.0001) {
        angle %= Math.PI * 2;
        if (Math.abs(angle) > Math.PI) angle -= Math.sign(angle) * Math.PI * 2;
        goal = 0;
      }
      target = next;
      schedule();
    }
    function resize() {
      if (motion.matches) fallback();
      else if (studio) studio.resize();
      else void loadStudio();
      scroll();
    }
    function down(e: PointerEvent) {
      if (!e.isPrimary || e.button !== 0 || !studio) return;
      screen.setPointerCapture(e.pointerId);
      drag = { id: e.pointerId, start: e.clientX, angle };
    }
    function move(e: PointerEvent) {
      if (!drag || drag.id !== e.pointerId) return;
      goal = drag.angle + ((e.clientX - drag.start) * Math.PI * 2) / screen.clientWidth;
      schedule();
    }
    function release() {
      drag = undefined;
    }
    function key(e: KeyboardEvent) {
      if (!['ArrowRight', 'ArrowLeft', 'Home'].includes(e.key)) return;
      e.preventDefault();
      goal = e.key === 'Home' ? 0 : goal + ((e.key === 'ArrowLeft' ? -1 : 1) * Math.PI) / 8;
      schedule();
    }
    window.addEventListener('scroll', scroll, { passive: true });
    window.addEventListener('resize', resize);
    screen.addEventListener('webglcontextlost', lost);
    screen.addEventListener('pointerdown', down);
    screen.addEventListener('pointermove', move);
    screen.addEventListener('lostpointercapture', release);
    screen.addEventListener('keydown', key);
    motion.addEventListener('change', resize);
    // Give the printed poster and the direct sign-in path priority over GPU setup.
    scroll();
    const warmup = window.setTimeout(resize, 450);
    return () => {
      window.clearTimeout(warmup);
      disposed = true;
      cancelAnimationFrame(frame);
      window.removeEventListener('scroll', scroll);
      window.removeEventListener('resize', resize);
      screen.removeEventListener('webglcontextlost', lost);
      screen.removeEventListener('pointerdown', down);
      screen.removeEventListener('pointermove', move);
      screen.removeEventListener('lostpointercapture', release);
      screen.removeEventListener('keydown', key);
      motion.removeEventListener('change', resize);
      studio?.dispose();
    };
  }, []);

  return (
    <main
      className="tour"
      ref={reel}
      onKeyDown={(e) => {
        if (e.key === 'Escape') setMenu(false);
      }}
    >
      <div
        className={'tour-stage' + (interactive ? ' with-studio' : '')}
        ref={stage}
        data-scene={current}
      >
        <header className="tour-header">
          <button className="tour-brand" onClick={() => go(0)} aria-label="FLOW home">
            <Wordmark />
          </button>
          <nav id="tour-links" className={menu ? 'open' : ''} aria-label="Product">
            <button onClick={() => go(1)}>Product tour</button>
            <button onClick={() => go(3)}>Driver app</button>
            <button
              onClick={() => {
                setMenu(false);
                tracking.current?.showModal();
              }}
            >
              <ScanLine size={18} /> Track shipment
            </button>
          </nav>
          <a className="tour-login" href="/login">
            Sign in <ArrowUpRight size={17} />
          </a>
          <button
            className="tour-menu"
            aria-label="Menu"
            aria-expanded={menu}
            aria-controls="tour-links"
            onClick={() => setMenu(!menu)}
          >
            {menu ? <X /> : <Menu />}
          </button>
        </header>
        <div className="tour-body">
          <div className="tour-words" aria-live="polite" aria-atomic="true">
            <div className="tour-intro">
              <p className="tour-label">
                <i />
                {chapter.label}
              </p>
              <h1>
                {chapter.title[0]}
                <br />
                {chapter.title[1]}
                <span>.</span>
              </h1>
            </div>
            <div className="tour-info">
              <p className="tour-summary">{chapter.body}</p>
              <div className="tour-actions">
                <a
                  href={chapter.href}
                  download={localApk && current === 3 ? 'FLOW-Online.apk' : undefined}
                  className="signal-button"
                >
                  {chapter.action}
                  <ArrowRight size={19} />
                </a>
                {current === 0 && (
                  <button onClick={() => go(1)}>
                    Explore FLOW <ArrowDown size={16} />
                  </button>
                )}
                {current === last && (
                  <a href="/demo">
                    Try demo <ArrowUpRight size={16} />
                  </a>
                )}
              </div>
            </div>
          </div>
          <div className="tour-object">
            {!interactive && (
              <img src={'/assets/' + chapter.image + '.webp'} fetchPriority="high" alt="" />
            )}
            <canvas
              ref={canvas}
              role="img"
              tabIndex={interactive ? 0 : -1}
              aria-label={
                chapter.name +
                ' model. Drag or use left and right arrows to rotate. Home resets the view.'
              }
              aria-hidden={!interactive}
            />
            {interactive && current === 2 && (
              <span className="tour-pin" aria-hidden="true">
                GPS &nbsp; B 9204 FLW
              </span>
            )}
            {interactive && current !== 2 && (
              <div className="tour-rotate">
                <Rotate3D size={19} /> Drag to rotate
              </div>
            )}
          </div>
        </div>
        <footer className="tour-footer">
          <nav className="tour-track" aria-label="Journey chapters">
            {chapters.map((step, i) => (
              <button
                key={step.name}
                aria-current={current === i ? 'step' : undefined}
                aria-label={step.name}
                onClick={() => go(i)}
              >
                <small>0{i + 1}</small>
                <span>{step.name}</span>
              </button>
            ))}
          </nav>
          <div className="tour-direction">
            <button
              aria-label="Previous chapter"
              onClick={() => go(current === 0 ? last : current - 1)}
            >
              <ChevronLeft />
            </button>
            <button aria-label="Next chapter" onClick={() => go((current + 1) % chapters.length)}>
              <ChevronRight />
            </button>
          </div>
          <a
            className="tour-ticket"
            href="/demo/track/4"
            aria-label="Track sample shipment FLW-2404"
          >
            <span>
              {chapter.caption}
              <b>{chapter.code}</b>
            </span>
            <i />
          </a>
        </footer>
      </div>
      <TrackingDialog dialog={tracking} />
    </main>
  );
}

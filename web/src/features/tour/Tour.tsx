import { ThemeToggle } from '../../components/common/ThemeToggle';
import { useDarkMode } from '../../lib/theme';
import { useEffect, useRef, useState } from 'react';
import {
  Play,
  Pause,
  Scan,
  ZoomOut,
  ArrowRight,
  ArrowUpRight,
  ChevronLeft,
  ChevronRight,
  Menu,
  RotateCcw,
  Rotate3D,
  ScanLine,
  X
} from 'lucide-react';
import { Wordmark } from '../../components/common/Wordmark';
import { TrackingDialog } from './TrackingDialog';
import { duration, filmAt, sweep } from './timeline';
import type { Studio } from './studio';
import './tour.css';

const localApk = import.meta.env.DEV && import.meta.env.VITE_FLOW_LOCAL_APK === '1';
const chapters = [
  {
    name: 'Overview',
    label: 'Fleet operations platform',
    title: ['Freight', 'in motion'],
    body: 'Assign deliveries, track vehicles and collect proof of delivery. Drivers can log trips even when they lose signal.',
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
      : 'https://github.com/aldxynnn/FLOW/releases/latest/download/FLOW-Android.apk',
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
  const [available, setAvailable] = useState(() => Boolean(window.WebGL2RenderingContext));
  const night = useDarkMode();
  const initialNight = useRef(night);
  const [playing, setPlaying] = useState(false);
  const [cab, setCab] = useState(false);
  const controls = useRef<{
    light: (value: boolean) => void;
    reset: () => void;
    inspect: () => void;
    play: () => void;
    stop: () => void;
  } | null>(null);
  const chapter = chapters[current]!;

  function go(index: number) {
    controls.current?.stop();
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
    let pending: 'play' | 'inspect' | undefined;
    let studio: Studio | undefined;
    let loading = false,
      disposed = false,
      failed = false;
    let frame = 0,
      progress = 0,
      target = 0,
      angle = 0,
      goal = 0,
      dark = Number(initialNight.current),
      lighting = dark,
      previous = performance.now();
    let close = 0,
      zoomGoal = 0,
      wipeTime = 2,
      mileage = 0;
    let running = false,
      elapsed = 0;
    const range = () => Math.max(1, sheet.offsetHeight - surface.offsetHeight);
    function pause() {
      running = false;
      setPlaying(false);
    }
    function manual() {
      pending = undefined;
      pause();
      elapsed = 0;
      zoomGoal = 0;
      setCab(false);
      wipeTime = 2;
      mileage = 0;
      schedule();
    }
    let drag: { id: number; start: number; angle: number } | undefined;
    function fallback() {
      pause();
      elapsed = close = zoomGoal = mileage = 0;
      setCab(false);
      setInteractive(false);
      studio?.dispose();
      studio = undefined;
    }
    function lost() {
      failed = true;
      setAvailable(false);
      fallback();
    }
    async function loadStudio() {
      if (loading || studio || failed || disposed || !window.WebGL2RenderingContext) return;
      loading = true;
      try {
        const { createStudio } = await import('./studio');
        if (disposed || failed) return;
        studio = createStudio(screen);
        studio.resize();
        if (pending) controls.current?.[pending]();
        pending = undefined;
        schedule();
      } catch {
        lost();
      } finally {
        loading = false;
      }
    }
    let firstFrame = true;
    function tick(time: number) {
      const delta = Math.max(1, time - previous);
      const dt = Math.min(190, delta);
      previous = time;
      const smooth = 1 - Math.exp(-dt / 64);
      wipeTime += dt / 1000;
      let wipe = elapsed > 0 ? filmAt(elapsed).wipe : sweep(wipeTime);
      if (running) {
        elapsed = Math.min(duration, elapsed + delta / 1000);
        const shot = filmAt(elapsed);
        progress = target = shot.progress;
        goal = angle = shot.angle;
        close = zoomGoal = shot.close;
        mileage = shot.mileage;
        wipe = shot.wipe;
        const y = (progress * range()) / last;
        if (Math.abs(window.scrollY - y) > 0.5) window.scrollTo({ top: y, behavior: 'instant' });
        if (elapsed === duration) {
          pause();
          elapsed = 0;
        }
      } else {
        close += (zoomGoal - close) * (1 - Math.exp(-dt / 235));
        if (Math.abs(zoomGoal - close) < 0.001) close = zoomGoal;
      }
      surface.style.setProperty('--detail', String(close));
      progress += (target - progress) * smooth;
      dark += (lighting - dark) * (1 - Math.exp(-dt / 135));
      if (Math.abs(dark - lighting) < 0.002) dark = lighting;
      angle += (goal - angle) * (drag ? smooth : 1 - Math.exp(-dt / 180));
      if (motion.matches || Math.abs(target - progress) < 0.001) progress = target;
      if (Math.abs(angle - goal) < 0.001) angle = goal;
      const p = progress;
      const page = Math.round(p);
      setCurrent(page);
      surface.style.setProperty(
        '--copy',
        String(1 - 0.57 * clamp((Math.abs(p - page) - 0.19) * 3.25))
      );
      surface.style.setProperty('--journey', String(p));
      // Give immediate scroll feedback while WebGL loads or if it is unavailable.
      if (!studio) surface.style.setProperty('--poster-offset', (page - p) * 12 + '%');
      const moving =
        running ||
        wipeTime < 1.45 ||
        close !== zoomGoal ||
        target !== progress ||
        goal !== angle ||
        dark !== lighting;
      if (studio) {
        try {
          studio.render(p, angle, dark, moving, close, mileage, wipe);
          if (firstFrame) {
            firstFrame = false;
            setInteractive(true);
          }
        } catch {
          lost();
        }
      }
      frame = moving ? requestAnimationFrame(tick) : 0;
    }
    function schedule() {
      if (!frame) {
        previous = performance.now();
        frame = requestAnimationFrame(tick);
      }
    }
    function scroll() {
      const next = last * clamp(window.scrollY / range());
      if (Math.abs(next - target) < 0.002 && (running || elapsed > 0)) return;
      if (Math.abs(next - target) > 0.0001) {
        manual();
        angle %= Math.PI * 2;
        if (Math.abs(angle) > Math.PI) angle -= Math.sign(angle) * Math.PI * 2;
        goal = 0;
      }
      if (next > 0 && !studio && !loading && !failed) void loadStudio();
      target = next;
      schedule();
    }
    function resize() {
      studio?.resize();
      if (running || elapsed > 0) {
        window.scrollTo({ top: (target * range()) / last, behavior: 'instant' });
        schedule();
      } else scroll();
    }
    function down(e: PointerEvent) {
      if (!e.isPrimary || e.button !== 0 || failed) return;
      void loadStudio();
      if (running || elapsed > 0) {
        manual();
        zoomGoal = close > 0.5 ? 1 : 0;
        setCab(zoomGoal === 1);
      }
      screen.setPointerCapture(e.pointerId);
      drag = { id: e.pointerId, start: e.clientX, angle };
    }
    function move(e: PointerEvent) {
      if (!drag || drag.id !== e.pointerId) return;
      const dx = (e.clientX - drag.start) / screen.clientWidth;
      goal = zoomGoal
        ? Math.max(-1.2, Math.min(1.2, drag.angle + dx * 2.6))
        : drag.angle + dx * Math.PI * 2;
      schedule();
    }
    function release() {
      drag = undefined;
    }
    function key(e: KeyboardEvent) {
      if (!['ArrowRight', 'ArrowLeft', 'Home'].includes(e.key)) return;
      e.preventDefault();
      void loadStudio();
      if (running || elapsed > 0) manual();
      goal = e.key === 'Home' ? 0 : goal + ((e.key === 'ArrowLeft' ? -1 : 1) * Math.PI) / 8;
      if (zoomGoal) goal = Math.max(-1.2, Math.min(1.2, goal));
      schedule();
    }
    function interrupt() {
      if (running || elapsed > 0) manual();
    }
    function hide() {
      if (document.hidden && running) {
        pause();
        setCab(close > 0.5);
      }
    }
    controls.current = {
      stop: manual,
      play() {
        if (!studio) {
          pending = 'play';
          void loadStudio();
          return;
        }
        if (running) {
          pause();
          setCab(close > 0.5);
          return;
        }
        if (elapsed === 0) {
          wipeTime = 2;
          window.scrollTo({ top: 0, behavior: 'instant' });
          target = progress = 0;
        }
        setCab(false);
        running = true;
        setPlaying(true);
        schedule();
      },
      inspect() {
        if (!studio) {
          pending = 'inspect';
          void loadStudio();
          return;
        }
        const enter = zoomGoal < 0.5;
        manual();
        if (target > 0.001) {
          window.scrollTo({ top: 0, behavior: 'instant' });
          target = progress = 0;
        }
        zoomGoal = Number(enter);
        setCab(enter);
        goal = 0;
        if (enter) wipeTime = -0.55;
        schedule();
      },
      light(value) {
        if (lighting !== Number(value)) void loadStudio();
        lighting = Number(value);
        schedule();
      },
      reset() {
        manual();
        angle = Math.atan2(Math.sin(angle), Math.cos(angle));
        goal = 0;
        schedule();
      }
    };
    document.addEventListener('visibilitychange', hide);
    window.addEventListener('wheel', interrupt, { passive: true });
    window.addEventListener('scroll', scroll, { passive: true });
    window.addEventListener('resize', resize);
    screen.addEventListener('webglcontextlost', lost);
    screen.addEventListener('pointerdown', down);
    screen.addEventListener('pointermove', move);
    screen.addEventListener('lostpointercapture', release);
    screen.addEventListener('keydown', key);
    motion.addEventListener('change', resize);
    // Keep the full-size poster until the first user interaction needs WebGL.
    screen.addEventListener('pointermove', loadStudio, { once: true });
    screen.addEventListener('focus', loadStudio);
    if (initialNight.current) void loadStudio();
    scroll();
    return () => {
      screen.removeEventListener('pointermove', loadStudio);
      screen.removeEventListener('focus', loadStudio);
      disposed = true;
      controls.current = null;
      cancelAnimationFrame(frame);
      document.removeEventListener('visibilitychange', hide);
      window.removeEventListener('wheel', interrupt);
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

  useEffect(() => {
    controls.current?.light(night);
  }, [night]);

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
        data-night={night}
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
                controls.current?.stop();
                tracking.current?.showModal();
              }}
            >
              <ScanLine size={18} /> Track shipment
            </button>
          </nav>
          <div className="tour-tools">
            <ThemeToggle className="tour-light" />
            <a className="tour-login" href="/login">
              Sign in <ArrowUpRight size={17} />
            </a>
          </div>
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
                {available && (
                  <button className="film-control" onClick={() => controls.current?.play()}>
                    {playing ? (
                      <Pause size={15} fill="currentColor" />
                    ) : (
                      <Play size={15} fill="currentColor" />
                    )}
                    {playing ? 'Pause tour' : 'Play tour'}
                  </button>
                )}
                {!available && current === 0 && (
                  <button onClick={() => go(1)}>
                    Explore FLOW <ArrowRight size={16} />
                  </button>
                )}
                {current === last && !available && (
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
              tabIndex={available ? 0 : -1}
              aria-label={
                chapter.name +
                ' model. Drag or use left and right arrows to rotate. Home resets the view.'
              }
              aria-hidden={!available}
            />
            {interactive && current === 2 && (
              <span className="tour-pin" aria-hidden="true">
                GPS &nbsp; B 9204 FLW
              </span>
            )}
            {available && (
              <div className="tour-rotate">
                <span>
                  <Rotate3D size={19} /> Drag to rotate
                </span>
                {current === 0 && !playing && (
                  <button
                    className="cab-control"
                    aria-pressed={cab}
                    onClick={() => controls.current?.inspect()}
                  >
                    {cab ? <ZoomOut size={16} /> : <Scan size={16} />}
                    {cab ? 'Full truck' : 'Cab view'}
                  </button>
                )}
                <button
                  aria-label="Reset view"
                  title="Reset view"
                  onClick={() => controls.current?.reset()}
                >
                  <RotateCcw size={15} />
                </button>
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

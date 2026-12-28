// Time in seconds, chapter, camera azimuth offset, cab push-in.
// Stops give the viewer time to read before the next operation begins.
const shots = [
  [0, 0, 0, 0],
  [1.7, 0, -0.31, 0.24],
  [3.5, 0, -0.43, 1],
  [6.2, 0, 0.24, 1],
  [8.2, 0, 0.12, 0],
  [10.9, 1, -0.12, 0],
  [12.2, 1, 0.03, 0],
  [14.8, 1.68, -0.42, 0],
  [17.8, 2, -0.12, 0],
  [20.4, 2.22, 0.23, 0],
  [23.2, 3, 0.09, 0],
  [24.7, 3, -0.03, 0],
  [28.6, 4, -0.11, 0],
  [30, 4, 0, 0]
] as const;

export const duration = shots[shots.length - 1]![0];

export function filmAt(seconds: number) {
  const t = Math.min(duration, Math.max(0, seconds));
  let index = 1;
  while (shots[index]![0] < t) index++;
  const a = shots[index - 1]!,
    b = shots[index]!;
  const u = (t - a[0]) / (b[0] - a[0]);
  const smooth = u * u * (3 - 2 * u);
  const blend = (i: 1 | 2 | 3) => a[i] + (b[i] - a[i]) * smooth;
  const run = Math.min(1, Math.max(0, (t - 14) / 7));
  return {
    progress: blend(1),
    angle: blend(2),
    close: blend(3),
    mileage: 43 * run * run * (3 - 2 * run),
    wipe: sweep(t - 3.8)
  };
}

export function sweep(seconds: number) {
  const f = Math.max(0, Math.min(1, seconds / 1.45));
  return 0.5 - 0.5 * Math.cos(2 * Math.PI * f);
}

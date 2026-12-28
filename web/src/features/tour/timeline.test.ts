import { describe, expect, it } from 'vitest';
import { duration, filmAt, sweep } from './timeline';

describe('shipment film', () => {
  it('visits all five chapters in order and resolves to the delivery', () => {
    const chapters = new Set<number>();
    let last = 0;
    for (let frame = 0; frame <= duration * 60; frame++) {
      const { progress, close, mileage } = filmAt(frame / 60);
      if (progress < last || close < 0 || close > 1 || mileage < 0)
        throw Error('Invalid shot at frame ' + frame);
      chapters.add(Math.round(progress));
      last = progress;
    }
    expect([...chapters]).toEqual([0, 1, 2, 3, 4]);
    expect(filmAt(duration)).toMatchObject({ progress: 4, close: 0, angle: 0 });
  });
  it('parks the wipers before and after the close-up', () => {
    expect(sweep(-1)).toBe(0);
    expect(sweep(0.725)).toBe(1);
    expect(filmAt(5.5)).toMatchObject({ wipe: 0, close: 1 });
    expect(filmAt(8.2).close).toBe(0);
  });
});

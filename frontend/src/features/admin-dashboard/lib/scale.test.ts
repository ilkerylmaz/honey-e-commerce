import { describe, expect, it } from 'vitest';
import { axisTicks } from './scale';

describe('axisTicks', () => {
  it.each([
    [1, [0, 1]],
    [10, [0, 5, 10]],
    [767, [0, 200, 400, 600, 800]],
    [1000, [0, 250, 500, 750, 1000]],
    [1001, [0, 500, 1000, 1500]],
    [43_210, [0, 20_000, 40_000, 60_000]],
  ])('goes in round steps just past %s', (max, ticks) => {
    expect(axisTicks(max)).toEqual(ticks);
  });

  it('has only the baseline without a value', () => {
    expect(axisTicks(0)).toEqual([0]);
  });
});

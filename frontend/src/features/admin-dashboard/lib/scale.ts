/**
 * The steps of a chart's value axis, from 0 up to the first one that is not below `max`. Whole
 * numbers, because the axis shows no decimals.
 */
export function axisTicks(max: number): number[] {
  if (!(max > 0)) {
    return [0];
  }
  const rough = max / 4;
  const power = 10 ** Math.floor(Math.log10(rough));
  const step =
    [1, 2, 2.5, 5, 10, 20]
      .map((factor) => factor * power)
      .find((size) => size >= rough && Number.isInteger(size)) ?? 1;
  const count = Math.ceil(max / step);
  return Array.from({ length: count + 1 }, (_, index) => index * step);
}

// Where people sit round the table. The order is the room's; which chair is at
// the bottom is each one's own: everybody sees the table from where they are.

/** degrees clockwise from the top, for the i-th of n, with `own` at the bottom */
export const angleOf = (i: number, own: number, n: number) => (180 + ((i - own) * 360) / n + 720) % 360;

/** the chair nearest to a direction (degrees clockwise from the top) */
export function chairAt(angle: number, own: number, n: number): number {
  const steps = Math.round((angle - 180) / (360 / n));
  return (((own + steps) % n) + n) % n;
}

/** one person moved to another chair, the ones between shifting over */
export function moved<T>(seats: T[], from: number, to: number): T[] {
  const next = [...seats];
  next.splice(to, 0, ...next.splice(from, 1));
  return next;
}

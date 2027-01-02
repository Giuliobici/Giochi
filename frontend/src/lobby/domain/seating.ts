// Where people sit round the table. The order is the room's; which chair is at
// the bottom is each one's own: everybody sees the table from where they are.

/** degrees clockwise from the top, for the i-th of n, with `own` at the bottom */
export const angleOf = (i: number, own: number, n: number) => (180 + ((i - own) * 360) / n + 720) % 360;

/** letting somebody go: on a person, the two swap; in a gap, they squeeze in after `after` */
export type Drop = { kind: "swap"; with: number } | { kind: "between"; after: number };

/** how much of the way to the next chair still counts as being ON a person */
const ON = 0.3;

/** what letting go in a direction (degrees clockwise from the top) would do, if anything */
export function dropAt(angle: number, from: number, own: number, n: number): Drop | null {
  const at = (((own + (angle - 180) / (360 / n)) % n) + n) % n;
  const near = Math.round(at) % n;
  const away = Math.abs(at - Math.round(at));
  if (away <= ON) return near === from ? null : { kind: "swap", with: near };
  const after = Math.floor(at);
  // the gaps beside one's own chair are one's own chair
  return after === from || (after + 1) % n === from ? null : { kind: "between", after };
}

/**
 * The chairs after the drop. Nobody moves who does not have to: a swap is two
 * people, and squeezing in shifts only those on the shorter way there.
 */
export function dropped<T>(seats: T[], from: number, drop: Drop): T[] {
  const n = seats.length;
  const next = [...seats];
  if (drop.kind === "swap") {
    [next[from], next[drop.with]] = [next[drop.with], next[from]];
    return next;
  }
  const ahead = (drop.after - from + n) % n;
  const back = n - 1 - ahead;
  const [count, step] = ahead <= back ? [ahead, 1] : [back, -1];
  let hole = from;
  for (let i = 0; i < count; i++) {
    const neighbour = (hole + step + n) % n;
    next[hole] = seats[neighbour];
    hole = neighbour;
  }
  next[hole] = seats[from];
  return next;
}

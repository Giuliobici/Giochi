// Faces. A photo is cut to a small square on the phone it is taken with: the
// original never leaves it, and neither does what a camera writes inside
// (where, when). On one phone not even the square does.

import type { Seated } from "../domain/lobby";

const SIDE = 192;
const MINE = "chibeve-mia-foto";
const TABLE = "chibeve-foto-tavolo";

export async function squareOf(file: File): Promise<string> {
  const url = URL.createObjectURL(file);
  try {
    const image = new Image();
    image.src = url;
    await image.decode();
    const side = Math.min(image.naturalWidth, image.naturalHeight);
    const canvas = document.createElement("canvas");
    canvas.width = canvas.height = SIDE;
    const pen = canvas.getContext("2d")!;
    // what was transparent would come out black
    pen.fillStyle = "#fff";
    pen.fillRect(0, 0, SIDE, SIDE);
    // in a standing photo the face is above the middle
    pen.drawImage(image, (image.naturalWidth - side) / 2, (image.naturalHeight - side) * 0.35, side, side, 0, 0, SIDE, SIDE);
    return canvas.toDataURL("image/jpeg", 0.8);
  } catch {
    throw new Error("Questa foto non si apre. Provane un’altra.");
  } finally {
    URL.revokeObjectURL(url);
  }
}

/** what the `photo` command carries: nothing takes the photo away */
export const photoFields = (photo?: string) => (photo ? { image: photo.slice(photo.indexOf(",") + 1) } : {});

function read(key: string) {
  try {
    return localStorage.getItem(key) ?? undefined;
  } catch {
    return undefined;
  }
}

function keep(key: string, value?: string) {
  try {
    if (value) localStorage.setItem(key, value);
    else localStorage.removeItem(key);
  } catch {
    // no storage here: it has to be picked again next time
  }
}

/** one's own, for the next room */
export const myPhoto = () => read(MINE);
export const keepMyPhoto = (photo?: string) => keep(MINE, photo);

/** the faces round one phone, by name; only the last table is remembered */
export function keepTablePhotos(code: string, people: Seated[]) {
  const photos = Object.fromEntries(people.flatMap(({ name, photo }) => (photo ? [[name.toLowerCase(), photo]] : [])));
  keep(TABLE, Object.keys(photos).length ? JSON.stringify({ code, photos }) : undefined);
}

export function withTablePhotos<T extends Seated>(code: string, people: T[]): T[] {
  try {
    const kept = JSON.parse(read(TABLE) ?? "null") as { code: string; photos: Record<string, string> } | null;
    return kept?.code === code ? people.map((one) => ({ ...one, photo: kept.photos[one.name.toLowerCase()] })) : people;
  } catch {
    return people;
  }
}

import {
  Bomb, Cake, Drama, GalleryVerticalEnd, Headphones, MessagesSquare, Ruler, Shuffle, Sparkles, Speech, VenetianMask, Vote, type LucideIcon,
} from "lucide-react";

const ICONS: Record<string, LucideIcon> = {
  classico: GalleryVerticalEnd,
  stima: Ruler,
  bomba: Bomb,
  impostore: VenetianMask,
  bugiardo: MessagesSquare,
  storia: Speech,
  bluff: Drama,
  eta: Cake,
  copione: Shuffle,
  propenso: Vote,
  musica: Headphones,
};

export function ModeIcon({ id }: { id: string }) {
  const Icon = ICONS[id] ?? Sparkles;
  return <Icon aria-hidden />;
}

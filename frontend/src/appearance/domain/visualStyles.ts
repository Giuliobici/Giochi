export interface VisualStyle {
  /** `data-style` on <html>; "festa" is the app's own, and is no attribute at all */
  id: string;
  /** which shelf of the Aspetto page it is on (STYLE_GROUPS) */
  group: StyleGroup;
  name: string;
  note: string;
  /** Google Fonts families (css2 syntax), when the style brings its own type */
  fonts?: string;
}

/** The shelves of the Aspetto page, in the order they are shown: by what a style IS, not by when it was added. */
export const STYLE_GROUPS = [
  { id: "bold", name: "Di casa", note: "L'aspetto con cui è nata l'app." },
  { id: "classic", name: "Classici", note: "Sobri e ordinati: cambiano caratteri, angoli e spazi, non il modo di leggere l'app." },
] as const;

export type StyleGroup = (typeof STYLE_GROUPS)[number]["id"];

export const STYLES: VisualStyle[] = [
  { id: "festa", group: "bold", name: "Festa", note: "L'aspetto di Chi beve?: giallo, contorni spessi e bottoni da schiacciare." },
  { id: "chess", group: "classic", name: "Chess", note: "Inchiostro petrolio su fondo freddo, giallo per dove sei.", fonts: "Figtree:wght@400;500;600;700&family=Gabarito:wght@600;700;800" },
  { id: "segnaletica", group: "classic", name: "Segnaletica", note: "Il verde dei cartelli autostradali e il giallo delle strisce.", fonts: "Barlow:wght@400;500;600;700&family=Barlow+Condensed:wght@600;700" },
  { id: "saas", group: "classic", name: "Moderno", note: "Pulito e neutro: bordi sottili, ombre leggere, niente di troppo.", fonts: "Inter:wght@400;500;600;700" },
  { id: "apple", group: "classic", name: "Cupertino", note: "Minimalismo curato: angoli morbidi, tanto spazio, barra traslucida." },
  { id: "linear", group: "classic", name: "Compatto", note: "Denso e preciso: più righe sullo schermo, grigi neutri, bordi fini.", fonts: "Inter:wght@400;500;600;700" },
  { id: "material", group: "classic", name: "Material", note: "Superfici a livelli, bottoni a pillola, elevazione coerente.", fonts: "Roboto:wght@400;500;700" },
  { id: "editorial", group: "classic", name: "Editoriale", note: "Toni caldi, titoli con le grazie, molta aria: una rivista di pregio.", fonts: "Playfair+Display:ital,wght@0,500;0,700;1,500&family=Source+Sans+3:wght@400;600" },
];

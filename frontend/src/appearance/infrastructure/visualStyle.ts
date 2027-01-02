// The visual style: how the app is SHAPED (type, corners, borders, depth,
// motion), independent of the theme, which is only light or dark — see
// appearance/infrastructure/theme.ts and the looks in appearance/styles/looks/.
//
// Like the theme it is a per-device choice kept in the browser, and like the
// theme it is applied by the inline script in every page's <head> before
// anything is drawn. A style's typefaces are fetched only when it is chosen:
// their stylesheet's address is remembered next to the style, so that script
// can ask for it on the way in without knowing this list.

import { type VisualStyle, STYLES } from "../domain/visualStyles";

const KEY = "chibeve-stile";

const FONTS_KEY = "chibeve-stile-font";

const LINK_ID = "style-fonts";

const DEFAULT = "festa";

const fontsUrl = (style: VisualStyle) =>
  style.fonts ? `https://fonts.googleapis.com/css2?family=${style.fonts}&display=swap` : null;

export function currentStyle(): string {
  try {
    const stored = localStorage.getItem(KEY);
    return STYLES.some((style) => style.id === stored) ? (stored as string) : DEFAULT;
  } catch {
    return DEFAULT;
  }
}

/**
 * A device may hold a style that is no longer there, and the script in the
 * <head> has already put it on: back to the app's own.
 */
export function leaveUnknownStyle() {
  const on = document.documentElement.getAttribute("data-style");
  if (on !== null && !STYLES.some((style) => style.id === on)) applyStyle(DEFAULT);
}

/** every style's typefaces at once: the Aspetto page shows them all side by side */
export function loadAllFonts() {
  const families = [...new Set(STYLES.flatMap((style) => (style.fonts ? style.fonts.split("&family=") : [])))];
  link("style-fonts-all", `https://fonts.googleapis.com/css2?family=${families.join("&family=")}&display=swap`);
}

export function applyStyle(id: string) {
  const style = STYLES.find((candidate) => candidate.id === id) ?? STYLES[0];
  const url = fontsUrl(style);
  try {
    if (style.id === DEFAULT) localStorage.removeItem(KEY);
    else localStorage.setItem(KEY, style.id);
    if (url) localStorage.setItem(FONTS_KEY, url);
    else localStorage.removeItem(FONTS_KEY);
  } catch {
    /* storage unavailable: it still applies to this page */
  }
  if (style.id === DEFAULT) document.documentElement.removeAttribute("data-style");
  else document.documentElement.setAttribute("data-style", style.id);
  if (url) link(LINK_ID, url);
  else document.getElementById(LINK_ID)?.remove();
}

function link(id: string, href: string) {
  let element = document.getElementById(id) as HTMLLinkElement | null;
  if (!element) {
    element = document.createElement("link");
    element.id = id;
    element.rel = "stylesheet";
    document.head.appendChild(element);
  }
  if (element.href !== href) element.href = href;
}

// Light, dark, or whatever the phone says (the default). A per-device choice,
// kept in the browser: it is how this screen looks, not a fact about the
// account — the same person may want dark on the phone and light on the PC.
//
// The choice is applied by an inline script in the <head> of every page,
// before anything is drawn (see the .html files), so a dark page never
// flashes white on the way in. This module is what the menu uses to change it.

export type Theme = "light" | "dark" | "auto";

const KEY = "chibeve-tema";

export function currentTheme(): Theme {
  try {
    const stored = localStorage.getItem(KEY);
    return stored === "light" || stored === "dark" ? stored : "auto";
  } catch {
    return "auto";
  }
}

export function applyTheme(theme: Theme) {
  try {
    if (theme === "auto") localStorage.removeItem(KEY);
    else localStorage.setItem(KEY, theme);
  } catch {
    /* storage unavailable: it still applies to this page */
  }
  if (theme === "auto") document.documentElement.removeAttribute("data-theme");
  else document.documentElement.setAttribute("data-theme", theme);
}

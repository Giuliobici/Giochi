import modes from "./modes.json";

/** a game one can play: its words are here, its rules on the server */
export interface Mode {
  id: string;
  title: string;
  subtitle: string;
  rules: string;
}

export const MODES: Mode[] = modes;

export const modeOf = (id?: string) => MODES.find((mode) => mode.id === id);

// What every page does first: the top bar, and the page under it.

import { StrictMode, type ReactNode } from "react";
import { createRoot } from "react-dom/client";
import { leaveUnknownStyle } from "../appearance/infrastructure/visualStyle";
import { Nav } from "./ui/Nav";

leaveUnknownStyle();

export function mount(page: ReactNode) {
  createRoot(document.getElementById("root")!).render(
    <StrictMode>
      <Nav />
      {page}
    </StrictMode>
  );
}

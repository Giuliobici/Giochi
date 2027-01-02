import { Monitor, Moon, Sun, type LucideIcon } from "lucide-react";
import { useState } from "react";
import { applyTheme, currentTheme, type Theme } from "../infrastructure/theme";

const CHOICES: { theme: Theme; label: string; icon: LucideIcon }[] = [
  { theme: "light", label: "Chiaro", icon: Sun },
  { theme: "dark", label: "Scuro", icon: Moon },
  { theme: "auto", label: "Automatico", icon: Monitor },
];

/** Light, dark, or the phone's own setting: one tap, applied at once. */
export function ThemePicker({ label = true }: { label?: boolean }) {
  const [theme, setTheme] = useState<Theme>(currentTheme);
  return (
    <div className="theme-picker">
      {label ? <div className="muted small">Tema</div> : null}
      <div className="tabs" role="radiogroup" aria-label="Tema">
        {CHOICES.map(({ theme: value, label, icon: Icon }) => (
          <button
            key={value}
            type="button"
            role="radio"
            aria-checked={theme === value}
            aria-selected={theme === value}
            onClick={() => {
              applyTheme(value);
              setTheme(value);
            }}
          >
            <Icon aria-hidden />
            {label}
          </button>
        ))}
      </div>
    </div>
  );
}

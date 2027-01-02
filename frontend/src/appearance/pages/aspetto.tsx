import { Palette } from "lucide-react";
import { useEffect, useState } from "react";
import { ThemePicker } from "../ui/ThemePicker";
import { mount } from "../../app/mount";
import { applyStyle, currentStyle, loadAllFonts } from "../infrastructure/visualStyle";
import { STYLES, STYLE_GROUPS } from "../domain/visualStyles";
import { StyleCard } from "../ui/StyleCard";

/** a shelf with nothing on it is not shown, and a shelf alone needs no name */
const groups = STYLE_GROUPS.filter((group) => STYLES.some((style) => style.group === group.id));

/**
 * How the app looks on this device: two independent choices. The theme is
 * light or dark; the style is everything else — type, corners, borders, depth.
 * Every style works in every theme, and both are applied the moment they are
 * picked: the page itself is the first thing to change.
 */
function Appearance() {
  const [style, setStyle] = useState(currentStyle);
  // the cards show each style in its own typeface
  useEffect(loadAllFonts, []);

  const choose = (id: string) => {
    applyStyle(id);
    setStyle(id);
  };

  return (
    <div className="page">
      <h1 className="with-icon">
        <Palette aria-hidden />
        Aspetto
      </h1>
      <p className="muted">Vale per questo dispositivo: sul telefono e sul computer puoi scegliere diversamente.</p>

      <section className="appearance-section">
        <h2>Tema</h2>
        <p className="hint">Chiaro, scuro, o quello del dispositivo. Cambia solo i colori di fondo e del testo.</p>
        <ThemePicker label={false} />
      </section>

      <section className="appearance-section">
        <h2>Stile</h2>
        <p className="hint">Caratteri, forme, bordi e ombre di tutta l'app. Ogni stile funziona con ogni tema.</p>
        {/* one choice across all the shelves: the radiogroup is the whole list, each shelf a group in it */}
        <div role="radiogroup" aria-label="Stile">
          {groups.map((group) => (
            <div key={group.id} className="style-group" role="group" aria-label={group.name}>
              {groups.length > 1 ? (
                <div className="style-group-head">
                  <h3>{group.name}</h3>
                  <span className="small muted">{group.note}</span>
                </div>
              ) : null}
              <div className="style-grid">
                {STYLES.filter((candidate) => candidate.group === group.id).map((candidate) => (
                  <StyleCard key={candidate.id} style={candidate} selected={candidate.id === style} onChoose={choose} />
                ))}
              </div>
            </div>
          ))}
        </div>
      </section>
    </div>
  );
}

mount(<Appearance />);

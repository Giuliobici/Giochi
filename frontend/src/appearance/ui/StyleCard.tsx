import { Check } from "lucide-react";
import { type VisualStyle } from "../domain/visualStyles";

export function StyleCard({ style, selected, onChoose }: { style: VisualStyle; selected: boolean; onChoose: (id: string) => void }) {
  return (
    <button type="button" role="radio" aria-checked={selected} className="style-card" onClick={() => onChoose(style.id)}>
      {/* the style itself, small: data-style makes its tokens resolve in here (see the stylesheet) */}
      <span className="style-preview" data-style={style.id} aria-hidden>
        <span className="pv-bar">
          <i />
          Chi beve?
          <b />
        </span>
        <span className="pv-body">
          <span className="pv-card">
            <span className="pv-title">
              Bomba <small>3 giocatori</small>
            </span>
            <span className="pv-row">
              <span className="pv-button">Gioca</span>
              <span className="pv-input" />
              <span className="pv-chip" />
            </span>
          </span>
        </span>
      </span>
      <span className="style-card-name">
        {style.name}
        {selected ? (
          <span className="style-card-on">
            <Check aria-hidden />
            In uso
          </span>
        ) : null}
      </span>
      <span className="style-card-note">{style.note}</span>
    </button>
  );
}

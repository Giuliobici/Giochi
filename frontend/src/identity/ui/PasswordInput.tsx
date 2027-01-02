import { Eye, EyeOff } from "lucide-react";
import { useState, type InputHTMLAttributes } from "react";

/**
 * A password field with an eye to see what was typed: on a phone keyboard a
 * typo is easy and invisible. Still a plain <input name=…> underneath, so the
 * forms read it through FormData as before and password managers find it.
 */
export function PasswordInput(props: Omit<InputHTMLAttributes<HTMLInputElement>, "type">) {
  const [visible, setVisible] = useState(false);
  return (
    <div className="password-field">
      <input {...props} type={visible ? "text" : "password"} />
      <button
        type="button"
        className="icon-only"
        onClick={() => setVisible(!visible)}
        aria-label={visible ? "Nascondi password" : "Mostra password"}
        aria-pressed={visible}
        aria-controls={props.id}
        title={visible ? "Nascondi password" : "Mostra password"}
      >
        {visible ? <EyeOff aria-hidden size={18} /> : <Eye aria-hidden size={18} />}
      </button>
    </div>
  );
}

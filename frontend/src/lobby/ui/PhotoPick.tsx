import { Camera } from "lucide-react";
import { useState } from "react";
import { messageOf } from "../../shared/infrastructure/api";
import { squareOf } from "../infrastructure/photos";

// closing the phone's picker without choosing fires a `cancel` that would
// climb up to the dialog around it and close that too
const contain = (input: HTMLInputElement | null) => input?.addEventListener("cancel", (event) => event.stopPropagation());

/** A face, or the camera that waits for one: a tap opens the phone's own picker. */
export function PhotoPick({ label, photo, large, onPick }: { label: string; photo?: string; large?: boolean; onPick: (photo: string) => void }) {
  const [refusal, setRefusal] = useState("");
  return (
    <>
      <label className="photo-pick" data-large={large || undefined}>
        <input
          ref={contain}
          type="file"
          accept="image/*"
          aria-label={label}
          onChange={async (event) => {
            const input = event.target;
            const file = input.files?.[0];
            if (!file) return;
            setRefusal("");
            try {
              onPick(await squareOf(file));
            } catch (err) {
              setRefusal(messageOf(err));
            }
            // the same file again is a choice too
            input.value = "";
          }}
        />
        {photo ? <img src={photo} alt="" /> : <Camera aria-hidden />}
      </label>
      {refusal ? <span className="error" role="alert">{refusal}</span> : null}
    </>
  );
}

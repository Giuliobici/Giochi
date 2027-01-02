/** One of a few, all in sight. */
export function Choice<T extends string>({ label, value, options, onChange }: { label: string; value: T; options: readonly (readonly [T, string])[]; onChange: (value: T) => void }) {
  return (
    <div className="choice">
      <span>{label}</span>
      <div className="tabs" role="radiogroup" aria-label={label}>
        {options.map(([id, name]) => (
          <button key={id} type="button" role="radio" aria-checked={id === value} aria-selected={id === value} onClick={() => onChange(id)}>{name}</button>
        ))}
      </div>
    </div>
  );
}

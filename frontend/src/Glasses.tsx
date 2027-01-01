function Face({ x, y, light = false }: { x: number; y: number; light?: boolean }) {
  return (
    <g transform={`translate(${x} ${y})`} fill={light ? 'var(--glass-light)' : 'var(--glass-ink)'}>
      <circle cx="-13" r="5" />
      <circle cx="13" r="5" />
      <path d="M-10 11q10 12 20 0" fill="none" stroke={light ? 'var(--glass-light)' : 'var(--glass-ink)'} strokeWidth="5" strokeLinecap="round" />
    </g>
  )
}

export function Glasses() {
  return (
    <svg viewBox="0 0 400 210" role="img" aria-label="Quattro bicchieri che ridono">
      <ellipse cx="200" cy="196" rx="190" ry="12" fill="var(--glass-shadow)" />
      <g transform="rotate(-7 70 190)">
        <path d="M108 100h18q20 0 20 22v22q0 22-20 22h-18" fill="none" stroke="var(--glass-light)" strokeWidth="13" />
        <rect x="28" y="72" width="84" height="120" rx="13" fill="var(--glass-amber)" />
        <path d="M90 72h9q13 0 13 13v94q0 13-13 13h-9z" fill="var(--glass-amber-shade)" />
        <path d="M22 84q-6-24 18-26 8-20 31-12 22-14 34 8 20 4 12 30-10 12-22 2-8 18-22 2-16 14-26-2-14 10-25-2z" fill="var(--glass-light)" />
        <Face x={68} y={128} />
      </g>
      <path d="M148 62h96l-48 66z" fill="var(--glass-coral)" />
      <path d="M210 62h34l-48 66z" fill="var(--glass-coral-shade)" />
      <path d="M196 124v62M168 190h56" stroke="var(--glass-light)" strokeWidth="9" strokeLinecap="round" />
      <path d="M138 54h116" stroke="var(--glass-light)" strokeWidth="8" strokeLinecap="round" />
      <path d="M222 56l24-42" stroke="var(--glass-stick)" strokeWidth="5" />
      <circle cx="246" cy="16" r="12" fill="var(--glass-olive)" />
      <Face x={196} y={76} />
      <g transform="rotate(5 275 190)">
        <path d="M246 116h64l-8 76h-48z" fill="var(--glass-light)" />
        <path d="M249 138h58l-6 48h-46z" fill="var(--glass-purple)" />
        <path d="M292 138h15l-6 48h-12z" fill="var(--glass-purple-shade)" />
        <Face x={277} y={152} light />
      </g>
      <g transform="rotate(8 350 190)">
        <path d="M326 34h48q6 100-24 104-30-4-24-104z" fill="var(--glass-blue)" />
        <path d="M360 34h14q6 100-24 104 14-24 10-104z" fill="var(--glass-blue-shade)" />
        <path d="M350 138v48M328 190h44" stroke="var(--glass-light)" strokeWidth="8" strokeLinecap="round" />
        <g fill="var(--glass-light)">
          <circle cx="340" cy="52" r="4" />
          <circle cx="355" cy="62" r="3" />
          <circle cx="346" cy="116" r="3" />
        </g>
        <Face x={350} y={82} />
      </g>
    </svg>
  )
}

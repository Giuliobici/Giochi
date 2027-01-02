// Talking to the API: JSON in and out, and a refusal thrown with the sentence
// the server wrote for whoever is reading. A 401 is thrown like the others: a
// guest is somebody here, and a wrong password is a 401 too.

export class ApiError extends Error {
  status: number;
  /** the field of the form the refusal is about, when it is about one */
  field?: string;
  constructor(message: string, status: number, field?: string) {
    super(message);
    this.status = status;
    this.field = field;
  }
}

/** what to say when the server refuses without a sentence of its own */
function fallback(status: number): string {
  if (status === 401 || status === 403) return "Sessione non valida o scaduta. Ricarica la pagina e riprova.";
  if (status === 404) return "Non trovato, o scaduto.";
  if (status === 409) return "Nel frattempo è cambiato qualcosa. Riprova.";
  if (status === 413) return "Il testo è troppo lungo. Accorcialo e riprova.";
  if (status === 429) return "Troppi tentativi. Riprova tra 15 minuti.";
  return "Servizio non disponibile. Riprova tra poco.";
}

export async function call<T>(method: string, path: string, body?: unknown, headers: Record<string, string> = {}): Promise<T> {
  let res: Response;
  try {
    res = await fetch(path, {
      method,
      cache: "no-store",
      headers: body === undefined ? headers : { "Content-Type": "application/json", ...headers },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError("Connessione interrotta. Riprova tra poco.", 0);
  }
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw new ApiError(data.error || fallback(res.status), res.status, data.field);
  return data as T;
}

/** the sentence to put on the page, where the person is looking */
export function messageOf(err: unknown): string {
  return (err instanceof Error && err.message) || "Qualcosa è andato storto";
}

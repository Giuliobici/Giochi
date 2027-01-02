const CODE = /^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}$/;

export const isCode = (code: string) => CODE.test(code);

/** the room the address of this page names, or "" */
export function invitedCode(): string {
  const code = new URLSearchParams(location.search).get("lobby")?.toUpperCase() ?? "";
  return isCode(code) ? code : "";
}

/** the code and nothing else: an address is made to be handed around */
export const roomUrl = (code: string) => `${location.origin}/stanza.html?lobby=${code}`;

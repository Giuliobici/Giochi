// @vitest-environment jsdom
import { afterEach, expect, it } from "vitest";
import { invitedCode, roomUrl } from "./invite";
import type { LobbySnapshot } from "./lobby";
import { angleOf, chairAt, moved } from "./seating";
import { decodeEvent, decodeSnapshot, mergeSnapshot } from "./snapshot";

const snapshot: LobbySnapshot = {
  lobby: { code: "ABC234", status: "waiting", mode: "impostore", intensity: "medium", version: 3, hostPlayerId: "host" },
  players: [{ id: "host", name: "Host", ready: true, alcohol: false, host: true, self: true, online: true, csrfToken: "private" }],
};

afterEach(() => history.replaceState(null, "", "/"));

it("round trips a shareable code without copying credentials or other URL parameters", () => {
  history.replaceState(null, "", "/?secret=ignored#private");
  const url = new URL(roomUrl("ABC234"));
  expect(url.pathname + url.search + url.hash).toBe("/stanza.html?lobby=ABC234");
  history.replaceState(null, "", "/?lobby=abc234");
  expect(invitedCode()).toBe("ABC234");
  history.replaceState(null, "", "/?lobby=INVALID");
  expect(invitedCode()).toBe("");
});

it("validates versioned events and rejects malformed snapshots", () => {
  const event = { protocolVersion: 1, type: "snapshot", version: 3, data: snapshot };
  expect(decodeEvent(JSON.stringify(event), "ABC234")).toEqual(snapshot);
  for (const invalid of [{ ...event, version: 2 }, { ...event, protocolVersion: 2 }, { ...event, data: {} }]) {
    expect(() => decodeEvent(JSON.stringify(invalid), "ABC234")).toThrow();
  }
  expect(() => decodeEvent(JSON.stringify(event), "DEF234")).toThrow();
  expect(() => decodeSnapshot({ ...snapshot, players: [{ ...snapshot.players[0], self: false }] })).toThrow();
});

it("ignores stale responses, takes presence at the same version, and keeps identity on a heartbeat", () => {
  expect(mergeSnapshot(snapshot, { ...snapshot, lobby: { ...snapshot.lobby, version: 2 } })).toBe(snapshot);
  const offline = { ...snapshot, players: [{ ...snapshot.players[0], online: false }] };
  expect(mergeSnapshot(snapshot, offline)).toBe(offline);
  expect(mergeSnapshot(snapshot, structuredClone(snapshot))).toBe(snapshot);
});

it("puts everybody at the bottom of their own table, and finds every chair from its direction", () => {
  for (let n = 1; n <= 10; n++) {
    for (let own = 0; own < n; own++) {
      expect(angleOf(own, own, n)).toBe(180);
      for (let i = 0; i < n; i++) expect(chairAt(angleOf(i, own, n), own, n)).toBe(i);
    }
  }
});

it("moves one person and shifts the others over", () => {
  expect(moved(["a", "b", "c", "d"], 0, 2)).toEqual(["b", "c", "a", "d"]);
  expect(moved(["a", "b", "c", "d"], 3, 1)).toEqual(["a", "d", "b", "c"]);
});

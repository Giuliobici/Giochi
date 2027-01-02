// @vitest-environment jsdom
import { afterEach, expect, it } from "vitest";
import { invitedCode, roomUrl } from "./invite";
import type { LobbySnapshot } from "./lobby";
import { angleOf, dropAt, dropped } from "./seating";
import { openingSetup, refusalOf } from "./setup";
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

it("puts everybody at the bottom of their own table, and knows who a finger is on", () => {
  for (let n = 3; n <= 10; n++) {
    for (let own = 0; own < n; own++) {
      expect(angleOf(own, own, n)).toBe(180);
      for (let i = 1; i < n; i++) {
        expect(dropAt(angleOf(i, own, n), 0, own, n)).toEqual({ kind: "swap", with: i });
        // the gaps beside the one being moved are where they already are
        expect(dropAt(angleOf(i + 0.5, own, n), 0, own, n)).toEqual(i === n - 1 ? null : { kind: "between", after: i });
      }
      expect(dropAt(angleOf(0, own, n), 0, own, n)).toBeNull();
      expect(dropAt(angleOf(0.5, own, n), 0, own, n)).toBeNull();
    }
  }
});

it("swaps two and leaves the others, or squeezes in the short way round", () => {
  const table = ["a", "b", "c", "d", "e"];
  expect(dropped(table, 0, { kind: "swap", with: 2 })).toEqual(["c", "b", "a", "d", "e"]);
  expect(dropped(table, 0, { kind: "between", after: 1 })).toEqual(["b", "a", "c", "d", "e"]);
  // between d and e, from a: only e moves, not b, c and d
  expect(dropped(table, 0, { kind: "between", after: 3 })).toEqual(["e", "b", "c", "d", "a"]);
  for (let from = 0; from < 5; from++) for (let after = 0; after < 5; after++) {
    if (after === from || (after + 1) % 5 === from) continue;
    const next = dropped(table, from, { kind: "between", after });
    const at = next.indexOf(table[from]);
    expect([next[(at + 4) % 5], next[(at + 1) % 5]]).toEqual([table[after], table[(after + 1) % 5]]);
  }
});

it("opens the questions where the host left them, and trusts the room once it is on", () => {
  const kept = { step: "games" as const, place: "phone" as const, names: [{ id: "1", name: "Tina" }], games: ["stima"], intensity: "soft", random: true };
  expect(openingSetup(snapshot, null)).toMatchObject({ step: "place", place: undefined, games: [] });
  expect(openingSetup(snapshot, kept)).toBe(kept);
  const guests = [...snapshot.players, { ...snapshot.players[0], id: "guest", self: false }];
  expect(openingSetup({ ...snapshot, players: guests }, kept)).toMatchObject({ step: "people", place: "many" });
  const shared = { ...snapshot, lobby: { ...snapshot.lobby, shared: true, roundNumber: 2, rotation: "eta,stima" }, players: [...guests, { ...guests[1], id: "third" }] };
  expect(openingSetup(shared, kept)).toMatchObject({ step: "go", place: "phone", games: ["eta", "stima"] });
  expect(openingSetup({ ...shared, players: guests }, kept)).toMatchObject({ step: "people", place: "phone" });
  expect(refusalOf("tina", kept.names)).not.toBe("");
  expect(refusalOf("Luca", kept.names)).toBe("");
});

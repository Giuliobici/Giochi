// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";
import type { GameView, LobbySnapshot, Panel } from "../../lobby/domain/lobby";
import { Hand } from "./Hand";

const ID = "00000000-0000-4000-8000-000000000001";
const OTHER = "00000000-0000-4000-8000-000000000002";
const person = { ready: true, online: true, alcohol: false, self: false, host: false };
const panel: Panel = { prompt: "Capitali", hint: "Tocca a te!", options: { pass: "Passa a Elena" }, finished: false, lines: {}, penalties: [], token: "current" };
const base: LobbySnapshot = {
  lobby: { code: "ABC234", hostPlayerId: ID, mode: "bomba", status: "playing", version: 5, intensity: "medium", rotation: "bomba,eta", sips: 3, skip: { votes: 1, needed: 2, mine: false } },
  players: [{ ...person, id: ID, name: "Giulio", self: true, host: true }, { ...person, id: OTHER, name: "Elena" }],
};
const talk: GameView = { phase: "talk", role: "civilian", word: "Mare", starterId: OTHER, talkedCount: 0, hasTalked: false, votesCast: 0, hasVoted: false };

afterEach(cleanup);

function show(room: Partial<LobbySnapshot>) {
  const command = vi.fn(async () => true);
  render(<Hand room={{ ...base, ...room }} busy={false} command={command} />);
  return command;
}

it("passes in one tap using the current turn token", () => {
  const command = show({ panel });
  fireEvent.click(screen.getByText("Passa a Elena"));
  expect(command).toHaveBeenCalledWith("play", { value: "pass", token: "current" });
});

it("says what losing costs in glasses and in words, and how many want to skip", () => {
  show({ panel });
  expect(screen.getByText("3 sorsi")).toBeTruthy();
  expect(document.querySelectorAll(".sips svg")).toHaveLength(3);
  expect(screen.getByText("1/2 voti per saltare")).toBeTruthy();
});

it("names the next game and whoever pays", () => {
  show({ panel: { ...panel, finished: true, penalties: [OTHER], options: {} } });
  expect(screen.getByText("Guess the Age")).toBeTruthy();
  expect(screen.getByText(/un punto e 3 sorsi/)).toBeTruthy();
});

it("resolves finalists to names and votes with the new token", () => {
  const command = show({ panel: { ...panel, token: "runoff", options: { [OTHER]: `{${OTHER}}` } } });
  fireEvent.click(screen.getByRole("button", { name: "Elena" }));
  expect(command).toHaveBeenCalledWith("play", { value: OTHER, token: "runoff" });
});

it("plays Impostore aloud: nothing to write, and the word only behind its card", () => {
  const command = show({ game: talk });
  expect(screen.queryByText("Mare")).toBeNull();
  expect(document.querySelector("input")).toBeNull();
  fireEvent.click(screen.getByText("Solo per te"));
  expect(screen.getByText("Mare")).toBeTruthy();
  fireEvent.blur(window);
  expect(screen.queryByText("Mare")).toBeNull();
  fireEvent.click(screen.getByText(/si vota/));
  expect(command).toHaveBeenCalledWith("talked");
});

it("lets the others, never the impostor, say whether the word was guessed", () => {
  const command = show({ game: { ...talk, phase: "guess" } });
  fireEvent.click(screen.getByText(/l’ha detta/));
  expect(command).toHaveBeenCalledWith("judge", { correct: true });
  cleanup();
  show({ game: { ...talk, phase: "guess", role: "impostor", word: undefined } });
  expect(screen.queryByText(/l’ha detta/)).toBeNull();
});

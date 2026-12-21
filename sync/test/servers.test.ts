import { test } from "node:test";
import assert from "node:assert/strict";
import { candidate, MemoryServers, normalizeIp, publicList } from "../src/servers.ts";

const PNG = "data:image/png;base64," + Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0]).toString("base64");
const ok = { name: "CoralMC", ip: "Play.CoralMC.it:25565", versions: ["1.8.9", "9.9"], modes: ["bedwars", "hack"], logo: PNG, contact: "x" };

test("indirizzi: normalizzati, niente reti locali", () => {
	assert.equal(normalizeIp("Play.Example.NET:25565"), "play.example.net");
	assert.equal(normalizeIp("mc.example.net:25570"), "mc.example.net:25570");
	for (const bad of ["localhost", "192.168.1.2", "example", "a b.com", "x.com:99999", "srv.local"]) assert.equal(normalizeIp(bad), null, bad);
});

test("candidatura, approvazione, elenco pubblico senza contatti", () => {
	const s = new MemoryServers();
	assert.equal(candidate(s, ok, "a", 1000, "aa"), null);
	assert.equal(publicList(s).length, 0, "in attesa: non si vede");
	assert.equal(candidate(s, ok, "b", 1000, "bb"), "exists");
	s.setStatus("aa", "approved");
	const list = publicList(s) as any[];
	assert.equal(list.length, 1);
	assert.equal(list[0].ip, "play.coralmc.it");
	assert.deepEqual(list[0].versions, ["1.8.9"]);
	assert.deepEqual(list[0].modes, ["bedwars"]);
	assert.equal(list[0].contact, undefined);
});

test("rifiuta immagini false, campi mancanti e troppe richieste", () => {
	const s = new MemoryServers();
	assert.equal(candidate(s, { ...ok, logo: "data:image/png;base64,PHN2Zz4=" }, "a", 0, "1a"), "logo");
	assert.equal(candidate(s, { ...ok, versions: [] }, "a", 0, "1b"), "versions");
	assert.equal(candidate(s, { ...ok, name: "x" }, "a", 0, "1c"), "name");
	for (let i = 0; i < 3; i++) assert.equal(candidate(s, { ...ok, ip: `s${i}.example.net` }, "spam", 0, `c${i}`), null);
	assert.equal(candidate(s, { ...ok, ip: "s9.example.net" }, "spam", 0, "c9"), "too_many");
});

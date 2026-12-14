import { test } from "node:test";
import assert from "node:assert/strict";
import { Hub, newData, type Peer, type Verify } from "../src/protocol.ts";

const A = "a".repeat(32);
const B = "b".repeat(32);

/** Due o più client finti collegati allo stesso Hub, con un Mojang finto. */
function setup(accounts: Record<string, string> = { Alice: A, Bob: B }) {
	let clock = 1_000_000;
	const peers: (Peer & { got: any[]; closed?: string })[] = [];
	// Mojang conferma solo se il codice è quello mandato a quella connessione
	const joined = new Map<string, string>();
	const verify: Verify = async (m, challenge) => (joined.get(m.name as string) === challenge ? accounts[m.name as string] ?? null : null);
	const hub = new Hub(() => peers.filter((p) => !p.closed), verify, () => clock);
	let n = 0;
	const connect = () => {
		const p: Peer & { got: any[]; closed?: string } = {
			data: newData(clock, () => `code${n++}`),
			got: [],
			send: (m) => p.got.push(m),
			close: (_c, reason) => {
				p.closed = reason;
				hub.closed(p);
			},
			save: () => {},
		};
		peers.push(p);
		hub.opened(p);
		return p;
	};
	const login = async (name: string, client?: string) => {
		const p = connect();
		joined.set(name, p.got[0].code);
		await hub.message(p, JSON.stringify({ t: "auth", name, client }));
		return p;
	};
	const say = (p: Peer, m: object) => hub.message(p, JSON.stringify(m));
	return { hub, connect, login, say, tick: (ms: number) => (clock += ms) };
}

test("serve la conferma di Mojang per entrare", async () => {
	const s = setup();
	const p = s.connect();
	assert.equal(p.got[0].t, "challenge");
	await s.say(p, { t: "auth", name: "Alice" }); // nessun join fatto con Mojang
	assert.match(p.closed!, /Mojang/);
	const ok = await s.login("Alice");
	assert.deepEqual(ok.got.find((m) => m.t === "ready"), { t: "ready", uuid: A });
});

test("prima dell'accesso non si può fare niente", async () => {
	const s = setup();
	const p = s.connect();
	await s.say(p, { t: "look", cosmetics: ["santa_hat"] });
	assert.equal(p.closed, "prima l'accesso");
});

test("chi guarda vede i cosmetici, solo quelli veri e uno per punto", async () => {
	const s = setup();
	const alice = await s.login("Alice");
	const bob = await s.login("Bob");
	await s.say(bob, { t: "watch", add: [A] });
	await s.say(alice, { t: "look", cosmetics: ["santa_hat", "elf_hat", "inventato", 42] });
	assert.deepEqual(bob.got.at(-1), { t: "state", uuid: A, cosmetics: ["santa_hat"] });
});

test("guardare qualcuno già vestito manda subito il suo stato", async () => {
	const s = setup();
	const alice = await s.login("Alice");
	await s.say(alice, { t: "look", cosmetics: ["beanie"] });
	const bob = await s.login("Bob");
	await s.say(bob, { t: "watch", add: ["aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"] });
	assert.deepEqual(bob.got.at(-1), { t: "state", uuid: A, cosmetics: ["beanie"] });
});

test("chi non guarda non riceve niente", async () => {
	const s = setup();
	const alice = await s.login("Alice");
	const bob = await s.login("Bob");
	const before = bob.got.length;
	await s.say(alice, { t: "look", cosmetics: ["beanie"] });
	await s.say(alice, { t: "emote", id: "wave" });
	assert.equal(bob.got.length, before);
});

test("le emote arrivano a chi guarda, al massimo una ogni 2 secondi", async () => {
	const s = setup();
	const alice = await s.login("Alice");
	const bob = await s.login("Bob");
	await s.say(bob, { t: "watch", add: [A] });
	const emote = (await import("../src/catalog.json", { with: { type: "json" } })).default.emotes[0];
	await s.say(alice, { t: "emote", id: emote });
	assert.deepEqual(bob.got.at(-1), { t: "emote", uuid: A, id: emote });
	const n = bob.got.length;
	s.tick(500);
	await s.say(alice, { t: "emote", id: emote });
	await s.say(alice, { t: "emote", id: "non_esiste" });
	assert.equal(bob.got.length, n);
	s.tick(2000);
	await s.say(alice, { t: "emote", id: emote });
	assert.equal(bob.got.length, n + 1);
});

test("chi arriva durante un'emote la vede con il tempo già passato", async () => {
	const s = setup();
	const alice = await s.login("Alice");
	const emote = (await import("../src/catalog.json", { with: { type: "json" } })).default.emotes[0];
	await s.say(alice, { t: "emote", id: emote });
	s.tick(1200);
	const bob = await s.login("Bob");
	await s.say(bob, { t: "watch", add: [A] });
	assert.deepEqual(bob.got.at(-1), { t: "state", uuid: A, cosmetics: [], emote, since: 1200 });
	s.tick(5000);
	await s.say(bob, { t: "watch", remove: [A] });
	await s.say(bob, { t: "watch", add: [A] });
	assert.deepEqual(bob.got.at(-1), { t: "state", uuid: A, cosmetics: [] });
});

test("quando uno esce, chi lo guardava smette di vederne i cosmetici", async () => {
	const s = setup();
	const alice = await s.login("Alice");
	const bob = await s.login("Bob");
	await s.say(bob, { t: "watch", add: [A] });
	await s.say(alice, { t: "look", cosmetics: ["beanie"] });
	alice.close(1000, "uscito");
	assert.deepEqual(bob.got.at(-2), { t: "state", uuid: A, cosmetics: [] });
	assert.deepEqual(bob.got.at(-1), { t: "gone", uuid: A });
});

test("lo stesso account collegato due volte: resta solo l'ultima connessione", async () => {
	const s = setup();
	const first = await s.login("Alice");
	const second = await s.login("Alice");
	assert.match(first.closed!, /un'altra parte/);
	assert.equal(second.closed, undefined);
});

test("troppi messaggi chiudono la connessione", async () => {
	const s = setup();
	const alice = await s.login("Alice");
	for (let i = 0; i < 11; i++) await s.say(alice, { t: "watch", add: [] });
	assert.equal(alice.closed, "troppi messaggi");
});

test("si guardano al massimo 200 giocatori e non se stessi", async () => {
	const s = setup();
	const alice = await s.login("Alice");
	const many = Array.from({ length: 250 }, (_, i) => i.toString(16).padStart(32, "0"));
	await s.say(alice, { t: "watch", add: [A, ...many] });
	assert.equal(alice.data.watch.length, 200);
	assert.ok(!alice.data.watch.includes(A));
});

test("testo non valido o nomi strani vengono rifiutati", async () => {
	const s = setup();
	const p = s.connect();
	await s.hub.message(p, "{non json");
	assert.equal(p.closed, "messaggio non valido");
	const q = s.connect();
	await s.say(q, { t: "auth", name: "nome con spazi" });
	assert.equal(q.closed, "accesso non valido");
});

test("la chiave firmata da Mojang prova l'identità", async () => {
	const { keyVerify } = await import("../src/protocol.ts");
	const alg = (hash: string) => ({ name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash });
	const mojang = await crypto.subtle.generateKey(alg("SHA-1"), true, ["sign", "verify"]);
	const player = await crypto.subtle.generateKey(alg("SHA-256"), true, ["sign", "verify"]);
	const b64 = (b: ArrayBuffer | Uint8Array) => Buffer.from(b as ArrayBuffer).toString("base64");
	const der = new Uint8Array(await crypto.subtle.exportKey("spki", player.publicKey));
	const uuid = "0123456789abcdef0123456789abcdef";
	const expires = Date.now() + 60_000;
	const payload = new Uint8Array(24 + der.length);
	const v = new DataView(payload.buffer);
	v.setBigUint64(0, BigInt("0x" + uuid.slice(0, 16)));
	v.setBigUint64(8, BigInt("0x" + uuid.slice(16)));
	v.setBigInt64(16, BigInt(expires));
	payload.set(der, 24);
	const keySig = b64(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", mojang.privateKey, payload));
	const verify = keyVerify([b64(await crypto.subtle.exportKey("spki", mojang.publicKey))]);
	const sig = b64(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", player.privateKey, new TextEncoder().encode("abc")));
	const auth = { t: "auth", name: "Alice", uuid, key: b64(der), expires, keySig, sig };
	assert.equal(await verify(auth, "abc"), uuid);
	assert.equal(await verify(auth, "altro codice"), null);
	assert.equal(await verify({ ...auth, uuid: "f".repeat(32) }, "abc"), null);
	assert.equal(await verify({ ...auth, expires: Date.now() - 1 }, "abc"), null);
});

// ------------------------------------------------------------------ amici

const C = "c".repeat(32);

async function friends() {
	const s = setup({ Alice: A, Bob: B, Carl: C });
	const alice = await s.login("Alice");
	const bob = await s.login("Bob");
	await s.say(alice, { t: "friend_add", uuid: B, name: "Bob" });
	await s.say(bob, { t: "friend_accept", uuid: A });
	return { s, alice, bob };
}

const last = (p: { got: any[] }, t: string) => p.got.filter((m) => m.t === t).at(-1);

test("richiesta d'amicizia: si vede da tutti e due e diventa amicizia quando si accetta", async () => {
	const s = setup();
	const alice = await s.login("Alice");
	const bob = await s.login("Bob");
	assert.deepEqual(last(alice, "friends"), { t: "friends", friends: [] });
	await s.say(alice, { t: "friend_add", uuid: B, name: "Bob" });
	assert.deepEqual(last(alice, "friends").friends, [{ uuid: B, name: "Bob", status: "outgoing" }]);
	assert.deepEqual(last(bob, "friends").friends, [{ uuid: A, name: "Alice", status: "incoming" }]);
	await s.say(bob, { t: "friend_accept", uuid: A });
	assert.deepEqual(last(bob, "friends").friends, [{ uuid: A, name: "Alice", status: "friend", online: true, mc: undefined, where: "menu" }]);
	assert.equal(last(alice, "friends").friends[0].status, "friend");
});

test("solo gli amici vedono dove giochi; se lo nascondi si vede solo che sei in un server", async () => {
	const { s, alice, bob } = await friends();
	await s.say(bob, { t: "presence", mc: "1.21.11", where: "server", server: "Play.Example.net" });
	assert.deepEqual(last(alice, "friend"), { t: "friend", uuid: B, name: "Bob", status: "friend", online: true, mc: "1.21.11", where: "server", server: "play.example.net" });
	await s.say(bob, { t: "presence", mc: "1.21.11", where: "server" });
	assert.equal(last(alice, "friend").server, undefined);
	assert.equal(last(alice, "friend").where, "server");
	// chi ha solo mandato una richiesta non vede niente
	const carl = await s.login("Carl");
	await s.say(carl, { t: "friend_add", uuid: B });
	assert.deepEqual(last(carl, "friends").friends, [{ uuid: B, name: "Bob", status: "outgoing" }]);
});

test("quando un amico esce lo si vede offline; gioco e launcher dello stesso account restano insieme", async () => {
	const { s, alice, bob } = await friends();
	const launcher = await s.login("Bob", "launcher");
	assert.equal(bob.closed, undefined);
	bob.close(1000, "fine");
	assert.deepEqual(last(alice, "friend"), { t: "friend", uuid: B, name: "Bob", status: "friend", online: true, where: "launcher" });
	launcher.close(1000, "fine");
	assert.equal(last(alice, "friend").online, false);
	// il launcher non manda cosmetici né fa sparire quelli del gioco
	const game = await s.login("Bob");
	await s.say(game, { t: "look", cosmetics: ["santa_hat"] });
	const l2 = await s.login("Bob", "launcher");
	await s.say(l2, { t: "look", cosmetics: [] });
	assert.equal(game.closed, undefined);
});

test("inviti e messaggi solo tra amici", async () => {
	const { s, alice, bob } = await friends();
	await s.say(alice, { t: "invite", uuid: B });
	assert.equal(last(alice, "notice").key, "invite_no_server");
	await s.say(alice, { t: "presence", mc: "26.3", where: "server", server: "mc.example.org" });
	await s.say(alice, { t: "invite", uuid: B });
	assert.deepEqual(last(bob, "invite"), { t: "invite", uuid: A, name: "Alice", server: "mc.example.org", mc: "26.3" });
	await s.say(alice, { t: "dm", to: B, text: "  ciao \u00a7cBob\u0007 " });
	assert.deepEqual(last(bob, "dm"), { t: "dm", from: A, name: "Alice", text: "ciao cBob" });
	assert.deepEqual(last(alice, "dm_sent"), { t: "dm_sent", to: B, text: "ciao cBob", ok: true });
	const carl = await s.login("Carl");
	await s.say(carl, { t: "dm", to: A, text: "spam" });
	await s.say(carl, { t: "invite", uuid: A });
	assert.equal(alice.got.filter((m) => m.t === "dm").length, 0);
	assert.equal(alice.got.filter((m) => m.t === "invite").length, 0);
});

test("i messaggi agli amici offline arrivano quando si collegano", async () => {
	const { s, alice, bob } = await friends();
	bob.close(1000, "fine");
	await s.say(alice, { t: "dm", to: B, text: "ci sei?" });
	assert.deepEqual(last(alice, "dm_sent"), { t: "dm_sent", to: B, text: "ci sei?", ok: true, queued: true });
	const again = await s.login("Bob");
	const dm = last(again, "dm");
	assert.equal(dm.from, A);
	assert.equal(dm.text, "ci sei?");
	assert.equal(typeof dm.at, "number");
	// consegnato una volta sola
	const third = await s.login("Bob");
	assert.equal(third.got.filter((m) => m.t === "dm").length, 0);
});

test("togliere un amico e cancellare i propri dati", async () => {
	const { s, alice, bob } = await friends();
	await s.say(bob, { t: "friend_remove", uuid: A });
	assert.deepEqual(last(alice, "friends").friends, []);
	await s.say(alice, { t: "friend_add", uuid: B });
	await s.say(alice, { t: "forget" });
	assert.equal(last(alice, "notice").key, "forgotten");
	assert.deepEqual(last(bob, "friends").friends, []);
});

test("conta chi è online e dà l'elenco solo all'admin", async () => {
	const s = setup();
	const a = await s.login("Alice");
	await s.login("Bob", "launcher");
	await s.hub.message(a, JSON.stringify({ t: "presence", mc: "1.8.9", where: "server", server: "play.example.net" }));
	await s.hub.message(a, JSON.stringify({ t: "online" }));
	assert.deepEqual(a.got.at(-1), { t: "online", game: 1, launcher: 1 });
	const list = s.hub.snapshot() as any[];
	assert.equal(list.length, 2);
	assert.equal(list[0].name, "Alice");
	assert.equal(list[0].server, "play.example.net");
	assert.equal(list[1].launcher, true);
	assert.equal(list[1].game, false);
});

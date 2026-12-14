// Logica di BuzClient Sync, separata da Cloudflare per poterla provare con i test di Node.
// Vedi docs/SYNC.md per il progetto completo.
import catalog from "./catalog.json" with { type: "json" };

export const PROTOCOL = 1;
const COSMETICS: Record<string, string> = catalog.cosmetics;
const EMOTES = new Set<string>(catalog.emotes);
export const EMOTE_MS = 5000;
const EMOTE_GAP_MS = 2000;
const MAX_WATCH = 200;
const RATE_WINDOW_MS = 1000;
const RATE_MAX = 10;
export const MAX_FRIENDS = 100;
const DM_MAX = 256;
/** Messaggi tenuti per chi è offline: al massimo tanti per giocatore, e per un mese. */
export const MAILBOX_MAX = 50;
export const MAILBOX_MS = 30 * 24 * 3600 * 1000;
const INVITE_GAP_MS = 3000;
export type Client = "game" | "launcher";
type Where = "menu" | "single" | "server";

/** Quello che sappiamo di una connessione. Sta tutto qui perché Cloudflare può addormentare il server e poi risvegliarlo. */
export interface Data {
	challenge: string;
	ready: boolean;
	uuid?: string;
	name?: string;
	cosmetics: string[];
	emote?: string;
	emoteAt?: number;
	watch: string[];
	rateStart: number;
	rateCount: number;
	/** Dalla 0.1.12: il launcher si collega anche lui (solo per gli amici). I client vecchi sono "game". */
	client?: Client;
	mc?: string;
	where?: Where;
	/** Indirizzo del server Minecraft, solo se il giocatore lo condivide con gli amici. */
	server?: string;
	inviteAt?: number;
}

/**
 * Quello che il server ricorda su disco, solo per gli amici: nome e ultimo accesso di chi ha usato BuzClient, e le
 * richieste d'amicizia. Un legame a→b è "a vuole b come amico"; se c'è anche b→a sono amici.
 */
export interface Store {
	seen(uuid: string, name: string, now: number): void;
	/** Nome noto per quell'UUID, o null. */
	name(uuid: string): string | null;
	/** Ricorda un nome solo se l'UUID non ne ha già uno. */
	nameIfNew(uuid: string, name: string): void;
	links(uuid: string): { out: string[]; in: string[] };
	link(from: string, to: string): void;
	/** Toglie i legami nei due sensi. */
	unlink(a: string, b: string): void;
	/** Cancella tutto quello che riguarda quell'UUID. */
	forget(uuid: string): void;
	/** Tiene un messaggio per chi è offline; false se la sua casella è piena. */
	queue(to: string, from: string, name: string, text: string, at: number): boolean;
	/** Restituisce e cancella i messaggi in attesa per quel giocatore, dal più vecchio, senza quelli scaduti. */
	take(to: string, now: number): { from: string; name: string; text: string; at: number }[];
}

/** Per i test e per chi non ha disco: tutto in memoria. */
export class MemoryStore implements Store {
	names = new Map<string, string>();
	edges = new Set<string>();
	mail: { to: string; from: string; name: string; text: string; at: number }[] = [];
	queue(to: string, from: string, name: string, text: string, at: number): boolean {
		if (this.mail.filter((m) => m.to === to).length >= MAILBOX_MAX) return false;
		this.mail.push({ to, from, name, text, at });
		return true;
	}
	take(to: string, now: number) {
		const mine = this.mail.filter((m) => m.to === to && now - m.at < MAILBOX_MS);
		this.mail = this.mail.filter((m) => m.to !== to);
		return mine.map(({ from, name, text, at }) => ({ from, name, text, at }));
	}
	seen(uuid: string, name: string): void {
		this.names.set(uuid, name);
	}
	name(uuid: string): string | null {
		return this.names.get(uuid) ?? null;
	}
	nameIfNew(uuid: string, name: string): void {
		if (!this.names.has(uuid)) this.names.set(uuid, name);
	}
	links(uuid: string) {
		const out: string[] = [];
		const inc: string[] = [];
		for (const e of this.edges) {
			const [a, b] = e.split(">");
			if (a === uuid) out.push(b);
			if (b === uuid) inc.push(a);
		}
		return { out, in: inc };
	}
	link(from: string, to: string): void {
		this.edges.add(`${from}>${to}`);
	}
	unlink(a: string, b: string): void {
		this.edges.delete(`${a}>${b}`);
		this.edges.delete(`${b}>${a}`);
	}
	forget(uuid: string): void {
		this.names.delete(uuid);
		this.mail = this.mail.filter((m) => m.to !== uuid && m.from !== uuid);
		for (const e of [...this.edges]) if (e.split(">").includes(uuid)) this.edges.delete(e);
	}
}

export interface Peer {
	data: Data;
	send(message: object): void;
	close(code: number, reason: string): void;
	/** Salva `data` dopo una modifica. */
	save(): void;
}

/** Chiede a Mojang se quel nome ha appena fatto "join" con questo codice; risponde con l'UUID o null. */
/** Controlla il messaggio "auth" contro il codice mandato: restituisce l'UUID confermato oppure null. */
export type Verify = (auth: Record<string, unknown>, challenge: string) => Promise<string | null>;

const b64 = (s: string) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));

/**
 * Prova d'identità con la chiave della chat di Minecraft: Mojang firma la chiave pubblica del giocatore insieme al suo
 * UUID e alla scadenza, e il client firma il codice con la chiave privata. Non serve chiamare Mojang (che blocca le
 * richieste da Cloudflare) e il token non lascia mai il PC.
 */
export function keyVerify(mojangKeys: string[], now: () => number = Date.now): Verify {
	let keys: Promise<CryptoKey[]> | undefined;
	const sha1 = { name: "RSASSA-PKCS1-v1_5", hash: "SHA-1" };
	const sha256 = { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" };
	return async (m, challenge) => {
		try {
			const { uuid, key, expires, keySig, sig } = m;
			if (typeof uuid !== "string" || !UUID.test(uuid) || typeof key !== "string" || typeof keySig !== "string"
				|| typeof sig !== "string" || typeof expires !== "number" || !Number.isSafeInteger(expires) || expires < now()) return null;
			const der = b64(key);
			const payload = new Uint8Array(24 + der.length);
			const view = new DataView(payload.buffer);
			view.setBigUint64(0, BigInt("0x" + uuid.slice(0, 16)));
			view.setBigUint64(8, BigInt("0x" + uuid.slice(16)));
			view.setBigInt64(16, BigInt(expires));
			payload.set(der, 24);
			keys ??= Promise.all(mojangKeys.map((k) => crypto.subtle.importKey("spki", b64(k), sha1, false, ["verify"])));
			let signed = false;
			for (const k of await keys) {
				if (await crypto.subtle.verify(sha1, k, b64(keySig), payload)) signed = true;
			}
			if (!signed) return null;
			const player = await crypto.subtle.importKey("spki", der, sha256, false, ["verify"]);
			return (await crypto.subtle.verify(sha256, player, b64(sig), new TextEncoder().encode(challenge))) ? uuid : null;
		} catch {
			return null;
		}
	};
}

export function newData(now: number, random: () => string): Data {
	return { challenge: random(), ready: false, cosmetics: [], watch: [], rateStart: now, rateCount: 0 };
}

const UUID = /^[0-9a-f]{32}$/;
const NAME = /^[A-Za-z0-9_]{1,16}$/;
const MC = /^[0-9][0-9.]{0,11}$/;
const SERVER = /^[A-Za-z0-9._:\-\[\]]{1,255}$/;
const WHERE = new Set(["menu", "single", "server"]);

function uuid(v: unknown): string | null {
	if (typeof v !== "string") return null;
	const u = v.replace(/-/g, "").toLowerCase();
	return UUID.test(u) ? u : null;
}

/** Lo stato di un giocatore come lo vede chi lo guarda. */
export function stateOf(d: Data, now: number): object {
	const dancing = d.emote && d.emoteAt !== undefined && now - d.emoteAt < EMOTE_MS;
	return dancing
		? { t: "state", uuid: d.uuid, cosmetics: d.cosmetics, emote: d.emote, since: now - d.emoteAt! }
		: { t: "state", uuid: d.uuid, cosmetics: d.cosmetics };
}

export class Hub {
	private peers: () => Peer[];
	private verify: Verify;
	private now: () => number;
	private store: Store;

	constructor(peers: () => Peer[], verify: Verify, now: () => number = Date.now, store: Store = new MemoryStore()) {
		this.peers = peers;
		this.verify = verify;
		this.now = now;
		this.store = store;
	}

	/** Primo messaggio a una connessione nuova. */
	opened(p: Peer): void {
		p.send({ t: "challenge", protocol: PROTOCOL, code: p.data.challenge });
	}

	/** Chi è collegato, ha confermato l'identità e guarda `who`. */
	private watchers(who: string, except: Peer): Peer[] {
		return this.peers().filter((q) => q !== except && q.data.ready && q.data.watch.includes(who));
	}

	/** La connessione del gioco di quel giocatore (cosmetici ed emote vengono solo da lì). */
	private online(who: string): Peer | undefined {
		return this.peers().find((q) => q.data.ready && q.data.uuid === who && kind(q) === "game");
	}

	/** Tutte le connessioni di quel giocatore: gioco e launcher. */
	private all(who: string): Peer[] {
		return this.peers().filter((q) => q.data.ready && q.data.uuid === who);
	}

	// ------------------------------------------------------------------ online

	/** Quanti giocatori sono collegati: in gioco con BuzClient, o solo nel launcher. Solo numeri, nessun nome. */
	counts(): { game: number; launcher: number } {
		const game = new Set<string>();
		const all = new Set<string>();
		for (const q of this.peers()) {
			if (!q.data.ready || !q.data.uuid) continue;
			all.add(q.data.uuid);
			if (kind(q) === "game") game.add(q.data.uuid);
		}
		return { game: game.size, launcher: all.size - game.size };
	}

	/** Per la pagina admin: chi è collegato e dove. Il server compare solo se il giocatore lo condivide. */
	snapshot(): object[] {
		const byUuid = new Map<string, Record<string, unknown>>();
		for (const q of this.peers()) {
			const d = q.data;
			if (!d.ready || !d.uuid) continue;
			const e = byUuid.get(d.uuid) ?? { uuid: d.uuid, name: d.name, game: false, launcher: false };
			if (kind(q) === "game") {
				e.game = true;
				e.mc = d.mc;
				e.where = d.where ?? "menu";
				if (d.server) e.server = d.server;
			} else {
				e.launcher = true;
			}
			byUuid.set(d.uuid, e);
		}
		return [...byUuid.values()].sort((a, b) => String(a.name).localeCompare(String(b.name)));
	}

	// ------------------------------------------------------------------ amici

	private relation(me: string, other: string, links = this.store.links(me)): "friend" | "incoming" | "outgoing" | null {
		const out = links.out.includes(other);
		const inc = links.in.includes(other);
		return out && inc ? "friend" : out ? "outgoing" : inc ? "incoming" : null;
	}

	/** Come vede `other` chi ha con lui quella relazione. Stato online e server solo tra amici. */
	private entry(other: string, status: "friend" | "incoming" | "outgoing"): object {
		const e: Record<string, unknown> = { uuid: other, name: this.store.name(other) ?? "?", status };
		if (status !== "friend") return e;
		const peers = this.all(other);
		const game = peers.find((q) => kind(q) === "game");
		e.online = peers.length > 0;
		if (game) {
			e.mc = game.data.mc;
			e.where = game.data.where ?? "menu";
			if (game.data.server) e.server = game.data.server;
		} else if (peers.length > 0) {
			e.where = "launcher";
		}
		return e;
	}

	private list(me: string): object {
		const links = this.store.links(me);
		const ids = [...new Set([...links.out, ...links.in])];
		const friends = ids.map((u) => this.entry(u, this.relation(me, u, links)!));
		return { t: "friends", friends };
	}

	/** Manda la lista aggiornata a tutte le connessioni di quei giocatori. */
	private pushLists(...who: string[]): void {
		for (const u of who) {
			const peers = this.all(u);
			if (peers.length === 0) continue;
			const l = this.list(u);
			for (const q of peers) q.send(l);
		}
	}

	/** Lo stato di `who` è cambiato (entrato, uscito, cambiato server): lo sanno i suoi amici collegati. */
	private tellFriends(who: string): void {
		const links = this.store.links(who);
		for (const f of links.out) {
			if (!links.in.includes(f)) continue;
			const peers = this.all(f);
			if (peers.length === 0) continue;
			const e = { t: "friend", ...this.entry(who, "friend") };
			for (const q of peers) q.send(e);
		}
	}

	private notice(p: Peer, key: string, extra: object = {}): void {
		p.send({ t: "notice", key, ...extra });
	}

	private friendMessage(p: Peer, m: Record<string, unknown>, now: number): boolean {
		const me = p.data.uuid!;
		const d = p.data;
		switch (m.t) {
			case "friend_add": {
				const other = uuid(m.uuid);
				if (!other || other === me) {
					this.notice(p, "not_found");
					return true;
				}
				const links = this.store.links(me);
				if (links.out.includes(other)) return true;
				const friends = links.out.filter((u) => links.in.includes(u)).length;
				if (links.out.length >= MAX_FRIENDS * 2 || friends >= MAX_FRIENDS) {
					this.notice(p, "too_many");
					return true;
				}
				// il nome lo controlla chi aggiunge, chiedendolo a Mojang: qui serve solo finché l'altro non si collega
				if (typeof m.name === "string" && NAME.test(m.name)) this.store.nameIfNew(other, m.name);
				this.store.link(me, other);
				this.pushLists(me, other);
				return true;
			}
			case "friend_accept": {
				const other = uuid(m.uuid);
				if (!other || this.relation(me, other) !== "incoming") return true;
				this.store.link(me, other);
				this.pushLists(me, other);
				return true;
			}
			case "friend_remove": {
				const other = uuid(m.uuid);
				if (!other) return true;
				this.store.unlink(me, other);
				this.pushLists(me, other);
				return true;
			}
			case "presence": {
				if (kind(p) !== "game") return true;
				const mc = typeof m.mc === "string" && MC.test(m.mc) ? m.mc : undefined;
				const where = typeof m.where === "string" && WHERE.has(m.where) ? (m.where as Where) : "menu";
				const server = where === "server" && typeof m.server === "string" && SERVER.test(m.server) ? m.server.toLowerCase() : undefined;
				if (d.mc === mc && d.where === where && d.server === server) return true;
				d.mc = mc;
				d.where = where;
				d.server = server;
				p.save();
				this.tellFriends(me);
				return true;
			}
			case "invite": {
				const other = uuid(m.uuid);
				if (!other || this.relation(me, other) !== "friend") return true;
				if (kind(p) !== "game" || d.where !== "server" || !d.server) {
					this.notice(p, "invite_no_server");
					return true;
				}
				if (d.inviteAt !== undefined && now - d.inviteAt < INVITE_GAP_MS) return true;
				d.inviteAt = now;
				p.save();
				const targets = this.all(other);
				for (const q of targets) q.send({ t: "invite", uuid: me, name: d.name, server: d.server, mc: d.mc });
				this.notice(p, targets.length > 0 ? "invite_sent" : "offline", { uuid: other });
				return true;
			}
			case "dm": {
				const other = uuid(m.to);
				if (!other || this.relation(me, other) !== "friend" || typeof m.text !== "string") return true;
				// niente caratteri di controllo né colori di Minecraft
				const text = m.text.replace(/[\u0000-\u001f\u007f\u00a7]/g, "").trim().slice(0, DM_MAX);
				if (!text) return true;
				const targets = this.all(other);
				for (const q of targets) q.send({ t: "dm", from: me, name: d.name, text });
				// offline: il messaggio aspetta sul server e arriva quando si collega
				const queued = targets.length === 0 && this.store.queue(other, me, d.name!, text, now);
				// l'altra connessione di chi scrive (gioco o launcher) vede lo stesso messaggio
				for (const q of this.all(me)) q.send({ t: "dm_sent", to: other, text, ok: targets.length > 0 || queued, ...(queued ? { queued: true } : {}) });
				return true;
			}
			case "forget": {
				const links = this.store.links(me);
				this.store.forget(me);
				this.notice(p, "forgotten");
				this.pushLists(me, ...new Set([...links.out, ...links.in]));
				return true;
			}
		}
		return false;
	}

	private tellWatchers(p: Peer, message: object): void {
		for (const q of this.watchers(p.data.uuid!, p)) q.send(message);
	}

	async message(p: Peer, raw: string): Promise<void> {
		const d = p.data;
		const now = this.now();
		if (now - d.rateStart >= RATE_WINDOW_MS) {
			d.rateStart = now;
			d.rateCount = 0;
		}
		if (++d.rateCount > RATE_MAX || raw.length > 16384) {
			return p.close(1008, "troppi messaggi");
		}
		let m: Record<string, unknown>;
		try {
			m = JSON.parse(raw);
		} catch {
			return p.close(1003, "messaggio non valido");
		}
		if (typeof m !== "object" || m === null) return p.close(1003, "messaggio non valido");

		if (m.t === "auth") {
			if (d.ready || typeof m.name !== "string" || !NAME.test(m.name)) return p.close(1008, "accesso non valido");
			const id = await this.verify(m, d.challenge);
			if (!id) return p.close(1008, "Mojang non conferma l'account");
			const client: Client = m.client === "launcher" ? "launcher" : "game";
			// un account, una connessione per tipo (gioco e launcher): la nuova sostituisce la vecchia
			for (const old of this.peers()) {
				if (old !== p && old.data.uuid === id && kind(old) === client) old.close(4000, "collegato da un'altra parte");
			}
			d.ready = true;
			d.uuid = id;
			d.name = m.name;
			d.client = client;
			if (client === "game") {
				d.mc = typeof m.mc === "string" && MC.test(m.mc) ? m.mc : undefined;
				d.where = "menu";
			}
			p.save();
			this.store.seen(id, m.name, now);
			p.send({ t: "ready", uuid: id });
			p.send(this.list(id));
			// i messaggi arrivati mentre era offline (solo da chi è ancora amico)
			for (const mail of this.store.take(id, now)) {
				if (this.relation(id, mail.from) === "friend") p.send({ t: "dm", from: mail.from, name: mail.name, text: mail.text, at: mail.at });
			}
			this.tellFriends(id);
			// chi lo stava già cercando (lista giocatori) sa subito che usa BuzClient
			if (client === "game") this.tellWatchers(p, stateOf(d, now));
			return;
		}
		if (!d.ready) return p.close(1008, "prima l'accesso");
		if (m.t === "online") return p.send({ t: "online", ...this.counts() });
		if (this.friendMessage(p, m, now)) return;
		// il launcher non ha cosmetici né giocatori vicini
		if (kind(p) !== "game") return;

		if (m.t === "look") {
			if (!Array.isArray(m.cosmetics) || m.cosmetics.length > 8) return p.close(1008, "cosmetici non validi");
			const slots = new Set<string>();
			const ids: string[] = [];
			for (const id of m.cosmetics) {
				const slot = typeof id === "string" ? COSMETICS[id] : undefined;
				// sconosciuti o due nello stesso punto: si scartano, il client vecchio o modificato non rompe niente
				if (!slot || slots.has(slot)) continue;
				slots.add(slot);
				ids.push(id as string);
			}
			d.cosmetics = ids;
			p.save();
			return this.tellWatchers(p, stateOf(d, now));
		}
		if (m.t === "emote") {
			if (typeof m.id !== "string" || !EMOTES.has(m.id)) return;
			if (d.emoteAt !== undefined && now - d.emoteAt < EMOTE_GAP_MS) return;
			d.emote = m.id;
			d.emoteAt = now;
			p.save();
			return this.tellWatchers(p, { t: "emote", uuid: d.uuid, id: m.id });
		}
		if (m.t === "stop") {
			if (d.emote === undefined) return;
			d.emote = undefined;
			d.emoteAt = undefined;
			p.save();
			return this.tellWatchers(p, stateOf(d, now));
		}
		if (m.t === "watch") {
			const add = Array.isArray(m.add) ? m.add.map(uuid).filter((u): u is string => u !== null) : [];
			const remove = new Set(Array.isArray(m.remove) ? m.remove.map(uuid).filter((u): u is string => u !== null) : []);
			const list = d.watch.filter((u) => !remove.has(u));
			const fresh: string[] = [];
			for (const u of add) {
				if (u !== d.uuid && !list.includes(u) && list.length < MAX_WATCH) {
					list.push(u);
					fresh.push(u);
				}
			}
			d.watch = list;
			p.save();
			for (const u of fresh) {
				const q = this.online(u);
				if (q) p.send(stateOf(q.data, now));
			}
			return;
		}
		// tipi sconosciuti (client più nuovi): si ignorano
	}

	/** Una connessione si è chiusa: chi la guardava smette di vedere cosmetici ed emote. */
	closed(p: Peer): void {
		if (!p.data.ready) return;
		const others = this.peers().filter((q) => q !== p && q.data.ready && q.data.uuid === p.data.uuid);
		// gli amici vedono lo stato nuovo (offline, o solo nel launcher)
		this.tellFriendsWithout(p);
		// se lo stesso account si è appena ricollegato col gioco, la connessione nuova resta valida
		if (kind(p) !== "game" || others.some((q) => kind(q) === "game")) return;
		this.tellWatchers(p, { t: "state", uuid: p.data.uuid, cosmetics: [] });
		// dalla 0.1.8: non usa più BuzClient (i client vecchi si fermano al messaggio prima)
		this.tellWatchers(p, { t: "gone", uuid: p.data.uuid });
	}

	/** Come tellFriends, ma senza contare la connessione che si sta chiudendo (Cloudflare la elenca ancora). */
	private tellFriendsWithout(p: Peer): void {
		const peers = this.peers;
		this.peers = () => peers().filter((q) => q !== p);
		try {
			this.tellFriends(p.data.uuid!);
		} finally {
			this.peers = peers;
		}
	}
}

function kind(p: Peer): Client {
	return p.data.client ?? "game";
}

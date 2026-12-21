// BuzClient Sync su Cloudflare: un solo Durable Object tiene tutte le connessioni WebSocket.
// Usa la "hibernation": mentre nessuno scrive, Cloudflare non fa pagare il tempo di attesa.
import { DurableObject } from "cloudflare:workers";
import { Hub, keyVerify, MAILBOX_MAX, MAILBOX_MS, newData, type Data, type Peer, type Store, type Verify } from "./protocol.ts";
import MOJANG_KEYS from "./mojang-keys.json";
import { candidate, publicList, type ServerRow, type ServerStore } from "./servers.ts";

interface Env {
	HUB: DurableObjectNamespace<SyncHub>;
	/** Solo in locale (file .dev.vars, mai pubblicato): accetta account finti "Test…" senza chiedere a Mojang. */
	SYNC_TEST?: string;
	/** Segreto della pagina admin (wrangler secret put ADMIN_TOKEN). Senza, la pagina admin è spenta. */
	ADMIN_TOKEN?: string;
}

const ADMIN_ORIGINS = ["https://sonardesdelauna.github.io", "http://localhost:8765"];

function cors(request: Request): Record<string, string> {
	const origin = request.headers.get("Origin") ?? "";
	return ADMIN_ORIGINS.includes(origin)
		? { "Access-Control-Allow-Origin": origin, "Access-Control-Allow-Headers": "Authorization, Content-Type", "Access-Control-Allow-Methods": "GET, POST, OPTIONS", Vary: "Origin" }
		: {};
}

function authorized(request: Request, env: Env): boolean {
	const token = env.ADMIN_TOKEN;
	const given = (request.headers.get("Authorization") ?? "").replace(/^Bearer /, "");
	return !!token && token.length >= 16 && same(given, token);
}

/** Chi manda una candidatura, senza tenere il suo indirizzo IP: solo un'impronta, per limitare lo spam. */
async function senderOf(request: Request): Promise<string> {
	const ip = request.headers.get("CF-Connecting-IP") ?? "local";
	const hash = await crypto.subtle.digest("SHA-256", new TextEncoder().encode("buzclient-servers:" + ip));
	return [...new Uint8Array(hash).slice(0, 12)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** Confronto a tempo costante, così il segreto non si indovina misurando le risposte. */
function same(a: string, b: string): boolean {
	const x = new TextEncoder().encode(a);
	const y = new TextEncoder().encode(b);
	let diff = x.length ^ y.length;
	for (let i = 0; i < Math.max(x.length, y.length); i++) diff |= (x[i] ?? 0) ^ (y[i] ?? 0);
	return diff === 0;
}

const testVerify: Verify = async (m) => {
	const name = String(m.name);
	if (!name.startsWith("Test")) return null;
	const hex = [...new TextEncoder().encode(name)].map((b) => b.toString(16).padStart(2, "0")).join("");
	return hex.padEnd(32, "0").slice(0, 32);
};

export default {
	async fetch(request: Request, env: Env): Promise<Response> {
		const url = new URL(request.url);
		if (url.pathname === "/") return new Response("BuzClient Sync\n");
		if (url.pathname.startsWith("/servers") || url.pathname.startsWith("/admin/servers")) {
			const headers = url.pathname === "/servers" || /^\/servers\/[0-9a-f]+\/(logo|banner)$/.test(url.pathname) ? { "Access-Control-Allow-Origin": "*" } : cors(request);
			if (request.method === "OPTIONS") return new Response(null, { status: 204, headers });
			if (url.pathname.startsWith("/admin/") && !authorized(request, env)) return new Response("Non autorizzato\n", { status: 401, headers });
			if (url.pathname === "/servers/candidate") {
				if (request.method !== "POST") return new Response("Serve POST\n", { status: 405, headers });
				if (Number(request.headers.get("Content-Length") ?? 0) > 3_000_000) return Response.json({ error: "too_big" }, { status: 413, headers });
			}
			const forward = new Request(request.url, { method: request.method, headers: { "Content-Type": "application/json", "X-Sender": await senderOf(request) }, body: request.method === "POST" ? await request.text() : undefined });
			const r = await env.HUB.get(env.HUB.idFromName("main")).fetch(forward);
			const out = new Headers(r.headers);
			for (const [k, v] of Object.entries(headers)) out.set(k, v);
			return new Response(r.body, { status: r.status, headers: out });
		}
		if (url.pathname === "/admin/online") {
			const headers = cors(request);
			if (request.method === "OPTIONS") return new Response(null, { status: 204, headers });
			const token = env.ADMIN_TOKEN;
			const given = (request.headers.get("Authorization") ?? "").replace(/^Bearer /, "");
			if (!token || token.length < 16 || !same(given, token)) return new Response("Non autorizzato\n", { status: 401, headers });
			const r = await env.HUB.get(env.HUB.idFromName("main")).fetch(new Request("https://hub/admin"));
			return new Response(r.body, { headers: { "Content-Type": "application/json", "Cache-Control": "no-store", ...headers } });
		}
		if (url.pathname !== "/v1") return new Response("Non trovato\n", { status: 404 });
		if (request.headers.get("Upgrade") !== "websocket") return new Response("Serve un WebSocket\n", { status: 426 });
		return env.HUB.get(env.HUB.idFromName("main")).fetch(request);
	},
};

function random(): string {
	const b = new Uint8Array(16);
	crypto.getRandomValues(b);
	return [...b].map((x) => x.toString(16).padStart(2, "0")).join("");
}

/** Amici su disco: il database SQLite del Durable Object. */
class SqlStore implements Store {
	constructor(private sql: SqlStorage) {
		sql.exec("CREATE TABLE IF NOT EXISTS players (uuid TEXT PRIMARY KEY, name TEXT NOT NULL, seen INTEGER NOT NULL)");
		sql.exec("CREATE TABLE IF NOT EXISTS links (a TEXT NOT NULL, b TEXT NOT NULL, PRIMARY KEY (a, b))");
		sql.exec("CREATE INDEX IF NOT EXISTS links_b ON links (b)");
		sql.exec("CREATE TABLE IF NOT EXISTS mail (id INTEGER PRIMARY KEY, recipient TEXT NOT NULL, sender TEXT NOT NULL, name TEXT NOT NULL, text TEXT NOT NULL, at INTEGER NOT NULL)");
		sql.exec("CREATE INDEX IF NOT EXISTS mail_recipient ON mail (recipient)");
	}
	seen(uuid: string, name: string, now: number): void {
		this.sql.exec("INSERT INTO players (uuid, name, seen) VALUES (?, ?, ?) ON CONFLICT (uuid) DO UPDATE SET name = excluded.name, seen = excluded.seen", uuid, name, now);
	}
	name(uuid: string): string | null {
		const row = this.sql.exec<{ name: string }>("SELECT name FROM players WHERE uuid = ?", uuid).toArray()[0];
		return row?.name ?? null;
	}
	nameIfNew(uuid: string, name: string): void {
		this.sql.exec("INSERT OR IGNORE INTO players (uuid, name, seen) VALUES (?, ?, 0)", uuid, name);
	}
	links(uuid: string) {
		const out = this.sql.exec<{ b: string }>("SELECT b FROM links WHERE a = ?", uuid).toArray().map((r) => r.b);
		const inc = this.sql.exec<{ a: string }>("SELECT a FROM links WHERE b = ?", uuid).toArray().map((r) => r.a);
		return { out, in: inc };
	}
	link(from: string, to: string): void {
		this.sql.exec("INSERT OR IGNORE INTO links (a, b) VALUES (?, ?)", from, to);
	}
	unlink(a: string, b: string): void {
		this.sql.exec("DELETE FROM links WHERE (a = ? AND b = ?) OR (a = ? AND b = ?)", a, b, b, a);
	}
	forget(uuid: string): void {
		this.sql.exec("DELETE FROM links WHERE a = ? OR b = ?", uuid, uuid);
		this.sql.exec("DELETE FROM players WHERE uuid = ?", uuid);
		this.sql.exec("DELETE FROM mail WHERE recipient = ? OR sender = ?", uuid, uuid);
	}
	queue(to: string, from: string, name: string, text: string, at: number): boolean {
		const n = this.sql.exec<{ n: number }>("SELECT COUNT(*) AS n FROM mail WHERE recipient = ?", to).toArray()[0].n;
		if (n >= MAILBOX_MAX) return false;
		this.sql.exec("INSERT INTO mail (recipient, sender, name, text, at) VALUES (?, ?, ?, ?, ?)", to, from, name, text, at);
		return true;
	}
	take(to: string, now: number) {
		const rows = this.sql.exec<{ sender: string; name: string; text: string; at: number }>("SELECT sender, name, text, at FROM mail WHERE recipient = ? ORDER BY id", to).toArray();
		this.sql.exec("DELETE FROM mail WHERE recipient = ?", to);
		return rows.filter((r) => now - r.at < MAILBOX_MS).map((r) => ({ from: r.sender, name: r.name, text: r.text, at: r.at }));
	}
}

/** I server candidati e approvati, con le loro immagini, nello stesso database SQLite. */
class SqlServers implements ServerStore {
	constructor(private sql: SqlStorage) {
		sql.exec(
			"CREATE TABLE IF NOT EXISTS servers (id TEXT PRIMARY KEY, name TEXT NOT NULL, ip TEXT NOT NULL, versions TEXT NOT NULL, modes TEXT NOT NULL, description TEXT NOT NULL, contact TEXT NOT NULL, status TEXT NOT NULL, created INTEGER NOT NULL, sender TEXT NOT NULL, logo BLOB NOT NULL, logo_type TEXT NOT NULL, banner BLOB, banner_type TEXT)",
		);
		sql.exec("CREATE INDEX IF NOT EXISTS servers_ip ON servers (ip)");
	}
	private row(r: Record<string, SqlStorageValue>): ServerRow {
		return {
			id: String(r.id), name: String(r.name), ip: String(r.ip), versions: JSON.parse(String(r.versions)), modes: JSON.parse(String(r.modes)),
			description: String(r.description), contact: String(r.contact), status: r.status as ServerRow["status"], created: Number(r.created), banner: r.has_banner === 1,
		};
	}
	private static COLS = "id, name, ip, versions, modes, description, contact, status, created, banner IS NOT NULL AS has_banner";
	all(): ServerRow[] {
		return this.sql.exec(`SELECT ${SqlServers.COLS} FROM servers ORDER BY created DESC`).toArray().map((r) => this.row(r));
	}
	byIp(ip: string): ServerRow | null {
		const r = this.sql.exec(`SELECT ${SqlServers.COLS} FROM servers WHERE ip = ?`, ip).toArray()[0];
		return r ? this.row(r) : null;
	}
	insert(row: ServerRow, logo: Uint8Array, logoType: string, banner: Uint8Array | null, bannerType: string | null, sender: string): void {
		this.sql.exec(
			"INSERT INTO servers (id, name, ip, versions, modes, description, contact, status, created, sender, logo, logo_type, banner, banner_type) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
			row.id, row.name, row.ip, JSON.stringify(row.versions), JSON.stringify(row.modes), row.description, row.contact, row.status, row.created, sender, logo, logoType, banner, bannerType,
		);
	}
	setStatus(id: string, status: ServerRow["status"]): boolean {
		return this.sql.exec("UPDATE servers SET status = ? WHERE id = ?", status, id).rowsWritten > 0;
	}
	remove(id: string): boolean {
		return this.sql.exec("DELETE FROM servers WHERE id = ?", id).rowsWritten > 0;
	}
	image(id: string, which: "logo" | "banner") {
		const col = which === "logo" ? "logo" : "banner";
		const r = this.sql.exec<{ data: ArrayBuffer | null; type: string | null }>(`SELECT ${col} AS data, ${col}_type AS type FROM servers WHERE id = ?`, id).toArray()[0];
		return r?.data && r.type ? { data: new Uint8Array(r.data), type: r.type } : null;
	}
	status(id: string): string | null {
		const r = this.sql.exec<{ status: string }>("SELECT status FROM servers WHERE id = ?", id).toArray()[0];
		return r?.status ?? null;
	}
	sentSince(sender: string, since: number): number {
		return this.sql.exec<{ n: number }>("SELECT COUNT(*) AS n FROM servers WHERE sender = ? AND created >= ?", sender, since).toArray()[0].n;
	}
	pendingCount(): number {
		return this.sql.exec<{ n: number }>("SELECT COUNT(*) AS n FROM servers WHERE status = 'pending'").toArray()[0].n;
	}
}

export class SyncHub extends DurableObject<Env> {
	private servers = new SqlServers(this.ctx.storage.sql);

	/** Richieste HTTP per l'elenco dei server (l'autorizzazione admin l'ha già controllata il Worker). */
	private serverRequest(request: Request, path: string, body: string): Response {
		const json = (v: unknown, status = 200) => Response.json(v, { status, headers: { "Cache-Control": "no-store" } });
		if (path === "/servers") {
			return Response.json({ versions: ["26.3", "1.21.11", "1.8.9"], servers: publicList(this.servers) }, { headers: { "Cache-Control": "public, max-age=60" } });
		}
		if (path === "/servers/candidate") {
			let parsed: Record<string, unknown>;
			try {
				parsed = JSON.parse(body);
			} catch {
				return json({ error: "invalid" }, 400);
			}
			const error = candidate(this.servers, parsed, request.headers.get("X-Sender") ?? "?", Date.now(), random().slice(0, 12));
			return error ? json({ error }, 400) : json({ ok: true });
		}
		const img = /^\/(admin\/)?servers\/([0-9a-f]+)\/(logo|banner)$/.exec(path);
		if (img) {
			// le immagini dei server non ancora approvati le vede solo l'admin
			if (!img[1] && this.servers.status(img[2]) !== "approved") return new Response("Non trovato\n", { status: 404 });
			const found = this.servers.image(img[2], img[3] as "logo" | "banner");
			if (!found) return new Response("Non trovato\n", { status: 404 });
			return new Response(found.data, { headers: { "Content-Type": found.type, "Cache-Control": img[1] ? "no-store" : "public, max-age=3600", "X-Content-Type-Options": "nosniff" } });
		}
		if (path === "/admin/servers") return json({ servers: this.servers.all() });
		const action = /^\/admin\/servers\/([0-9a-f]+)\/(approve|reject|delete)$/.exec(path);
		if (action && request.method === "POST") {
			const ok = action[2] === "delete" ? this.servers.remove(action[1]) : this.servers.setStatus(action[1], action[2] === "approve" ? "approved" : "rejected");
			return json({ ok }, ok ? 200 : 404);
		}
		return new Response("Non trovato\n", { status: 404 });
	}

	private hub = new Hub(
		() => this.ctx.getWebSockets().map((ws) => this.peer(ws)),
		this.env.SYNC_TEST === "1" ? testVerify : keyVerify(MOJANG_KEYS),
		Date.now,
		new SqlStore(this.ctx.storage.sql),
	);
	private cache = new WeakMap<WebSocket, Peer>();

	private peer(ws: WebSocket): Peer {
		let p = this.cache.get(ws);
		if (!p) {
			const data = (ws.deserializeAttachment() as Data | null) ?? newData(Date.now(), random);
			p = {
				data,
				send: (m) => {
					try {
						ws.send(JSON.stringify(m));
					} catch {
						// connessione già chiusa: niente da fare
					}
				},
				close: (code, reason) => {
					try {
						ws.close(code, reason);
					} catch {
						// già chiusa
					}
				},
				save: () => ws.serializeAttachment(p!.data),
			};
			this.cache.set(ws, p);
		}
		return p;
	}

	async fetch(request: Request): Promise<Response> {
		const path = new URL(request.url).pathname;
		if (path.startsWith("/servers") || path.startsWith("/admin/servers")) return this.serverRequest(request, path, request.method === "POST" ? await request.text() : "");
		if (path === "/admin") {
			const body = JSON.stringify({ at: Date.now(), ...this.hub.counts(), players: this.hub.snapshot() });
			return new Response(body, { headers: { "Content-Type": "application/json", "Cache-Control": "no-store" } });
		}
		const [client, server] = Object.values(new WebSocketPair());
		this.ctx.acceptWebSocket(server);
		server.serializeAttachment(newData(Date.now(), random));
		this.hub.opened(this.peer(server));
		return new Response(null, { status: 101, webSocket: client });
	}

	async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
		const p = this.peer(ws);
		if (typeof message !== "string") return p.close(1003, "solo testo");
		await this.hub.message(p, message);
	}

	async webSocketClose(ws: WebSocket): Promise<void> {
		this.hub.closed(this.peer(ws));
	}

	async webSocketError(ws: WebSocket): Promise<void> {
		this.hub.closed(this.peer(ws));
	}
}

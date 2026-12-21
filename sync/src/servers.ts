// Elenco dei server BuzClient: i server si candidano dal sito (/candidate), l'admin li approva, il client e il
// launcher mostrano solo quelli approvati (con logo, banner, versioni e modalità) e Discord ne mostra il nome.

export const VERSIONS = ["26.3", "1.21.11", "1.8.9"];
export const MODES = ["survival", "bedwars", "skywars", "pvp", "practice", "kitpvp", "uhc", "prison", "skyblock", "factions", "lifesteal", "roleplay", "minigames", "creative", "other"];
const LOGO_MAX = 512 * 1024;
const BANNER_MAX = 1536 * 1024;
const PENDING_MAX = 200;
const PER_SENDER_DAY = 3;
const DAY = 24 * 3600 * 1000;

export interface ServerRow {
	id: string;
	name: string;
	ip: string;
	versions: string[];
	modes: string[];
	description: string;
	contact: string;
	status: "pending" | "approved" | "rejected";
	created: number;
	banner: boolean;
}

export interface ServerStore {
	all(): ServerRow[];
	byIp(ip: string): ServerRow | null;
	insert(row: ServerRow, logo: Uint8Array, logoType: string, banner: Uint8Array | null, bannerType: string | null, sender: string): void;
	setStatus(id: string, status: ServerRow["status"]): boolean;
	remove(id: string): boolean;
	image(id: string, which: "logo" | "banner"): { data: Uint8Array; type: string } | null;
	sentSince(sender: string, since: number): number;
	pendingCount(): number;
}

/** Indirizzo normalizzato: minuscolo, senza la porta predefinita, senza il punto finale. */
export function normalizeIp(raw: string): string | null {
	let ip = raw.trim().toLowerCase().replace(/\.$/, "");
	ip = ip.replace(/:25565$/, "");
	if (ip.length < 4 || ip.length > 253) return null;
	if (!/^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+(:\d{1,5})?$/.test(ip)) return null;
	const host = ip.split(":")[0];
	// niente indirizzi di rete locale: devono essere server raggiungibili da tutti
	if (/^(localhost|127\.|10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|0\.)/.test(host) || host.endsWith(".local")) return null;
	const port = ip.split(":")[1];
	if (port !== undefined && (Number(port) < 1 || Number(port) > 65535)) return null;
	return ip;
}

function clean(s: unknown, max: number): string {
	return typeof s === "string" ? s.replace(/[\u0000-\u001f\u007f\u00a7<>]/g, "").trim().slice(0, max) : "";
}

/** Riconosce PNG, JPEG e WebP dai primi byte, senza fidarsi di quello che dichiara il browser. */
export function imageType(b: Uint8Array): string | null {
	if (b.length > 8 && b[0] === 0x89 && b[1] === 0x50 && b[2] === 0x4e && b[3] === 0x47) return "image/png";
	if (b.length > 3 && b[0] === 0xff && b[1] === 0xd8 && b[2] === 0xff) return "image/jpeg";
	if (b.length > 12 && String.fromCharCode(...b.slice(0, 4)) === "RIFF" && String.fromCharCode(...b.slice(8, 12)) === "WEBP") return "image/webp";
	return null;
}

function decode(dataUrl: unknown): Uint8Array | null {
	if (typeof dataUrl !== "string") return null;
	const comma = dataUrl.indexOf(",");
	const b64 = comma >= 0 ? dataUrl.slice(comma + 1) : dataUrl;
	try {
		const bin = atob(b64);
		const out = new Uint8Array(bin.length);
		for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
		return out;
	} catch {
		return null;
	}
}

/** Una candidatura dal sito: controlla tutto e la salva "in attesa". Restituisce un errore leggibile o null. */
export function candidate(store: ServerStore, body: Record<string, unknown>, sender: string, now: number, id: string): string | null {
	const name = clean(body.name, 32);
	if (name.length < 2) return "name";
	const ip = normalizeIp(String(body.ip ?? ""));
	if (!ip) return "ip";
	const versions = Array.isArray(body.versions) ? VERSIONS.filter((v) => (body.versions as unknown[]).includes(v)) : [];
	if (versions.length === 0) return "versions";
	const modes = Array.isArray(body.modes) ? MODES.filter((m) => (body.modes as unknown[]).includes(m)) : [];
	if (modes.length === 0) return "modes";
	const logo = decode(body.logo);
	const logoType = logo && imageType(logo);
	if (!logo || !logoType || logo.length > LOGO_MAX) return "logo";
	let banner: Uint8Array | null = null;
	let bannerType: string | null = null;
	if (body.banner) {
		banner = decode(body.banner);
		bannerType = banner && imageType(banner);
		if (!banner || !bannerType || banner.length > BANNER_MAX) return "banner";
	}
	const existing = store.byIp(ip);
	if (existing && existing.status !== "rejected") return "exists";
	if (store.sentSince(sender, now - DAY) >= PER_SENDER_DAY) return "too_many";
	if (store.pendingCount() >= PENDING_MAX) return "busy";
	if (existing) store.remove(existing.id);
	store.insert(
		{ id, name, ip, versions, modes, description: clean(body.description, 160), contact: clean(body.contact, 80), status: "pending", created: now, banner: banner !== null },
		logo,
		logoType,
		banner,
		bannerType,
		sender,
	);
	return null;
}

/** Quello che vedono tutti: solo i server approvati, senza i contatti. */
export function publicList(store: ServerStore): object[] {
	return store
		.all()
		.filter((s) => s.status === "approved")
		.map((s) => ({ id: s.id, name: s.name, ip: s.ip, versions: s.versions, modes: s.modes, description: s.description, banner: s.banner }));
}

/** Memoria per i test. */
export class MemoryServers implements ServerStore {
	rows: (ServerRow & { sender: string; images: Record<string, { data: Uint8Array; type: string }> })[] = [];
	all() {
		return this.rows;
	}
	byIp(ip: string) {
		return this.rows.find((r) => r.ip === ip) ?? null;
	}
	insert(row: ServerRow, logo: Uint8Array, logoType: string, banner: Uint8Array | null, bannerType: string | null, sender: string) {
		const images: Record<string, { data: Uint8Array; type: string }> = { logo: { data: logo, type: logoType } };
		if (banner && bannerType) images.banner = { data: banner, type: bannerType };
		this.rows.push({ ...row, sender, images });
	}
	setStatus(id: string, status: ServerRow["status"]) {
		const r = this.rows.find((x) => x.id === id);
		if (r) r.status = status;
		return !!r;
	}
	remove(id: string) {
		const n = this.rows.length;
		this.rows = this.rows.filter((r) => r.id !== id);
		return this.rows.length < n;
	}
	image(id: string, which: "logo" | "banner") {
		return this.rows.find((r) => r.id === id)?.images[which] ?? null;
	}
	sentSince(sender: string, since: number) {
		return this.rows.filter((r) => r.sender === sender && r.created >= since).length;
	}
	pendingCount() {
		return this.rows.filter((r) => r.status === "pending").length;
	}
}

//! Logica di installazione/disinstallazione di BuzClient, separata dalla GUI per poterla testare.
//!
//! Cosa fa l'installazione:
//! 1. crea una cartella di gioco separata `.minecraft/buzclient/` (così le mod e i mondi dell'utente
//!    non vengono toccati) e ci mette BuzClient + Fabric API (scaricata da Modrinth con verifica SHA-512);
//! 2. se richiesto, aggiunge il profilo "BuzClient" anche al launcher ufficiale di Minecraft, dopo un backup;
//! 3. installa l'app BuzClient (vedi `app.rs`), che scarica e avvia il gioco da sola (`game.rs`).

use crate::app::Target;
use crate::net::{self, write_atomic};
use base64::Engine;
use serde_json::{Value, json};
use sha2::{Digest, Sha512};
use std::fs;
use std::path::{Path, PathBuf};

pub const MC_VERSION: &str = env!("BUZ_MC_VERSION");
pub const LOADER_VERSION: &str = env!("BUZ_LOADER_VERSION");
pub const MOD_VERSION: &str = env!("BUZ_MOD_VERSION");
pub const PROFILE_KEY: &str = "buzclient";
const MAIN_PROFILES: &str = "launcher_profiles.json";
const STORE_PROFILES: &str = "launcher_profiles_microsoft_store.json";
pub const GAME_DIR_NAME: &str = "buzclient";
const FABRIC_API_PROJECT: &str = "P7dR8mSH"; // id Modrinth di Fabric API

static MOD_JAR: &[u8] = include_bytes!(concat!(env!("CARGO_MANIFEST_DIR"), "/assets/buzclient.jar"));
static OLD_MOD_JAR: &[u8] = include_bytes!(concat!(env!("CARGO_MANIFEST_DIR"), "/assets/buzclient-old.jar"));
static LEGACY_MOD_JAR: &[u8] = include_bytes!(concat!(env!("CARGO_MANIFEST_DIR"), "/assets/buzclient-1.8.9.jar"));
const FABRIC_META: &str = "https://meta.fabricmc.net";
const LEGACY_FABRIC_META: &str = "https://meta.legacyfabric.net";

/// Una versione di Minecraft su cui gira BuzClient, con la sua mod e la sua cartella di gioco.
/// Le cartelle sono separate: un mondo aperto con la versione nuova non si può più aprire con quella vecchia.
pub struct Edition {
    pub mc: &'static str,
    jar: &'static [u8],
    pub dir: &'static str,
    /// Da dove prendere Fabric Loader: Fabric, o Legacy Fabric per la 1.8.9.
    pub loader_meta: &'static str,
    /// La 1.8.9 non usa Fabric API: BuzClient lì fa da solo.
    fabric_api: bool,
}

/// La prima è quella predefinita (e quella del profilo nel launcher ufficiale).
pub static EDITIONS: [Edition; 3] = [
    Edition { mc: MC_VERSION, jar: MOD_JAR, dir: GAME_DIR_NAME, loader_meta: FABRIC_META, fabric_api: true },
    Edition {
        mc: env!("BUZ_OLD_MC_VERSION"),
        jar: OLD_MOD_JAR,
        dir: concat!("buzclient-", env!("BUZ_OLD_MC_VERSION")),
        loader_meta: FABRIC_META,
        fabric_api: true,
    },
    Edition { mc: "1.8.9", jar: LEGACY_MOD_JAR, dir: "buzclient-1.8.9", loader_meta: LEGACY_FABRIC_META, fabric_api: false },
];

/// La versione con questo numero, o quella predefinita.
pub fn edition(mc: &str) -> &'static Edition {
    EDITIONS.iter().find(|e| e.mc == mc).unwrap_or(&EDITIONS[0])
}
static PROFILE_ICON: &[u8] = include_bytes!("../../branding/logo-128.png");

pub fn version_id() -> String {
    format!("BuzClient-{MC_VERSION}")
}

/// Messaggi inviati dal thread di installazione alla GUI.
pub enum Progress {
    Step { fraction: f32, message: String },
    Done(String),
    Failed(String),
}

pub type Report<'a> = &'a dyn Fn(f32, &str);

/// Cartella `.minecraft` predefinita su Windows (`%APPDATA%\.minecraft`).
pub fn default_minecraft_dir() -> PathBuf {
    std::env::var_os("APPDATA")
        .map(PathBuf::from)
        .unwrap_or_else(|| PathBuf::from("."))
        .join(".minecraft")
}

/// Trasforma il profilo di Fabric nella versione "BuzClient-<mc>".
pub fn make_version_json(mut fabric_profile: Value, id: &str) -> Result<Value, String> {
    let obj = fabric_profile.as_object_mut().ok_or("profilo Fabric non valido")?;
    if !obj.contains_key("inheritsFrom") || !obj.contains_key("mainClass") {
        return Err("profilo Fabric incompleto (manca inheritsFrom o mainClass)".into());
    }
    obj.insert("id".into(), json!(id));
    Ok(fabric_profile)
}

/// Aggiunge o aggiorna il profilo BuzClient nel JSON di `launcher_profiles.json`.
pub fn upsert_launcher_profile(root: &mut Value, version_id: &str, game_dir: &Path, now_iso: &str) -> Result<(), String> {
    if !root.is_object() {
        *root = json!({});
    }
    let obj = root.as_object_mut().unwrap();
    let profiles = obj.entry("profiles").or_insert_with(|| json!({}));
    if !profiles.is_object() {
        *profiles = json!({});
    }
    let icon = format!(
        "data:image/png;base64,{}",
        base64::engine::general_purpose::STANDARD.encode(PROFILE_ICON)
    );
    let created = profiles
        .get(PROFILE_KEY)
        .and_then(|p| p.get("created"))
        .and_then(Value::as_str)
        .unwrap_or(now_iso)
        .to_string();
    profiles.as_object_mut().unwrap().insert(
        PROFILE_KEY.into(),
        json!({
            "name": "BuzClient",
            "type": "custom",
            "created": created,
            "lastUsed": now_iso,
            "lastVersionId": version_id,
            "gameDir": game_dir.to_string_lossy(),
            "icon": icon,
            "javaArgs": "-Xmx4G -XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200"
        }),
    );
    obj.entry("settings").or_insert_with(|| json!({}));
    obj.entry("version").or_insert(json!(3));
    Ok(())
}

pub fn remove_launcher_profile(root: &mut Value) -> bool {
    root.get_mut("profiles")
        .and_then(Value::as_object_mut)
        .map(|p| p.remove(PROFILE_KEY).is_some())
        .unwrap_or(false)
}

/// Sceglie la versione di Fabric API più recente per la versione di MC (preferendo le release).
pub fn pick_fabric_api(versions: &Value, mc: &str) -> Result<(String, String, String), String> {
    pick_modrinth(versions, "Fabric API", mc)
}

/// La versione più recente di una mod Modrinth (preferendo le release): url, nome del file e SHA-512.
fn pick_modrinth(versions: &Value, what: &str, mc: &str) -> Result<(String, String, String), String> {
    let list = versions.as_array().ok_or("risposta Modrinth non valida")?;
    let chosen = list
        .iter()
        .find(|v| v["version_type"] == "release")
        .or_else(|| list.first())
        .ok_or_else(|| lf!("nessuna versione di {what} trovata per Minecraft {mc}", "no {what} version found for Minecraft {mc}"))?;
    let files = chosen["files"].as_array().ok_or("versione Modrinth senza file")?;
    let file = files
        .iter()
        .find(|f| f["primary"] == true)
        .or_else(|| files.first())
        .ok_or("versione Modrinth senza file")?;
    let url = file["url"].as_str().ok_or("url mancante")?.to_string();
    let name = file["filename"].as_str().ok_or("nome file mancante")?.to_string();
    let sha512 = file["hashes"]["sha512"].as_str().ok_or("hash sha512 mancante")?.to_string();
    if !name.ends_with(".jar") || name.contains(['/', '\\']) {
        return Err(format!("nome file sospetto: {name}"));
    }
    if !url.starts_with("https://cdn.modrinth.com/") {
        return Err(format!("url di download inatteso: {url}"));
    }
    Ok((url, name, sha512))
}

/// Archivio ZIP vuoto valido (solo End Of Central Directory): alcuni launcher vogliono un .jar nella cartella versione.
const EMPTY_ZIP: [u8; 22] = [0x50, 0x4b, 0x05, 0x06, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0];

/// options.txt iniziale: Minecraft completa da solo le chiavi mancanti con i suoi valori predefiniti.
const DEFAULT_OPTIONS: &str = "narrator:0
soundCategory_music:0.0
onboardAccessibility:false
";

fn now_iso() -> String {
    // formato accettato dal launcher; i secondi dall'epoca bastano a ordinare i profili
    let secs = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);
    let days = secs / 86_400;
    let (y, m, d) = civil_from_days(days as i64);
    let rem = secs % 86_400;
    format!("{y:04}-{m:02}-{d:02}T{:02}:{:02}:{:02}.000Z", rem / 3600, (rem / 60) % 60, rem % 60)
}

/// Conversione giorni dall'epoca -> data (algoritmo di Howard Hinnant).
fn civil_from_days(z: i64) -> (i64, u32, u32) {
    let z = z + 719_468;
    let era = z.div_euclid(146_097);
    let doe = z.rem_euclid(146_097);
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let y = yoe + era * 400;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = (doy - (153 * mp + 2) / 5 + 1) as u32;
    let m = if mp < 10 { mp + 3 } else { mp - 9 } as u32;
    (if m <= 2 { y + 1 } else { y }, m, d)
}

/// Mette il profilo BuzClient in uno dei file del launcher, dopo averne fatto una copia.
fn write_profile(mc_dir: &Path, name: &str) -> Result<(), String> {
    let path = mc_dir.join(name);
    let mut root: Value = if path.exists() {
        let text = fs::read_to_string(&path).map_err(|e| format!("impossibile leggere {name}: {e}"))?;
        fs::copy(&path, mc_dir.join(format!("{name}.buzclient-backup"))).map_err(|e| format!("impossibile creare il backup dei profili: {e}"))?;
        serde_json::from_str(&text).map_err(|e| format!("{name} non valido: {e}"))?
    } else {
        json!({})
    };
    upsert_launcher_profile(&mut root, &version_id(), &mc_dir.join(GAME_DIR_NAME), &now_iso())?;
    write_atomic(&path, serde_json::to_string_pretty(&root).unwrap().as_bytes())
}

/// Mette mod e impostazioni iniziali nella cartella di gioco. Senza `refresh`, se è già tutto a posto non usa la rete.
pub fn prepare_game_dir(game_dir: &Path, edition: &Edition, refresh: bool, report: Report) -> Result<(), String> {
    let mods_dir = game_dir.join("mods");
    fs::create_dir_all(&mods_dir).map_err(|e| lf!("impossibile creare {}: {e}", "can't create {}: {e}", mods_dir.display()))?;
    // impostazioni iniziali di Minecraft solo per una cartella nuova: narratore spento e musica a 0%
    let options = game_dir.join("options.txt");
    if !options.exists() {
        write_atomic(&options, DEFAULT_OPTIONS.as_bytes())?;
    }

    let ours = format!("buzclient-{MOD_VERSION}.jar");
    if fs::read(mods_dir.join(&ours)).ok().as_deref() != Some(edition.jar) {
        report(0.1, l!("Installo la mod BuzClient…", "Installing the BuzClient mod…"));
        write_atomic(&mods_dir.join(&ours), edition.jar)?;
    }
    if !edition.fabric_api {
        return remove_jars(&mods_dir, &[&ours]);
    }
    let mc = edition.mc;
    let suffix = format!("+{mc}.jar");
    let api = match jars(&mods_dir, "fabric-api-").into_iter().find(|n| !refresh && n.ends_with(&suffix)) {
        Some(name) => name,
        None => {
            report(0.3, "Cerco Fabric API su Modrinth…");
            let agent = net::agent();
            let query = format!(
                "https://api.modrinth.com/v2/project/{FABRIC_API_PROJECT}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22{mc}%22%5D"
            );
            let (url, filename, expected_sha) = pick_fabric_api(&net::get_json(&agent, &query)?, mc)?;
            report(0.5, &format!("Scarico {filename}…"));
            let jar = net::get_bytes(&agent, &url, 256 * 1024 * 1024)?;
            if !net::hex(&Sha512::digest(&jar)).eq_ignore_ascii_case(&expected_sha) {
                return Err(format!("{filename}: hash SHA-512 non corrispondente, download scartato"));
            }
            write_atomic(&mods_dir.join(&filename), &jar)?;
            filename
        }
    };
    // via solo le versioni precedenti installate da noi, non le altre mod dell'utente
    remove_jars(&mods_dir, &[&ours, &api])
}

fn jars(dir: &Path, prefix: &str) -> Vec<String> {
    let names = fs::read_dir(dir).into_iter().flatten().flatten().map(|e| e.file_name().to_string_lossy().into_owned());
    names.filter(|n| n.to_lowercase().starts_with(prefix) && n.to_lowercase().ends_with(".jar")).collect()
}

fn remove_jars(dir: &Path, keep: &[&str]) -> Result<(), String> {
    for name in jars(dir, "buzclient-").into_iter().chain(jars(dir, "fabric-api-")) {
        if !keep.contains(&name.as_str()) {
            fs::remove_file(dir.join(&name)).map_err(|e| lf!("impossibile togliere {name} (il gioco è aperto?): {e}", "can't remove {name} (is the game open?): {e}"))?;
        }
    }
    Ok(())
}

/// Installa BuzClient. `mc_dir` è la cartella `.minecraft`: mondi e mod vanno nella sua sottocartella `buzclient`.
pub fn install(mc_dir: &Path, create_profile: bool, app: Option<&Target>, report: Report) -> Result<String, String> {
    report(0.05, l!("Controllo la cartella di Minecraft…", "Checking the Minecraft folder…"));
    fs::create_dir_all(mc_dir).map_err(|e| lf!("impossibile usare {}: {e}", "can't use {}: {e}", mc_dir.display()))?;
    prepare_game_dir(&mc_dir.join(GAME_DIR_NAME), &EDITIONS[0], true, &|f, m| report(0.1 + f * 0.6, m))?;

    if create_profile {
        report(0.75, &format!("Scarico Fabric Loader {LOADER_VERSION} per Minecraft {MC_VERSION}…"));
        let id = version_id();
        let profile_url = format!("https://meta.fabricmc.net/v2/versions/loader/{MC_VERSION}/{LOADER_VERSION}/profile/json");
        let version_json = make_version_json(net::get_json(&net::agent(), &profile_url)?, &id)?;
        let version_dir = mc_dir.join("versions").join(&id);
        write_atomic(&version_dir.join(format!("{id}.json")), serde_json::to_string_pretty(&version_json).unwrap().as_bytes())?;
        write_atomic(&version_dir.join(format!("{id}.jar")), &EMPTY_ZIP)?;
        report(0.85, l!("Aggiungo il profilo BuzClient al launcher di Minecraft…", "Adding the BuzClient profile to the Minecraft launcher…"));
        write_profile(mc_dir, MAIN_PROFILES)?;
        // il launcher preso dal Microsoft Store tiene i profili in un altro file
        if mc_dir.join(STORE_PROFILES).exists() || crate::app::store_launcher_installed() {
            write_profile(mc_dir, STORE_PROFILES)?;
        }
    }
    if let Some(target) = app {
        report(0.93, l!("Creo l'app BuzClient…", "Creating the BuzClient app…"));
        crate::app::create(target, mc_dir)?;
    }

    report(1.0, l!("Fatto!", "Done!"));
    Ok(match app {
        Some(_) => lf!("BuzClient {MOD_VERSION} installato.\nLo trovi sul desktop e nel menu Start.", "BuzClient {MOD_VERSION} installed.\nYou'll find it on the desktop and in the Start menu."),
        None => lf!("BuzClient {MOD_VERSION} installato.", "BuzClient {MOD_VERSION} installed."),
    })
}

/// Rimuove versione, profilo e jar installati. Mondi, screenshot e config in `.minecraft/buzclient` restano.
pub fn uninstall(mc_dir: &Path, app: Option<&Target>, report: Report) -> Result<String, String> {
    if let Some(target) = app {
        report(0.1, l!("Rimuovo i file del gioco e gli account…", "Removing game files and accounts…"));
        crate::app::remove_data(target)?;
    }
    report(0.2, l!("Rimuovo la versione BuzClient…", "Removing the BuzClient version…"));
    let version_dir = mc_dir.join("versions").join(version_id());
    if version_dir.exists() {
        fs::remove_dir_all(&version_dir).map_err(|e| lf!("impossibile rimuovere {}: {e}", "can't remove {}: {e}", version_dir.display()))?;
    }

    report(0.5, l!("Rimuovo le mod installate…", "Removing installed mods…"));
    for e in &EDITIONS {
        remove_jars(&mc_dir.join(e.dir).join("mods"), &[])?;
        sync_boost(&mc_dir.join(e.dir), e, false, &|_, _| {});
    }

    report(0.8, l!("Rimuovo il profilo dal launcher…", "Removing the profile from the launcher…"));
    for name in [MAIN_PROFILES, STORE_PROFILES] {
        let path = mc_dir.join(name);
        if path.exists() {
            let text = fs::read_to_string(&path).map_err(|e| format!("impossibile leggere {name}: {e}"))?;
            if let Ok(mut root) = serde_json::from_str::<Value>(&text) {
                if remove_launcher_profile(&mut root) {
                    write_atomic(&path, serde_json::to_string_pretty(&root).unwrap().as_bytes())?;
                }
            }
        }
    }

    if let Some(target) = app {
        report(0.9, l!("Rimuovo l'app e le icone…", "Removing the app and icons…"));
        crate::app::remove(target, mc_dir)?;
    }

    report(1.0, l!("Fatto!", "Done!"));
    Ok(lf!(
        "BuzClient è stato disinstallato.\nI tuoi mondi e le impostazioni sono rimasti in {}.",
        "BuzClient has been uninstalled.\nYour worlds and settings are still in {}.",
        mc_dir.join(GAME_DIR_NAME).display()
    ))
}

pub fn is_installed(mc_dir: &Path) -> bool {
    !jars(&mc_dir.join(GAME_DIR_NAME).join("mods"), "buzclient-").is_empty()
}

/// Il profilo per il launcher ufficiale c'è già: reinstallando va tenuto aggiornato.
pub fn has_profile(mc_dir: &Path) -> bool {
    mc_dir.join("versions").join(version_id()).is_dir()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn version_json_gets_our_id() {
        let fabric = json!({"id": "fabric-loader-x", "inheritsFrom": "26.3", "mainClass": "net.fabricmc.loader.impl.launch.knot.KnotClient", "libraries": []});
        let v = make_version_json(fabric, "BuzClient-26.3").unwrap();
        assert_eq!(v["id"], "BuzClient-26.3");
        assert_eq!(v["inheritsFrom"], "26.3");
        assert!(make_version_json(json!({"id": "x"}), "y").is_err());
    }

    #[test]
    fn profile_is_added_without_touching_others() {
        let mut root = json!({"profiles": {"other": {"name": "Vanilla"}}, "settings": {"x": 1}, "version": 3});
        upsert_launcher_profile(&mut root, "BuzClient-26.3", Path::new("C:/mc/buzclient"), "2026-01-01T00:00:00.000Z").unwrap();
        assert_eq!(root["profiles"]["other"]["name"], "Vanilla");
        assert_eq!(root["profiles"]["buzclient"]["lastVersionId"], "BuzClient-26.3");
        assert!(root["profiles"]["buzclient"]["icon"].as_str().unwrap().starts_with("data:image/png;base64,"));
        assert_eq!(root["settings"]["x"], 1);

        // reinstallare mantiene la data di creazione
        upsert_launcher_profile(&mut root, "BuzClient-26.3", Path::new("C:/mc/buzclient"), "2027-01-01T00:00:00.000Z").unwrap();
        assert_eq!(root["profiles"]["buzclient"]["created"], "2026-01-01T00:00:00.000Z");
        assert_eq!(root["profiles"]["buzclient"]["lastUsed"], "2027-01-01T00:00:00.000Z");

        assert!(remove_launcher_profile(&mut root));
        assert!(root["profiles"].get("buzclient").is_none());
        assert!(!remove_launcher_profile(&mut root));
    }

    #[test]
    fn profile_file_can_start_empty_or_broken() {
        let mut root = json!([]);
        upsert_launcher_profile(&mut root, "id", Path::new("g"), "t").unwrap();
        assert!(root["profiles"]["buzclient"].is_object());
        assert_eq!(root["version"], 3);
    }

    #[test]
    fn picks_release_and_validates_file() {
        let versions = json!([
            {"version_type": "beta", "files": [{"primary": true, "url": "https://cdn.modrinth.com/b.jar", "filename": "fabric-api-beta.jar", "hashes": {"sha512": "aa"}}]},
            {"version_type": "release", "files": [{"primary": true, "url": "https://cdn.modrinth.com/r.jar", "filename": "fabric-api-rel.jar", "hashes": {"sha512": "bb"}}]}
        ]);
        let (url, name, sha) = pick_fabric_api(&versions, "x").unwrap();
        assert_eq!((url.as_str(), name.as_str(), sha.as_str()), ("https://cdn.modrinth.com/r.jar", "fabric-api-rel.jar", "bb"));

        let evil = json!([{"version_type": "release", "files": [{"primary": true, "url": "https://evil.example/x.jar", "filename": "x.jar", "hashes": {"sha512": "cc"}}]}]);
        assert!(pick_fabric_api(&evil, "x").is_err());
        let traversal = json!([{"version_type": "release", "files": [{"primary": true, "url": "https://cdn.modrinth.com/x.jar", "filename": "../x.jar", "hashes": {"sha512": "cc"}}]}]);
        assert!(pick_fabric_api(&traversal, "x").is_err());
        assert!(pick_fabric_api(&json!([]), "x").is_err());
    }

    #[test]
    fn dates_are_formatted() {
        assert_eq!(civil_from_days(0), (1970, 1, 1));
        assert_eq!(civil_from_days(20_779), (2026, 11, 22));
        assert_eq!(now_iso().len(), "2026-11-22T00:00:00.000Z".len());
    }

    #[test]
    fn embedded_jar_is_a_zip() {
        assert!(MOD_JAR.starts_with(b"PK"));
        assert!(OLD_MOD_JAR.starts_with(b"PK") && OLD_MOD_JAR != MOD_JAR);
        assert_eq!(edition("1.21.11").dir, "buzclient-1.21.11");
        assert_eq!(edition("nope").mc, MC_VERSION);
        assert!(LEGACY_MOD_JAR.starts_with(b"PK") && !edition("1.8.9").fabric_api);
    }
}

// ------------------------------------------------------------------ mod aggiuntive

/// Simple Voice Chat su Modrinth (di henkelmax): chat vocale nei server che la hanno installata.
const VOICE_CHAT_PROJECT: &str = "9eGKb6K1";
const VOICE_CHAT_PREFIX: &str = "voicechat-";

fn voice_chat_query(mc: &str) -> String {
    format!("https://api.modrinth.com/v2/project/{VOICE_CHAT_PROJECT}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22{mc}%22%5D")
}

/// Vero se esiste Simple Voice Chat per Fabric e quella versione di Minecraft (la 1.8.9 usa Legacy Fabric: no).
pub fn voice_chat_available(edition: &Edition) -> Result<bool, String> {
    if !edition.fabric_api {
        return Ok(false);
    }
    let list = net::get_json(&net::agent(), &voice_chat_query(edition.mc))?;
    Ok(list.as_array().is_some_and(|a| !a.is_empty()))
}

/// Mette o toglie Simple Voice Chat nella cartella mod. Tocca solo i file `voicechat-…`, non le altre mod.
pub fn sync_voice_chat(game_dir: &Path, edition: &Edition, on: bool, report: Report) -> Result<(), String> {
    let mods_dir = game_dir.join("mods");
    let present = jars(&mods_dir, VOICE_CHAT_PREFIX);
    let remove = |keep: Option<&str>| -> Result<(), String> {
        for name in &present {
            if Some(name.as_str()) != keep {
                fs::remove_file(mods_dir.join(name)).map_err(|e| lf!("impossibile togliere {name} (il gioco è aperto?): {e}", "can't remove {name} (is the game open?): {e}"))?;
            }
        }
        Ok(())
    };
    if !on || !edition.fabric_api {
        return remove(None);
    }
    report(0.6, l!("Cerco Simple Voice Chat su Modrinth…", "Looking for Simple Voice Chat on Modrinth…"));
    let versions = match net::get_json(&net::agent(), &voice_chat_query(edition.mc)) {
        Ok(v) => v,
        // senza rete si gioca lo stesso, con quella che c'è già
        Err(_) if !present.is_empty() => return Ok(()),
        Err(e) => return Err(e),
    };
    if versions.as_array().is_none_or(|a| a.is_empty()) {
        return remove(None);
    }
    let (url, filename, sha) = pick_modrinth(&versions, "Simple Voice Chat", edition.mc)?;
    if !filename.to_lowercase().starts_with(VOICE_CHAT_PREFIX) {
        return Err(format!("nome file inatteso: {filename}"));
    }
    if !present.contains(&filename) {
        report(0.7, &format!("Scarico {filename}…"));
        let jar = net::get_bytes(&net::agent(), &url, 64 * 1024 * 1024)?;
        if !net::hex(&Sha512::digest(&jar)).eq_ignore_ascii_case(&sha) {
            return Err(format!("{filename}: hash SHA-512 non corrispondente, download scartato"));
        }
        write_atomic(&mods_dir.join(&filename), &jar)?;
    }
    remove(Some(&filename))
}

/// Mod di ottimizzazione su Modrinth: progetto, nome e inizio del nome del file.
/// Sodium (CaffeineMC) disegna il mondo, Lithium la logica di gioco, ImmediatelyFast HUD e testi.
const BOOST_MODS: [(&str, &str, &str); 3] =
    [("AANobbMI", "Sodium", "sodium-fabric-"), ("gvQqBUqZ", "Lithium", "lithium-fabric-"), ("5ZwdcRci", "ImmediatelyFast", "immediatelyfast-")];
/// Nella cartella di gioco: quali file ha messo BuzClient e quando ha guardato se ce n'è di nuovi.
const BOOST_STATE: &str = "buzclient-boost.json";
const BOOST_EVERY_SECS: u64 = 24 * 3600;

fn unix_now() -> u64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_secs()).unwrap_or(0)
}

/// Mette o toglie le mod di ottimizzazione. Tocca solo i file messi da qui: se il giocatore ha già la sua Sodium resta
/// quella. Un problema (rete, versione che non c'è, file in uso) non deve mai impedire di giocare, quindi non dà errori.
pub fn sync_boost(game_dir: &Path, edition: &Edition, on: bool, report: Report) {
    let mods_dir = game_dir.join("mods");
    let state_path = game_dir.join(BOOST_STATE);
    let state: Value = fs::read(&state_path).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or(Value::Null);
    let mut files = serde_json::Map::new();
    for (id, _, prefix) in BOOST_MODS {
        // il file di stato è modificabile da chiunque: vale solo un nome di jar di quella mod, senza percorsi
        if let Some(name) = state["files"][id].as_str() {
            if jars(&mods_dir, prefix).iter().any(|n| n == name) {
                files.insert(id.into(), json!(name));
            }
        }
    }
    if !on || !edition.fabric_api {
        if state.is_null() {
            return;
        }
        files.retain(|_, name| fs::remove_file(mods_dir.join(name.as_str().unwrap_or_default())).is_err());
        if files.is_empty() {
            let _ = fs::remove_file(&state_path);
        } else {
            // qualcosa era in uso: si riprova la prossima volta
            let _ = write_atomic(&state_path, json!({"checked": 0, "files": files}).to_string().as_bytes());
        }
        return;
    }
    let wanted: Vec<_> = BOOST_MODS.iter().filter(|(id, _, prefix)| files.contains_key(*id) || jars(&mods_dir, prefix).is_empty()).collect();
    let age = unix_now().checked_sub(state["checked"].as_u64().unwrap_or(0));
    if wanted.iter().all(|(id, ..)| files.contains_key(*id)) && age.is_some_and(|a| a < BOOST_EVERY_SECS) {
        return;
    }
    report(0.8, l!("Preparo le mod di ottimizzazione…", "Preparing the performance mods…"));
    // insieme: così il primo avvio aspetta la più lenta, non la somma
    let results: Vec<_> = std::thread::scope(|scope| {
        let running: Vec<_> = wanted
            .iter()
            .map(|(id, name, prefix)| {
                let old = files.get(*id).and_then(|v| v.as_str()).map(str::to_string);
                let mods_dir = &mods_dir;
                scope.spawn(move || (*id, boost_mod(mods_dir, edition.mc, id, name, prefix, old.as_deref())))
            })
            .collect();
        running.into_iter().filter_map(|t| t.join().ok()).collect()
    });
    let mut all_ok = true;
    for (id, result) in results {
        match result {
            Ok(Some(name)) => {
                files.insert(id.into(), json!(name));
            }
            Ok(None) => {}
            Err(e) => {
                all_ok = false;
                eprintln!("mod di ottimizzazione {id}: {e}");
            }
        }
    }
    let checked = if all_ok { unix_now() } else { 0 };
    let _ = fs::create_dir_all(game_dir).map_err(|e| e.to_string()).and_then(|_| write_atomic(&state_path, json!({"checked": checked, "files": files}).to_string().as_bytes()));
}

/// Scarica l'ultima versione di una mod, se non c'è già. Restituisce il file da usare, None se per questa versione non esiste.
fn boost_mod(mods_dir: &Path, mc: &str, id: &str, name: &str, prefix: &str, old: Option<&str>) -> Result<Option<String>, String> {
    let agent = net::agent();
    let query = format!("https://api.modrinth.com/v2/project/{id}/version?loaders=%5B%22fabric%22%5D&game_versions=%5B%22{mc}%22%5D");
    let versions = net::get_json(&agent, &query)?;
    // solo versioni definitive: una beta che fa chiudere il gioco è peggio di qualche FPS in meno
    let stable: Vec<Value> = versions.as_array().ok_or("risposta Modrinth non valida")?.iter().filter(|v| v["version_type"] == "release").cloned().collect();
    if stable.is_empty() {
        return Ok(old.map(str::to_string));
    }
    let (url, filename, sha) = pick_modrinth(&Value::Array(stable), name, mc)?;
    if !filename.to_lowercase().starts_with(prefix) {
        return Err(format!("nome file inatteso: {filename}"));
    }
    if old == Some(filename.as_str()) {
        return Ok(Some(filename));
    }
    let jar = net::get_bytes(&agent, &url, 64 * 1024 * 1024)?;
    if !net::hex(&Sha512::digest(&jar)).eq_ignore_ascii_case(&sha) {
        return Err(format!("{filename}: hash SHA-512 non corrispondente, download scartato"));
    }
    // prima via la vecchia: due copie della stessa mod non fanno partire il gioco
    if let Some(old) = old {
        fs::remove_file(mods_dir.join(old)).map_err(|e| format!("{old}: {e}"))?;
    }
    write_atomic(&mods_dir.join(&filename), &jar)?;
    Ok(Some(filename))
}

#[cfg(test)]
mod boost_tests {
    use super::*;

    fn dir(name: &str) -> PathBuf {
        let d = std::env::temp_dir().join(format!("buz-boost-{name}-{}", std::process::id()));
        let _ = fs::remove_dir_all(&d);
        fs::create_dir_all(d.join("mods")).unwrap();
        d
    }

    #[test]
    fn turning_off_removes_only_our_files() {
        let d = dir("off");
        let mods = d.join("mods");
        for f in ["sodium-fabric-1.jar", "lithium-fabric-mine.jar", "altra.jar"] {
            fs::write(mods.join(f), b"x").unwrap();
        }
        fs::write(d.join("fuori.jar"), b"x").unwrap();
        // percorsi strani nel file di stato non devono far cancellare altro
        fs::write(d.join(BOOST_STATE), json!({"checked": 1, "files": {"AANobbMI": "sodium-fabric-1.jar", "gvQqBUqZ": "../fuori.jar", "5ZwdcRci": "altra.jar"}}).to_string()).unwrap();
        sync_boost(&d, &EDITIONS[0], false, &|_, _| {});
        assert!(!mods.join("sodium-fabric-1.jar").exists());
        assert!(mods.join("lithium-fabric-mine.jar").exists() && mods.join("altra.jar").exists() && d.join("fuori.jar").exists());
        assert!(!d.join(BOOST_STATE).exists());
        let _ = fs::remove_dir_all(d);
    }

    #[test]
    fn keeps_the_players_own_mods() {
        let d = dir("own");
        for f in ["sodium-fabric-mia.jar", "lithium-fabric-mia.jar", "ImmediatelyFast-Fabric-mia.jar"] {
            fs::write(d.join("mods").join(f), b"x").unwrap();
        }
        sync_boost(&d, &EDITIONS[0], true, &|_, _| {});
        assert_eq!(fs::read_dir(d.join("mods")).unwrap().count(), 3);
        // la 1.8.9 non ha queste mod
        sync_boost(&d, &EDITIONS[2], true, &|_, _| {});
        assert_eq!(fs::read_dir(d.join("mods")).unwrap().count(), 3);
        let _ = fs::remove_dir_all(d);
    }

    /// Scarica davvero da Modrinth: `cargo test -- --ignored boost`.
    #[test]
    #[ignore]
    fn boost_downloads_and_removes() {
        // BUZ_BOOST_KEEP=<cartella>: lascia lì le mod, per provarle nel gioco
        let keep = std::env::var_os("BUZ_BOOST_KEEP").map(PathBuf::from);
        for ed in &EDITIONS[..2] {
            let d = keep.as_ref().map(|k| k.join(ed.mc)).unwrap_or_else(|| dir(ed.mc));
            fs::create_dir_all(d.join("mods")).unwrap();
            sync_boost(&d, ed, true, &|_, _| {});
            for (_, name, prefix) in BOOST_MODS {
                assert_eq!(jars(&d.join("mods"), prefix).len(), 1, "{name} {}", ed.mc);
            }
            if keep.is_none() {
                // la seconda volta non deve più usare la rete
                let t = std::time::Instant::now();
                sync_boost(&d, ed, true, &|_, _| {});
                assert!(t.elapsed().as_millis() < 50);
                sync_boost(&d, ed, false, &|_, _| {});
                assert_eq!(fs::read_dir(d.join("mods")).unwrap().count(), 0);
                let _ = fs::remove_dir_all(d);
            }
        }
    }
}

#[cfg(test)]
mod voice_tests {
    use super::*;

    /// Scarica davvero da Modrinth: `cargo test -- --ignored voice_chat`.
    #[test]
    #[ignore]
    fn voice_chat_downloads_and_removes() {
        let dir = std::env::temp_dir().join(format!("buz-voice-{}", std::process::id()));
        fs::create_dir_all(dir.join("mods")).unwrap();
        fs::write(dir.join("mods").join("sodium.jar"), b"x").unwrap();
        let ed = &EDITIONS[1];
        assert!(voice_chat_available(ed).unwrap());
        sync_voice_chat(&dir, ed, true, &|_, _| {}).unwrap();
        assert_eq!(jars(&dir.join("mods"), VOICE_CHAT_PREFIX).len(), 1);
        sync_voice_chat(&dir, ed, false, &|_, _| {}).unwrap();
        assert!(jars(&dir.join("mods"), VOICE_CHAT_PREFIX).is_empty());
        assert!(dir.join("mods").join("sodium.jar").exists());
        assert!(!voice_chat_available(&EDITIONS[2]).unwrap());
        let _ = fs::remove_dir_all(dir);
    }
}

//! Minecraft vero e proprio: scarica dai server ufficiali i file del gioco, il Java giusto e Fabric, poi lo avvia.

use crate::install::LOADER_VERSION;
use crate::net::{self, Download, get_json, write_atomic};
use serde_json::Value;
use std::collections::{HashMap, HashSet};
use std::fs;
use std::os::windows::process::CommandExt;
use std::path::{Component, Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::sync::atomic::AtomicBool;

const VERSIONS: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
const JAVA: &str = "https://launchermeta.mojang.com/v1/products/java-runtime/2ec0cc96c44e5a76b9c8b7c39df7210883d12871/all.json";
const ASSETS: &str = "https://resources.download.minecraft.net";
/// Da dove possono arrivare le librerie: Mojang, Fabric e Legacy Fabric (per la 1.8.9).
const TRUSTED: [&str; 3] = ["https://libraries.minecraft.net/", "https://maven.fabricmc.net/", "https://maven.legacyfabric.net/"];

/// Chi gioca: arriva solo da un login Microsoft con una copia di Minecraft.
pub struct Player {
    pub name: String,
    pub uuid: String,
    pub token: String,
    /// Server in cui entrare appena il gioco è pronto (quello di un amico), o None.
    pub server: Option<String>,
}

pub struct Ready {
    java: PathBuf,
    classpath: Vec<PathBuf>,
    main_class: String,
    jvm_args: Vec<String>,
    game_args: Vec<String>,
    asset_index: String,
    version_type: String,
    root: PathBuf,
    mc: String,
    natives: PathBuf,
    /// Versione principale di Java (21 per la 1.21, 25 per le nuove).
    java_major: u64,
}

/// Percorso dentro `base`, rifiutando quelli che ne uscirebbero.
fn inside(base: &Path, rel: &str) -> Result<PathBuf, String> {
    let p = Path::new(rel);
    if rel.is_empty() || p.components().any(|c| !matches!(c, Component::Normal(_))) {
        return Err(format!("percorso sospetto: {rel}"));
    }
    Ok(base.join(p))
}

fn text<'a>(v: &'a Value, pointer: &str) -> Result<&'a str, String> {
    v.pointer(pointer).and_then(Value::as_str).ok_or_else(|| lf!("dati incompleti dai server di Minecraft ({pointer})", "incomplete data from Minecraft's servers ({pointer})"))
}

/// Dice se una voce vale per Windows a 64 bit; le funzioni facoltative (demo, risoluzione…) restano spente.
fn allowed(entry: &Value) -> bool {
    let Some(rules) = entry["rules"].as_array() else { return true };
    let mut ok = false;
    for r in rules {
        let os = &r["os"];
        let matches = r.get("features").is_none()
            && os["name"].as_str().is_none_or(|n| n == "windows")
            && os["arch"].as_str().is_none_or(|a| a == "x86_64");
        if matches {
            ok = r["action"] == "allow";
        }
    }
    ok
}

fn arguments(list: &Value, out: &mut Vec<String>) {
    for a in list.as_array().into_iter().flatten() {
        match a {
            Value::String(s) => out.push(s.clone()),
            o if allowed(o) => match &o["value"] {
                Value::String(s) => out.push(s.clone()),
                v => out.extend(v.as_array().into_iter().flatten().filter_map(Value::as_str).map(String::from)),
            },
            _ => {}
        }
    }
}

/// "gruppo:nome:versione[:variante]" nel percorso usato dai depositi Maven.
fn maven_path(name: &str) -> Result<String, String> {
    let p: Vec<&str> = name.split(':').collect();
    if p.len() < 3 {
        return Err(format!("libreria non valida: {name}"));
    }
    let tail = p.get(3).map(|c| format!("-{c}")).unwrap_or_default();
    Ok(format!("{}/{}/{}/{}-{}{tail}.jar", p[0].replace('.', "/"), p[1], p[2], p[1], p[2]))
}

/// Librerie di Fabric più quelle di Minecraft; a parità di nome vince Fabric.
fn libraries(vanilla: &Value, fabric: &Value, root: &Path) -> Result<Vec<Download>, String> {
    let mut out = Vec::new();
    let mut seen = HashSet::new();
    for lib in [fabric, vanilla].iter().flat_map(|v| v["libraries"].as_array().into_iter().flatten()) {
        let name = text(lib, "/name")?;
        // l'exe è x64 e il Java che scarica pure: le librerie native per ARM e x86 non servono
        if !allowed(lib) || name.ends_with("natives-windows-arm64") || name.ends_with("natives-windows-x86") {
            continue;
        }
        let key: Vec<&str> = name.split(':').enumerate().filter(|(i, _)| *i != 2).map(|(_, s)| s).collect();
        if !seen.insert(key.join(":")) {
            continue;
        }
        let artifact = &lib["downloads"]["artifact"];
        // le librerie solo native (LWJGL 2) non hanno un jar per il classpath: le prende `natives`
        if lib["natives"].is_object() && !artifact.is_object() {
            continue;
        }
        let (rel, url, meta) = if artifact.is_object() {
            (text(artifact, "/path")?.to_string(), text(artifact, "/url")?.to_string(), artifact)
        } else {
            let rel = maven_path(name)?;
            let url = format!("{}/{rel}", text(lib, "/url")?.trim_end_matches('/'));
            (rel, url, lib)
        };
        if !TRUSTED.iter().any(|t| url.starts_with(t)) {
            return Err(format!("indirizzo inatteso per {name}: {url}"));
        }
        out.push(Download {
            url,
            path: inside(&root.join("libraries"), &rel)?,
            sha1: text(meta, "/sha1")?.to_string(),
            size: meta["size"].as_u64().unwrap_or(0),
        });
    }
    Ok(out)
}

/// Le librerie native delle versioni vecchie (LWJGL 2): arrivano in un jar da estrarre prima di avviare il gioco.
/// Come per le altre librerie, a parità di nome vince quella di Fabric (Legacy Fabric ha un suo LWJGL).
fn natives(agent: &ureq::Agent, vanilla: &Value, fabric: &Value, root: &Path) -> Result<Vec<Download>, String> {
    let mut out = Vec::new();
    let mut seen = HashSet::new();
    for lib in [fabric, vanilla].iter().flat_map(|v| v["libraries"].as_array().into_iter().flatten()) {
        let name = text(lib, "/name")?;
        let key: Vec<&str> = name.split(':').enumerate().filter(|(i, _)| *i != 2).map(|(_, s)| s).collect();
        if !seen.insert(key.join(":")) || !allowed(lib) {
            continue;
        }
        let Some(classifier) = lib["natives"]["windows"].as_str() else { continue };
        let classifier = classifier.replace("${arch}", "64");
        let file = &lib["downloads"]["classifiers"][&classifier];
        let (rel, url, sha1, size) = if file.is_object() {
            (text(file, "/path")?.to_string(), text(file, "/url")?.to_string(), text(file, "/sha1")?.to_string(), file["size"].as_u64().unwrap_or(0))
        } else {
            let rel = maven_path(&format!("{name}:{classifier}"))?;
            let url = format!("{}/{rel}", text(lib, "/url")?.trim_end_matches('/'));
            let sha1 = net::get_text(agent, &format!("{url}.sha1"))?.split_whitespace().next().unwrap_or_default().to_string();
            (rel, url, sha1, 0)
        };
        if !TRUSTED.iter().any(|t| url.starts_with(t)) {
            return Err(format!("indirizzo inatteso per le librerie native: {url}"));
        }
        out.push(Download { url, path: inside(&root.join("libraries"), &rel)?, sha1, size });
    }
    Ok(out)
}

/// Estrae i jar delle librerie native in `dir` con il tar di Windows (legge anche gli zip). Le cartelle META-INF non servono.
fn extract_natives(jars: &[Download], dir: &Path) -> Result<(), String> {
    let marker = dir.join(".pronto");
    let want: String = jars.iter().map(|j| j.sha1.as_str()).collect::<Vec<_>>().join(",");
    if fs::read_to_string(&marker).ok().as_deref() == Some(want.as_str()) {
        return Ok(());
    }
    let _ = fs::remove_dir_all(dir);
    fs::create_dir_all(dir).map_err(|e| lf!("impossibile preparare le librerie native: {e}", "can't prepare native libraries: {e}"))?;
    let tar = std::env::var_os("SystemRoot").map(PathBuf::from).unwrap_or_else(|| PathBuf::from(r"C:\Windows")).join("System32").join("tar.exe");
    for j in jars {
        let ok = Command::new(&tar)
            .arg("-xf")
            .arg(&j.path)
            .arg("-C")
            .arg(dir)
            .args(["--exclude", "META-INF"])
            .creation_flags(0x0800_0000) // nessuna finestra nera
            .status()
            .is_ok_and(|s| s.success());
        if !ok {
            return Err("impossibile estrarre le librerie native del gioco".into());
        }
    }
    write_atomic(&marker, want.as_bytes())
}

/// Legge un JSON già salvato; se manca o va rifatto lo scarica. Così dopo la prima volta si parte anche a server spenti.
fn cached(path: &Path, refresh: bool, fetch: impl FnOnce() -> Result<Value, String>) -> Result<Value, String> {
    if !refresh && let Some(v) = fs::read(path).ok().and_then(|b| serde_json::from_slice(&b).ok()) {
        return Ok(v);
    }
    let v = fetch()?;
    write_atomic(path, v.to_string().as_bytes())?;
    Ok(v)
}

fn checked_json(agent: &ureq::Agent, at: &Value) -> Result<Value, String> {
    let (url, sha1) = (text(at, "/url")?, text(at, "/sha1")?);
    let body = net::get_bytes(agent, url, 16 * 1024 * 1024)?;
    let mut h = crate::win::Sha1::new()?;
    h.update(&body);
    if !h.finish().eq_ignore_ascii_case(sha1) {
        return Err(lf!("{url} è arrivato danneggiato", "{url} arrived damaged"));
    }
    serde_json::from_slice(&body).map_err(|e| format!("JSON non valido da {url}: {e}"))
}

/// Prepara tutto sotto `root`. Con `repair` ricontrolla ogni file da cima a fondo.
pub fn prepare(root: &Path, mc: &str, loader_meta: &str, repair: bool, cancel: &AtomicBool, report: &dyn Fn(f32, &str)) -> Result<Ready, String> {
    let agent = net::agent();
    let meta = root.join("versions");
    report(0.0, if repair { l!("Ricontrollo tutti i file…", "Rechecking all files…") } else { l!("Controllo i file del gioco…", "Checking the game files…") });

    let vanilla = cached(&meta.join(format!("{mc}.json")), repair, || {
        let list = get_json(&agent, VERSIONS)?;
        let v = list["versions"].as_array().into_iter().flatten().find(|v| v["id"] == mc);
        checked_json(&agent, v.ok_or_else(|| lf!("Minecraft {mc} non trovato", "Minecraft {mc} not found"))?)
    })?;
    let fabric = cached(&meta.join(format!("fabric-{LOADER_VERSION}-{mc}.json")), repair, || {
        let mut f = get_json(&agent, &format!("{loader_meta}/v2/versions/loader/{mc}/{LOADER_VERSION}/profile/json"))?;
        // Fabric Loader arriva senza impronta nel profilo: la pubblica il deposito accanto al file
        for lib in f["libraries"].as_array_mut().into_iter().flatten() {
            // le librerie solo native non hanno il jar principale: l'impronta del loro jar la cerca `natives`
            if lib["sha1"].is_null() && !lib["natives"].is_object() {
                let url = format!("{}/{}.sha1", text(lib, "/url")?.trim_end_matches('/'), maven_path(text(lib, "/name")?)?);
                let sum = net::get_text(&agent, &url)?.split_whitespace().next().unwrap_or_default().to_string();
                lib["sha1"] = Value::String(sum);
            }
        }
        Ok(f)
    })?;
    let asset_index = text(&vanilla, "/assetIndex/id")?.to_string();
    let index_path = inside(&root.join("assets").join("indexes"), &format!("{asset_index}.json"))?;
    let index = cached(&index_path, repair, || checked_json(&agent, &vanilla["assetIndex"]))?;
    // BuzClient usa Java 21 anche per le versioni vecchie (la 1.8.9 chiederebbe Java 8): i cosmetici sono codice comune
    let wanted = vanilla["javaVersion"]["majorVersion"].as_u64().unwrap_or(21);
    let component = if wanted < 21 {
        "java-runtime-delta".to_string()
    } else {
        text(&vanilla, "/javaVersion/component")?.to_string()
    };
    let java_dir = inside(&root.join("java"), &component)?;
    let java = cached(&meta.join(format!("{component}.json")), repair, || {
        let all = get_json(&agent, JAVA)?;
        let manifest = &all["windows-x64"][&component][0]["manifest"];
        if manifest.is_null() {
            return Err(format!("Java {component} non disponibile per Windows"));
        }
        checked_json(&agent, manifest)
    })?;

    let mut files = libraries(&vanilla, &fabric, root)?;
    files.push(Download {
        url: text(&vanilla, "/downloads/client/url")?.into(),
        path: meta.join(format!("{mc}.jar")),
        sha1: text(&vanilla, "/downloads/client/sha1")?.into(),
        size: vanilla["downloads"]["client"]["size"].as_u64().unwrap_or(0),
    });
    let classpath = files.iter().map(|f| f.path.clone()).collect();
    // l'elenco si salva come gli altri JSON, così senza internet si parte lo stesso
    let native_list = cached(&meta.join(format!("natives-{LOADER_VERSION}-{mc}.json")), repair, || {
        let list = natives(&agent, &vanilla, &fabric, root)?;
        Ok(Value::Array(list.iter().map(|d| serde_json::json!({"url": d.url, "path": d.path, "sha1": d.sha1, "size": d.size})).collect()))
    })?;
    let mut native_jars = Vec::new();
    for d in native_list.as_array().into_iter().flatten() {
        let url = text(d, "/url")?;
        if !TRUSTED.iter().any(|t| url.starts_with(t)) {
            return Err(format!("indirizzo inatteso per le librerie native: {url}"));
        }
        let rel = Path::new(text(d, "/path")?).strip_prefix(root.join("libraries")).map_err(|_| "elenco delle librerie native non valido".to_string())?;
        native_jars.push(Download {
            url: url.into(),
            path: inside(&root.join("libraries"), &rel.to_string_lossy())?,
            sha1: text(d, "/sha1")?.into(),
            size: d["size"].as_u64().unwrap_or(0),
        });
    }
    files.extend(native_jars.iter().cloned());
    for (rel, f) in java["files"].as_object().into_iter().flatten() {
        if f["type"] == "file" {
            files.push(Download {
                url: text(f, "/downloads/raw/url")?.into(),
                path: inside(&java_dir, rel)?,
                sha1: text(f, "/downloads/raw/sha1")?.into(),
                size: f["downloads"]["raw"]["size"].as_u64().unwrap_or(0),
            });
        }
    }
    let objects = root.join("assets").join("objects");
    for o in index["objects"].as_object().into_iter().flatten().map(|(_, o)| o) {
        let hash = text(o, "/hash")?;
        if hash.len() != 40 || !hash.bytes().all(|b| b.is_ascii_hexdigit()) {
            return Err("elenco delle risorse non valido".into());
        }
        files.push(Download {
            url: format!("{ASSETS}/{}/{hash}", &hash[..2]),
            path: objects.join(&hash[..2]).join(hash),
            sha1: hash.into(),
            size: o["size"].as_u64().unwrap_or(0),
        });
    }

    net::download_all(&agent, &files, repair, cancel, &|done, total| {
        report(done as f32 / total as f32, &format!("Scarico Minecraft {mc}: {} di {} MB", done >> 20, (total >> 20).max(1)));
    })?;

    let natives_dir = if native_jars.is_empty() { root.join("natives") } else { root.join("natives").join(mc) };
    if !native_jars.is_empty() {
        extract_natives(&native_jars, &natives_dir)?;
    }

    let mut jvm_args = Vec::new();
    let mut game_args = Vec::new();
    // fino alla 1.12 gli argomenti erano una riga sola e quelli di Java li metteva il launcher
    if let Some(line) = vanilla["minecraftArguments"].as_str() {
        jvm_args.extend(["-Djava.library.path=${natives_directory}".to_string(), "-cp".into(), "${classpath}".into()]);
        game_args.extend(line.split_whitespace().map(String::from));
    }
    for v in [&vanilla, &fabric] {
        arguments(&v["arguments"]["jvm"], &mut jvm_args);
        arguments(&v["arguments"]["game"], &mut game_args);
    }
    Ok(Ready {
        java: java_dir.join("bin").join("javaw.exe"),
        classpath,
        main_class: text(&fabric, "/mainClass")?.into(),
        jvm_args,
        game_args,
        asset_index,
        version_type: text(&vanilla, "/type")?.into(),
        root: root.into(),
        mc: mc.into(),
        natives: natives_dir,
        java_major: wanted.max(21),
    })
}

impl Ready {
    fn command_line(&self, player: &Player, game_dir: &Path, memory_mb: u64) -> Vec<String> {
        let path = |p: &Path| p.to_string_lossy().into_owned();
        let classpath = self.classpath.iter().map(|p| path(p)).collect::<Vec<_>>().join(";");
        let values: HashMap<&str, String> = HashMap::from([
            ("auth_player_name", player.name.clone()),
            ("version_name", format!("BuzClient-{}", self.mc)),
            ("game_directory", path(game_dir)),
            ("assets_root", path(&self.root.join("assets"))),
            ("assets_index_name", self.asset_index.clone()),
            ("auth_uuid", player.uuid.clone()),
            ("auth_access_token", player.token.clone()),
            ("version_type", self.version_type.clone()),
            ("natives_directory", path(&self.natives)),
            ("user_properties", "{}".into()),
            ("user_type", "msa".into()),
            ("launcher_name", "BuzClient".into()),
            ("launcher_version", env!("BUZ_MOD_VERSION").into()),
            ("classpath", classpath),
        ]);
        let mut out = vec![
            format!("-Xms{}M", memory_mb.min(2048)),
            format!("-Xmx{memory_mb}M"),
            // come il launcher ufficiale su Windows 10 e successivi
            "-XX:+UseStringDeduplication".into(),
        ];
        // ZGC c'è solo da Java 15: il Java 8 della 1.8.9 non partirebbe
        out.push(if self.java_major >= 17 { "-XX:+UseZGC" } else { "-XX:+UseG1GC" }.into());
        // Java 21 (quello della 1.21) non conosce questa opzione e non partirebbe
        if self.java_major >= 25 {
            out.push("-XX:+UseCompactObjectHeaders".into());
        }
        out.extend(self.jvm_args.iter().map(|a| fill(a, &values)));
        out.push(self.main_class.clone());
        out.extend(self.game_args.iter().map(|a| fill(a, &values)));
        if let Some(server) = &player.server {
            out.extend(join_args(&self.mc, server));
        }
        out
    }

    pub fn launch(&self, player: &Player, game_dir: &Path, memory_mb: u64, log: &Path) -> Result<Child, String> {
        fs::create_dir_all(game_dir).map_err(|e| lf!("impossibile creare {}: {e}", "can't create {}: {e}", game_dir.display()))?;
        for d in ["java", "jna", "lwjgl", "netty"] {
            fs::create_dir_all(self.root.join("natives").join(d)).map_err(|e| lf!("impossibile preparare le librerie: {e}", "can't prepare libraries: {e}"))?;
        }
        let out = fs::File::create(log).map_err(|e| lf!("impossibile scrivere {}: {e}", "can't write {}: {e}", log.display()))?;
        let err = out.try_clone().map_err(|e| e.to_string())?;
        Command::new(&self.java)
            .args(self.command_line(player, game_dir, memory_mb))
            .current_dir(game_dir)
            // opzioni lasciate in giro da altri programmi non devono cambiare il gioco
            .env_remove("_JAVA_OPTIONS")
            .env_remove("JAVA_TOOL_OPTIONS")
            .env_remove("JDK_JAVA_OPTIONS")
            .stdin(Stdio::null())
            .stdout(out)
            .stderr(err)
            .creation_flags(0x0000_0200) // gruppo a sé: chiudere il launcher non chiude il gioco
            .spawn()
            .map_err(|e| lf!("impossibile avviare Java: {e}", "can't start Java: {e}"))
    }
}

/// Argomenti per entrare subito in un server: la 1.8.9 vuole host e porta separati, le altre "Quick Play".
pub fn join_args(mc: &str, server: &str) -> Vec<String> {
    if mc != "1.8.9" {
        return vec!["--quickPlayMultiplayer".into(), server.into()];
    }
    // "[::1]:25565", "host:25565" o solo "host"
    let (host, port) = match server.rsplit_once(':') {
        Some((h, p)) if p.parse::<u16>().is_ok() && (!h.contains(':') || h.ends_with(']')) => (h.trim_matches(['[', ']']), p),
        _ => (server, "25565"),
    };
    vec!["--server".into(), host.into(), "--port".into(), port.into()]
}

/// Sostituisce i segnaposto una volta sola: i valori non vengono mai reinterpretati.
fn fill(arg: &str, values: &HashMap<&str, String>) -> String {
    let mut out = String::new();
    let mut rest = arg;
    while let Some(i) = rest.find("${") {
        let Some(len) = rest[i..].find('}') else { break };
        out.push_str(&rest[..i]);
        out.push_str(values.get(&rest[i + 2..i + len]).map_or("", String::as_str));
        rest = &rest[i + len + 1..];
    }
    out + rest
}

#[cfg(test)]
mod tests {
    #[test]
    fn joining_a_server_uses_the_right_arguments() {
        assert_eq!(super::join_args("26.3", "play.example.net"), ["--quickPlayMultiplayer", "play.example.net"]);
        assert_eq!(super::join_args("1.8.9", "play.example.net:25570"), ["--server", "play.example.net", "--port", "25570"]);
        assert_eq!(super::join_args("1.8.9", "mc.example.org"), ["--server", "mc.example.org", "--port", "25565"]);
    }

    use super::*;
    use serde_json::json;

    #[test]
    fn rules_pick_windows_x64_and_skip_features() {
        assert!(allowed(&json!({})));
        assert!(allowed(&json!({"rules": [{"action": "allow", "os": {"name": "windows"}}]})));
        assert!(!allowed(&json!({"rules": [{"action": "allow", "os": {"name": "osx"}}]})));
        assert!(!allowed(&json!({"rules": [{"action": "allow"}, {"action": "disallow", "os": {"name": "windows"}}]})));
        assert!(!allowed(&json!({"rules": [{"action": "allow", "features": {"is_demo_user": true}}]})));
        assert!(!allowed(&json!({"rules": [{"action": "allow", "os": {"arch": "x86"}}]})));
    }

    #[test]
    fn fabric_wins_over_vanilla_and_strange_sources_are_refused() {
        let lib = |name: &str, path: &str| json!({"name": name, "downloads": {"artifact": {"path": path, "url": format!("https://libraries.minecraft.net/{path}"), "sha1": "x", "size": 1}}});
        let vanilla = json!({"libraries": [lib("org.ow2.asm:asm:9.1", "a/old.jar"), lib("org.lwjgl:lwjgl:3:natives-windows", "l/w.jar"), lib("org.lwjgl:lwjgl:3", "l/l.jar")]});
        let fabric = json!({"libraries": [{"name": "org.ow2.asm:asm:9.10", "url": "https://maven.fabricmc.net/", "sha1": "y"}]});
        let libs = libraries(&vanilla, &fabric, Path::new("r")).unwrap();
        assert_eq!(libs.len(), 3);
        assert_eq!(libs[0].url, "https://maven.fabricmc.net/org/ow2/asm/asm/9.10/asm-9.10.jar");
        let evil = json!({"libraries": [{"name": "a:b:1", "url": "https://evil.example/", "sha1": "y"}]});
        assert!(libraries(&evil, &fabric, Path::new("r")).is_err());
    }

    #[test]
    fn paths_cannot_escape() {
        assert!(inside(Path::new("r"), "bin/java.exe").is_ok());
        for bad in ["../x", "a/../../x", "/x", "C:/x", "C:x", ""] {
            assert!(inside(Path::new("r"), bad).is_err(), "{bad}");
        }
    }

    #[test]
    fn placeholders_are_filled_once() {
        let v = HashMap::from([("a", "${b}".to_string()), ("b", "no".to_string())]);
        assert_eq!(fill("x${a}y${zz}z", &v), "x${b}yz");
    }

    /// Scarica davvero tutto e avvia il gioco in modalità demo (quella prevista da Mojang per chi non ha comprato il gioco).
    /// `BUZ_TEST_ROOT=cartella cargo test --release real_game -- --ignored --nocapture`
    #[test]
    #[ignore]
    fn real_game_starts() {
        let root = PathBuf::from(std::env::var("BUZ_TEST_ROOT").unwrap());
        let started = std::time::Instant::now();
        let last = std::cell::Cell::new(-1);
        let repair = std::env::var("BUZ_TEST_REPAIR").is_ok();
        let edition = crate::install::edition(&std::env::var("BUZ_TEST_MC").unwrap_or_default());
        let mut ready = prepare(&root.join("data"), edition.mc, edition.loader_meta, repair, &AtomicBool::new(false), &|f, m| {
            if (f * 10.0) as i32 != last.replace((f * 10.0) as i32) {
                println!("{:>5.1}s {m}", started.elapsed().as_secs_f32());
            }
        })
        .unwrap();
        println!("pronto in {:.1}s", started.elapsed().as_secs_f32());
        let game = root.join(edition.dir);
        crate::install::prepare_game_dir(&game, edition, false, &|_, m| println!("{m}")).unwrap();
        ready.game_args.push("--demo".into());
        if std::env::var("BUZ_TEST_OFFLINE").is_ok() {
            // con un elenco di indirizzi vuoto Java non trova nessun sito, come senza internet
            let hosts = root.join("hosts-vuoto");
            fs::write(&hosts, "127.0.0.1 localhost\n").unwrap();
            ready.jvm_args.push(format!("-Djdk.net.hosts.file={}", hosts.display()));
        }
        let player = Player { name: "BuzTest".into(), uuid: "0".repeat(32), token: "0".into(), server: None };
        let log = root.join("game.log");
        let mut child = ready.launch(&player, &game, 3072, &log).unwrap();
        std::thread::sleep(std::time::Duration::from_secs(std::env::var("BUZ_TEST_SECS").ok().and_then(|s| s.parse().ok()).unwrap_or(45)));
        let alive = child.try_wait().unwrap();
        let _ = child.kill();
        let text = fs::read_to_string(&log).unwrap();
        println!("{text}");
        assert!(alive.is_none(), "il gioco si è chiuso: {alive:?}");
        assert!(text.to_lowercase().contains("buzclient"));
    }
}

//! Server e impostazioni condivisi tra le versioni di Minecraft: prima di avviare una versione si prendono
//! la lista dei server e le impostazioni comuni dalla versione usata per ultima.

use std::fs;
use std::path::{Path, PathBuf};
use std::time::SystemTime;

/// Le impostazioni che hanno lo stesso significato in 1.8.9 e nelle versioni nuove. I tasti no: hanno codici diversi.
const SHARED: &[&str] = &[
    "fov",
    "mouseSensitivity",
    "invertYMouse",
    "gamma",
    "renderDistance",
    "guiScale",
    "maxFps",
    "lang",
    "chatScale",
    "soundCategory_master",
    "soundCategory_music",
    "soundCategory_record",
    "soundCategory_weather",
    "soundCategory_block",
    "soundCategory_hostile",
    "soundCategory_neutral",
    "soundCategory_player",
    "soundCategory_ambient",
];

fn modified(path: &Path) -> Option<SystemTime> {
    fs::metadata(path).and_then(|m| m.modified()).ok()
}

/// Il file `name` cambiato più di recente nelle altre cartelle, se è più nuovo di quello di `target`.
fn newest_other(target: &Path, others: &[PathBuf], name: &str) -> Option<PathBuf> {
    let mine = modified(&target.join(name));
    others
        .iter()
        .filter(|d| d.as_path() != target)
        .filter_map(|d| modified(&d.join(name)).map(|t| (t, d.join(name))))
        .max_by_key(|(t, _)| *t)
        .filter(|(t, _)| mine.is_none_or(|m| *t > m))
        .map(|(_, p)| p)
}

/// Porta in `target` (la cartella della versione che sta per partire) server e impostazioni comuni delle altre.
/// `legacy` dice se la versione che parte è la 1.8.9, che scrive la lingua in un altro modo.
pub fn sync(target: &Path, all: &[PathBuf], legacy: bool) {
    if let Some(src) = newest_other(target, all, "servers.dat") {
        if let Ok(data) = fs::read(&src) {
            let _ = crate::net::write_atomic(&target.join("servers.dat"), &data);
        }
    }
    if let Some(src) = newest_other(target, all, "options.txt") {
        let (Ok(from), Ok(to)) = (fs::read_to_string(&src), fs::read_to_string(target.join("options.txt")).or_else(|_| Ok::<_, ()>(String::new()))) else {
            return;
        };
        let merged = merge_options(&from, &to, legacy);
        if merged != to {
            let _ = crate::net::write_atomic(&target.join("options.txt"), merged.as_bytes());
        }
    }
}

/// `to` con i valori comuni presi da `from`; le altre righe restano come sono.
fn merge_options(from: &str, to: &str, legacy: bool) -> String {
    let value = |text: &str, key: &str| text.lines().find_map(|l| l.strip_prefix(key).and_then(|r| r.strip_prefix(':')).map(str::to_string));
    let mut out: Vec<String> = to.lines().map(str::to_string).collect();
    for key in SHARED {
        let Some(mut v) = value(from, key) else { continue };
        if *key == "lang" {
            v = fix_lang(&v, legacy);
        }
        if *key == "renderDistance" && legacy {
            v = v.parse::<u32>().map(|d| d.min(16).to_string()).unwrap_or(v);
        }
        let line = format!("{key}:{v}");
        match out.iter_mut().find(|l| l.split(':').next() == Some(*key)) {
            Some(l) => *l = line,
            None => out.push(line),
        }
    }
    let mut s = out.join("\n");
    s.push('\n');
    s
}

/// La 1.8.9 scrive la lingua come `it_IT`, le versioni nuove come `it_it`.
fn fix_lang(v: &str, legacy: bool) -> String {
    match v.split_once('_') {
        Some((a, b)) if legacy => format!("{}_{}", a.to_lowercase(), b.to_uppercase()),
        _ => v.to_lowercase(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn merges_common_options_and_keeps_the_rest() {
        let modern = "fov:0.25\nlang:it_it\nrenderDistance:24\nkey_key.jump:key.keyboard.space\nsoundCategory_music:0.0\n";
        let old = "fov:0.0\nlang:en_US\nkey_key.jump:57\nrenderDistance:8\n";
        let m = merge_options(modern, old, true);
        assert!(m.contains("fov:0.25\n"));
        assert!(m.contains("lang:it_IT\n"));
        assert!(m.contains("renderDistance:16\n"));
        assert!(m.contains("key_key.jump:57\n"));
        assert!(m.contains("soundCategory_music:0.0\n"));
        let back = merge_options(&m, modern, false);
        assert!(back.contains("lang:it_it\n"));
        assert!(back.contains("key_key.jump:key.keyboard.space"));
    }

    #[test]
    fn copies_newest_servers_list() {
        let root = std::env::temp_dir().join(format!("buz-shared-{}", std::process::id()));
        let (a, b) = (root.join("a"), root.join("b"));
        fs::create_dir_all(&a).unwrap();
        fs::create_dir_all(&b).unwrap();
        fs::write(b.join("servers.dat"), b"old").unwrap();
        std::thread::sleep(std::time::Duration::from_millis(50));
        fs::write(a.join("servers.dat"), b"new").unwrap();
        sync(&b, &[a.clone(), b.clone()], true);
        assert_eq!(fs::read(b.join("servers.dat")).unwrap(), b"new");
        // al contrario non cambia nulla: quello di b ora è il più nuovo
        sync(&a, &[a.clone(), b.clone()], false);
        assert_eq!(fs::read(a.join("servers.dat")).unwrap(), b"new");
        let _ = fs::remove_dir_all(root);
    }
}

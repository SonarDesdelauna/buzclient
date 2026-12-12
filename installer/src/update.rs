//! Aggiornamento dell'app da GitHub. Il launcher scarica l'installer della versione nuova e controlla che la sua impronta
//! SHA-256 sia quella che GitHub pubblica per quel file; poi lo avvia con `--self-update` e si chiude. L'installer nuovo
//! aspetta che l'app si sia chiusa, la sostituisce (con la versione e le icone) e la riapre. Le mod delle varie versioni
//! di Minecraft si aggiornano da sole al primo Gioca, come sempre.

use crate::app::Target;
use crate::{install, net};
use serde_json::Value;
use sha2::{Digest, Sha256};
use std::fs;
use std::io::Read;
use std::path::{Path, PathBuf};
use std::time::{Duration, Instant};

const LATEST: &str = "https://api.github.com/repos/SonarDesdelauna/buzclient/releases/latest";
const DOWNLOADS: &str = "https://github.com/SonarDesdelauna/buzclient/releases/download/";
const ASSET: &str = "BuzClient-Installer.exe";
/// Messaggi lasciati dall'aggiornamento al launcher che si riapre.
const DONE_FILE: &str = "update-done.txt";
const ERROR_FILE: &str = "update-error.txt";

/// Una versione nuova pubblicata su GitHub.
#[derive(Clone, Debug, PartialEq)]
pub struct Release {
    pub version: String,
    url: String,
    sha256: String,
}

/// Solo per le prove: un elenco finto al posto di quello di GitHub (e allora anche file da altri indirizzi).
fn test_source() -> Option<String> {
    std::env::var("BUZ_UPDATE_URL").ok().filter(|s| !s.is_empty())
}

/// Vero se `tag` ("v0.2.0") è una versione successiva a `current`.
pub fn newer(tag: &str, current: &str) -> bool {
    let parse = |s: &str| s.trim_start_matches('v').split('.').map(|n| n.parse::<u32>().ok()).collect::<Option<Vec<_>>>();
    matches!((parse(tag), parse(current)), (Some(a), Some(b)) if a > b)
}

/// Dalla risposta di GitHub: la versione, se è più nuova di `current` e ha l'installer con la sua impronta.
pub fn parse(latest: &Value, current: &str, any_host: bool) -> Option<Release> {
    let tag = latest["tag_name"].as_str()?;
    if !newer(tag, current) {
        return None;
    }
    let asset = latest["assets"].as_array()?.iter().find(|a| a["name"].as_str() == Some(ASSET))?;
    let url = asset["browser_download_url"].as_str()?;
    let sha256 = asset["digest"].as_str()?.strip_prefix("sha256:")?;
    if !(any_host || url.starts_with(DOWNLOADS)) || sha256.len() != 64 {
        return None;
    }
    Some(Release { version: tag.trim_start_matches('v').to_string(), url: url.to_string(), sha256: sha256.to_ascii_lowercase() })
}

/// Chiede a GitHub l'ultima versione; None se non c'è niente di nuovo o non c'è internet.
pub fn check(current: &str) -> Option<Release> {
    let source = test_source();
    let latest = net::get_json(&net::agent(), source.as_deref().unwrap_or(LATEST)).ok()?;
    parse(&latest, current, source.is_some())
}

/// Scarica l'installer nuovo in `data/update` e ne controlla l'impronta.
pub fn download(release: &Release, data: &Path, report: &dyn Fn(f32, &str)) -> Result<PathBuf, String> {
    let dir = data.join("update");
    fs::create_dir_all(&dir).map_err(|e| format!("impossibile creare {}: {e}", dir.display()))?;
    let path = dir.join(format!("BuzClient-{}.exe", release.version));
    let mut resp = net::agent().get(&release.url).call().map_err(|e| lf!("download dell'aggiornamento fallito: {e}", "update download failed: {e}"))?;
    let total = resp.headers().get("content-length").and_then(|v| v.to_str().ok()?.parse::<u64>().ok()).unwrap_or(0);
    let mut reader = resp.body_mut().with_config().limit(512 * 1024 * 1024).reader();
    let (mut data_buf, mut buf, mut last) = (Vec::new(), vec![0u8; 64 * 1024], Instant::now());
    loop {
        let n = reader.read(&mut buf).map_err(|e| lf!("download dell'aggiornamento interrotto: {e}", "update download interrupted: {e}"))?;
        if n == 0 {
            break;
        }
        data_buf.extend_from_slice(&buf[..n]);
        if total > 0 && last.elapsed() > Duration::from_millis(100) {
            last = Instant::now();
            let mb = |b: u64| b as f32 / 1_048_576.0;
            report(data_buf.len() as f32 / total as f32, &format!("Scarico BuzClient {}… {:.1} / {:.1} MB", release.version, mb(data_buf.len() as u64), mb(total)));
        }
    }
    if net::hex(&Sha256::digest(&data_buf)) != release.sha256 {
        return Err(l!("l'aggiornamento scaricato non corrisponde a quello pubblicato: riprova più tardi.", "the downloaded update doesn't match the published one: try again later.").into());
    }
    net::write_atomic(&path, &data_buf)?;
    Ok(path)
}

/// Avvia l'installer nuovo, che finirà il lavoro quando questa app si sarà chiusa.
pub fn start(new_exe: &Path, mc_dir: &Path, target: &Target) -> Result<(), String> {
    let mut c = std::process::Command::new(new_exe);
    c.arg("--self-update").arg(std::process::id().to_string()).arg(mc_dir).env_remove("BUZ_DEBUG_UPDATE_NOW");
    if let Some(root) = &target.test_root {
        c.arg(root);
    }
    c.spawn().map(|_| ()).map_err(|e| lf!("impossibile avviare l'aggiornamento: {e}", "can't start the update: {e}"))
}

/// Nell'installer nuovo (`--self-update <pid> <cartella .minecraft> [cartella di prova]`): aspetta che l'app vecchia si
/// chiuda, la sostituisce e la riapre. Com'è andata lo legge il launcher appena si riapre.
pub fn finish(args: &[String]) -> i32 {
    let (Some(mc_dir), root) = (args.get(3).map(PathBuf::from), args.get(4)) else {
        return 2;
    };
    let target = root.map_or_else(Target::user, |r| Target::test(&PathBuf::from(r)));
    let exe = target.exe();
    // l'exe di un programma aperto non si può riscrivere: quando si apre in scrittura, l'app vecchia è chiusa
    let deadline = Instant::now() + Duration::from_secs(60);
    while exe.exists() && fs::OpenOptions::new().write(true).open(&exe).is_err() && Instant::now() < deadline {
        std::thread::sleep(Duration::from_millis(250));
    }
    let result = install::install(&mc_dir, install::has_profile(&mc_dir), Some(&target), &|_, _| {});
    let _ = fs::create_dir_all(&target.data);
    let code = match &result {
        Ok(_) => {
            let _ = fs::write(target.data.join(DONE_FILE), install::MOD_VERSION);
            0
        }
        Err(e) => {
            let _ = fs::write(target.data.join(ERROR_FILE), e);
            1
        }
    };
    // si riapre anche se qualcosa è andato storto: al peggio è ancora la versione di prima
    if exe.exists() {
        let mut c = std::process::Command::new(&exe);
        c.arg("--app").arg(&mc_dir);
        if let Some(r) = root {
            c.arg(r);
        }
        let _ = c.spawn();
    }
    code
}

/// All'apertura del launcher: com'è andato l'ultimo aggiornamento (testo, se è un errore). Toglie anche i file scaricati.
pub fn outcome(data: &Path) -> Option<(String, bool)> {
    let _ = fs::remove_dir_all(data.join("update"));
    let take = |name: &str| {
        let path = data.join(name);
        let text = fs::read_to_string(&path).ok();
        let _ = fs::remove_file(&path);
        text
    };
    if let Some(e) = take(ERROR_FILE) {
        return Some((lf!("Aggiornamento non riuscito: {e}", "Update failed: {e}"), true));
    }
    take(DONE_FILE).map(|v| (lf!("BuzClient aggiornato alla versione {}.", "BuzClient updated to version {}.", v.trim()), false))
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    fn release(tag: &str, url: &str, digest: &str) -> Value {
        json!({"tag_name": tag, "assets": [{"name": "BuzClient-Installer.exe", "browser_download_url": url, "digest": digest}]})
    }

    const SHA: &str = "8dd727de8cddac81c2a2b8fb70ebbaaaa9fdb906f03ecb3154f31a4077fcd14d";

    #[test]
    fn only_later_versions_are_offered() {
        assert!(newer("v0.2.0", "0.1.9"));
        assert!(newer("v0.1.10", "0.1.9"));
        assert!(!newer("v0.1.9", "0.1.9"));
        assert!(!newer("v0.1.8", "0.1.10"));
        assert!(!newer("beta", "0.1.0"));
    }

    #[test]
    fn a_newer_release_on_github_is_offered() {
        let url = format!("{DOWNLOADS}v0.1.11/BuzClient-Installer.exe");
        let r = parse(&release("v0.1.11", &url, &format!("sha256:{SHA}")), "0.1.10", false).unwrap();
        assert_eq!(r, Release { version: "0.1.11".into(), url, sha256: SHA.into() });
        assert!(parse(&release("v0.1.10", &format!("{DOWNLOADS}v0.1.10/BuzClient-Installer.exe"), &format!("sha256:{SHA}")), "0.1.10", false).is_none());
    }

    #[test]
    fn files_from_elsewhere_or_without_a_fingerprint_are_refused() {
        let good = format!("{DOWNLOADS}v0.1.11/BuzClient-Installer.exe");
        assert!(parse(&release("v0.1.11", "https://example.com/BuzClient-Installer.exe", &format!("sha256:{SHA}")), "0.1.10", false).is_none());
        assert!(parse(&release("v0.1.11", &good, ""), "0.1.10", false).is_none());
        assert!(parse(&release("v0.1.11", &good, "sha256:abc"), "0.1.10", false).is_none());
    }

    #[test]
    fn the_outcome_is_shown_once() {
        let dir = std::env::temp_dir().join(format!("buz-update-test-{}", std::process::id()));
        fs::create_dir_all(dir.join("update")).unwrap();
        fs::write(dir.join(DONE_FILE), "0.1.11").unwrap();
        assert_eq!(outcome(&dir), Some(("BuzClient aggiornato alla versione 0.1.11.".into(), false)));
        assert_eq!(outcome(&dir), None);
        assert!(!dir.join("update").exists());
        let _ = fs::remove_dir_all(&dir);
    }
}

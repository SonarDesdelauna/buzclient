//! Richieste e download, sempre verificati con l'impronta pubblicata da chi distribuisce il file.

use crate::win::Sha1;
use serde_json::Value;
use std::fs;
use std::io::{Read, Write};
use std::path::{Path, PathBuf};
use std::sync::Mutex;
use std::sync::atomic::{AtomicBool, AtomicU64, AtomicUsize, Ordering::Relaxed};
use std::time::Duration;

const USER_AGENT: &str = concat!("BuzClient/", env!("BUZ_MOD_VERSION"));
const THREADS: usize = 12;
pub const CANCELLED: &str = "Annullato.";

pub fn agent() -> ureq::Agent {
    ureq::Agent::config_builder()
        .timeout_connect(Some(Duration::from_secs(15)))
        .timeout_recv_response(Some(Duration::from_secs(30)))
        .timeout_recv_body(Some(Duration::from_secs(900)))
        .user_agent(USER_AGENT)
        .build()
        .into()
}

pub fn hex(bytes: &[u8]) -> String {
    bytes.iter().map(|b| format!("{b:02x}")).collect()
}

pub fn get_text(agent: &ureq::Agent, url: &str) -> Result<String, String> {
    let bytes = get_bytes(agent, url, 16 * 1024 * 1024)?;
    String::from_utf8(bytes).map_err(|_| format!("risposta non valida da {url}"))
}

pub fn get_json(agent: &ureq::Agent, url: &str) -> Result<Value, String> {
    serde_json::from_str(&get_text(agent, url)?).map_err(|e| format!("JSON non valido da {url}: {e}"))
}

pub fn get_bytes(agent: &ureq::Agent, url: &str, limit: u64) -> Result<Vec<u8>, String> {
    let mut resp = agent.get(url).call().map_err(|e| lf!("download di {url} fallito: {e}", "download of {url} failed: {e}"))?;
    let mut buf = Vec::new();
    resp.body_mut().with_config().limit(limit).reader().read_to_end(&mut buf).map_err(|e| lf!("download di {url} interrotto: {e}", "download of {url} interrupted: {e}"))?;
    Ok(buf)
}

/// Scrive un file passando da un temporaneo, così un errore a metà non lascia file troncati.
pub fn write_atomic(path: &Path, data: &[u8]) -> Result<(), String> {
    if let Some(parent) = path.parent() {
        fs::create_dir_all(parent).map_err(|e| lf!("impossibile creare {}: {e}", "can't create {}: {e}", parent.display()))?;
    }
    let tmp = temp(path);
    fs::write(&tmp, data).map_err(|e| lf!("impossibile scrivere {}: {e}", "can't write {}: {e}", tmp.display()))?;
    fs::rename(&tmp, path).map_err(|e| lf!("impossibile salvare {}: {e}", "can't save {}: {e}", path.display()))
}

fn temp(path: &Path) -> PathBuf {
    let mut name = path.file_name().unwrap_or_default().to_os_string();
    name.push(".buztmp");
    path.with_file_name(name)
}

#[derive(Debug, Clone, PartialEq)]
pub struct Download {
    pub url: String,
    pub path: PathBuf,
    pub sha1: String,
    /// 0 se non si conosce.
    pub size: u64,
}

impl Download {
    /// `deep` ricalcola l'impronta; altrimenti basta la dimensione, dato che l'impronta è già stata controllata allo scaricamento.
    pub fn ready(&self, deep: bool) -> bool {
        let Ok(meta) = fs::metadata(&self.path) else { return false };
        if !meta.is_file() || self.size != 0 && meta.len() != self.size {
            return false;
        }
        !deep || file_sha1(&self.path).is_ok_and(|h| h.eq_ignore_ascii_case(&self.sha1))
    }

    fn fetch(&self, agent: &ureq::Agent, bytes: &AtomicU64, cancel: &AtomicBool) -> Result<(), String> {
        let name = self.path.file_name().unwrap_or_default().to_string_lossy().into_owned();
        if let Some(parent) = self.path.parent() {
            fs::create_dir_all(parent).map_err(|e| lf!("impossibile creare {}: {e}", "can't create {}: {e}", parent.display()))?;
        }
        let tmp = temp(&self.path);
        let mut got = 0;
        let result = self.transfer(agent, &name, &tmp, &mut got, bytes, cancel);
        if result.is_err() {
            let _ = fs::remove_file(&tmp);
            // il nuovo tentativo riparte da capo: la barra non deve contare due volte
            bytes.fetch_sub(got, Relaxed);
        }
        result
    }

    fn transfer(&self, agent: &ureq::Agent, name: &str, tmp: &Path, got: &mut u64, bytes: &AtomicU64, cancel: &AtomicBool) -> Result<(), String> {
        let mut resp = agent.get(&self.url).call().map_err(|e| lf!("download di {name} fallito: {e}", "download of {name} failed: {e}"))?;
        let mut body = resp.body_mut().with_config().limit(512 * 1024 * 1024).reader();
        let mut out = fs::File::create(tmp).map_err(|e| lf!("impossibile scrivere {}: {e}", "can't write {}: {e}", tmp.display()))?;
        let mut hash = Sha1::new()?;
        let mut buf = vec![0u8; 64 * 1024];
        loop {
            if cancel.load(Relaxed) {
                return Err(CANCELLED.into());
            }
            let n = body.read(&mut buf).map_err(|e| lf!("download di {name} interrotto: {e}", "download of {name} interrupted: {e}"))?;
            if n == 0 {
                break;
            }
            hash.update(&buf[..n]);
            out.write_all(&buf[..n]).map_err(|e| lf!("impossibile scrivere {name} (disco pieno?): {e}", "can't write {name} (disk full?): {e}"))?;
            *got += n as u64;
            bytes.fetch_add(n as u64, Relaxed);
        }
        drop(out);
        if !hash.finish().eq_ignore_ascii_case(&self.sha1) {
            return Err(lf!("{name} è arrivato danneggiato", "{name} arrived damaged"));
        }
        fs::rename(tmp, &self.path).map_err(|e| lf!("impossibile salvare {name} (il gioco è aperto?): {e}", "can't save {name} (is the game open?): {e}"))
    }
}

pub fn file_sha1(path: &Path) -> Result<String, String> {
    let mut f = fs::File::open(path).map_err(|e| e.to_string())?;
    let mut hash = Sha1::new()?;
    let mut buf = vec![0u8; 256 * 1024];
    loop {
        match f.read(&mut buf).map_err(|e| e.to_string())? {
            0 => return Ok(hash.finish()),
            n => hash.update(&buf[..n]),
        }
    }
}

/// Esegue `work` su tutti gli elementi con più thread; si ferma al primo errore.
fn parallel<T: Sync>(items: &[T], work: impl Fn(&T) -> Result<(), String> + Sync, tick: impl Fn()) -> Result<(), String> {
    let next = AtomicUsize::new(0);
    let error = Mutex::new(None);
    std::thread::scope(|s| {
        let run = || {
            while let Some(item) = items.get(next.fetch_add(1, Relaxed)) {
                if let Err(e) = work(item) {
                    error.lock().unwrap().get_or_insert(e);
                    next.store(items.len(), Relaxed);
                }
            }
        };
        let workers: Vec<_> = (0..THREADS.min(items.len())).map(|_| s.spawn(run)).collect();
        while workers.iter().any(|w| !w.is_finished()) {
            tick();
            std::thread::sleep(Duration::from_millis(40));
        }
    });
    error.into_inner().unwrap().map_or(Ok(()), Err)
}

/// Scarica solo quello che manca. `report` riceve byte fatti e totali.
pub fn download_all(agent: &ureq::Agent, files: &[Download], deep: bool, cancel: &AtomicBool, report: &dyn Fn(u64, u64)) -> Result<(), String> {
    let missing = Mutex::new(Vec::new());
    let check = |f: &Download| {
        if cancel.load(Relaxed) {
            return Err(CANCELLED.into());
        }
        if !f.ready(deep) {
            missing.lock().unwrap().push(f.clone());
        }
        Ok(())
    };
    parallel(files, check, || {})?;
    let mut missing = missing.into_inner().unwrap();
    // i file grossi per primi: alla fine non resta un solo thread a lavorare
    missing.sort_by(|a, b| b.size.cmp(&a.size).then_with(|| a.path.cmp(&b.path)));
    missing.dedup_by(|a, b| a.path == b.path);
    let total = missing.iter().map(|f| f.size).sum::<u64>().max(1);
    let bytes = AtomicU64::new(0);
    let fetch = |f: &Download| {
        let mut tries = 0;
        loop {
            match f.fetch(agent, &bytes, cancel) {
                Err(e) if e != CANCELLED && tries < 3 => {
                    tries += 1;
                    std::thread::sleep(Duration::from_millis(500 * tries));
                }
                r => return r,
            }
        }
    };
    parallel(&missing, fetch, || report(bytes.load(Relaxed).min(total), total))
}

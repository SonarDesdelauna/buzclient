//! Scrittura dei messaggi: una riga JSON per messaggio su stdout, oppure in console con `--dump`.

use serde_json::Value;
use std::fs::File;
use std::io::Write;
use std::sync::Mutex;

pub struct Output {
    dump: bool,
    console: Mutex<Option<File>>,
}

impl Output {
    pub fn new(dump: bool) -> Self {
        let console = if dump { open_console() } else { None };
        Output { dump, console: Mutex::new(console) }
    }

    /// Invia un messaggio. Se il client ha chiuso la pipe, il bridge termina.
    pub fn send(&self, v: &Value) {
        if self.dump {
            let line = dump_line(v);
            if let Ok(mut c) = self.console.lock()
                && let Some(f) = c.as_mut()
            {
                let _ = writeln!(f, "{line}");
                return;
            }
            println!("{line}");
            return;
        }
        let mut out = std::io::stdout().lock();
        let ok = writeln!(out, "{v}").and_then(|_| out.flush());
        if ok.is_err() {
            std::process::exit(0);
        }
    }
}

/// In modalità dump la copertina in base64 viene abbreviata.
pub fn dump_line(v: &Value) -> String {
    let mut v = v.clone();
    if let Some(s) = v.get("pngBase64").and_then(Value::as_str) {
        let n = s.len();
        v["pngBase64"] = Value::String(format!("<{n} caratteri>"));
    }
    v.to_string()
}

#[cfg(windows)]
fn open_console() -> Option<File> {
    use windows::Win32::System::Console::{ATTACH_PARENT_PROCESS, AllocConsole, AttachConsole};
    // eseguibile "windows": va agganciato alla console da cui è stato lanciato (o creata)
    unsafe {
        if AttachConsole(ATTACH_PARENT_PROCESS).is_err() {
            let _ = AllocConsole();
        }
    }
    std::fs::OpenOptions::new().write(true).open("CONOUT$").ok()
}

#[cfg(not(windows))]
fn open_console() -> Option<File> {
    None
}

#[cfg(test)]
mod tests {
    use super::dump_line;
    use serde_json::json;

    #[test]
    fn dump_shortens_artwork() {
        let line = dump_line(&json!({"type": "artwork", "pngBase64": "AAAA"}));
        assert!(line.contains("<4 caratteri>"));
    }
}

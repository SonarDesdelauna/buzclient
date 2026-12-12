//! buz-media-bridge: legge ciò che sta suonando da Windows (SMTC) e lo comunica a BuzClient
//! come NDJSON su stdout; riceve i comandi su stdin. Nessuna rete, nessun file scritto.
//!
//! Uso: avviato da BuzClient. `buz-media-bridge.exe --dump` stampa gli eventi in console per i test manuali.

// Nessuna finestra console quando lo avvia Minecraft (javaw non ha console).
#![cfg_attr(not(test), windows_subsystem = "windows")]

mod apps;
mod artwork;
mod output;
mod protocol;
#[cfg(windows)]
mod smtc;

fn main() {
    let dump = std::env::args().any(|a| a == "--dump");
    #[cfg(windows)]
    {
        std::process::exit(smtc::run(dump));
    }
    #[cfg(not(windows))]
    {
        let _ = dump;
        let out = output::Output::new(false);
        out.send(&protocol::error("piattaforma non supportata"));
        std::process::exit(2);
    }
}

//! Lingua dell'installer e del launcher: italiano o inglese.

use std::sync::atomic::{AtomicBool, Ordering};

static ENGLISH: AtomicBool = AtomicBool::new(false);

/// Vero se i testi vanno in italiano (il valore di partenza, anche nei test).
pub fn it() -> bool {
    !ENGLISH.load(Ordering::Relaxed)
}

pub fn set_english(english: bool) {
    ENGLISH.store(english, Ordering::Relaxed);
}

/// Italiano se Windows è in italiano, altrimenti inglese.
pub fn system_italian() -> bool {
    #[link(name = "kernel32")]
    unsafe extern "system" {
        fn GetUserDefaultUILanguage() -> u16;
    }
    // la lingua principale sta nei 10 bit bassi: 0x10 è l'italiano
    (unsafe { GetUserDefaultUILanguage() } & 0x3FF) == 0x10
}

/// Applica la scelta salvata: "it", "en" o "auto" (quella di Windows).
pub fn apply(choice: &str) {
    // solo per le prove: forza una lingua
    let forced = std::env::var("BUZ_DEBUG_LANG").ok();
    set_english(match forced.as_deref().unwrap_or(choice) {
        "it" => false,
        "en" => true,
        _ => !system_italian(),
    });
}

/// Testo fisso nelle due lingue.
#[macro_export]
macro_rules! l {
    ($it:expr, $en:expr) => {
        if $crate::i18n::it() { $it } else { $en }
    };
}

/// Testo con valori dentro, nelle due lingue.
#[macro_export]
macro_rules! lf {
    ($it:literal, $en:literal $(, $arg:expr)* $(,)?) => {
        if $crate::i18n::it() { format!($it $(, $arg)*) } else { format!($en $(, $arg)*) }
    };
}

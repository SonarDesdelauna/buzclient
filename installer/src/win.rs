//! Le poche funzioni di Windows che servono, chiamate direttamente.

use std::ffi::c_void;
use std::ptr::{null, null_mut};

#[repr(C)]
struct Blob {
    len: u32,
    data: *mut u8,
}

#[repr(C)]
struct MemoryStatus {
    length: u32,
    load: u32,
    total_phys: u64,
    rest: [u64; 6],
}

#[link(name = "bcrypt")]
unsafe extern "system" {
    fn BCryptCreateHash(alg: *mut c_void, hash: *mut *mut c_void, obj: *mut u8, obj_len: u32, secret: *const u8, secret_len: u32, flags: u32) -> i32;
    fn BCryptHashData(hash: *mut c_void, data: *const u8, len: u32, flags: u32) -> i32;
    fn BCryptFinishHash(hash: *mut c_void, out: *mut u8, len: u32, flags: u32) -> i32;
    fn BCryptGenRandom(alg: *mut c_void, out: *mut u8, len: u32, flags: u32) -> i32;
    fn BCryptDestroyHash(hash: *mut c_void) -> i32;
}

#[link(name = "crypt32")]
unsafe extern "system" {
    fn CryptProtectData(input: *const Blob, desc: *const u16, entropy: *const Blob, reserved: *const c_void, prompt: *const c_void, flags: u32, out: *mut Blob) -> i32;
    fn CryptUnprotectData(input: *const Blob, desc: *mut *mut u16, entropy: *const Blob, reserved: *const c_void, prompt: *const c_void, flags: u32, out: *mut Blob) -> i32;
}

#[link(name = "kernel32")]
unsafe extern "system" {
    fn LocalFree(p: *mut c_void) -> *mut c_void;
    fn CreateMutexW(attrs: *const c_void, owner: i32, name: *const u16) -> *mut c_void;
    fn GetLastError() -> u32;
    fn GlobalMemoryStatusEx(status: *mut MemoryStatus) -> i32;
    fn GetCurrentPackageFullName(len: *mut u32, name: *mut u16) -> i32;
    fn GetCurrentPackageFamilyName(len: *mut u32, name: *mut u16) -> i32;
}

#[link(name = "user32")]
unsafe extern "system" {
    fn FindWindowW(class: *const u16, title: *const u16) -> *mut c_void;
    fn ShowWindow(window: *mut c_void, cmd: i32) -> i32;
    fn SetForegroundWindow(window: *mut c_void) -> i32;
}

#[link(name = "shell32")]
unsafe extern "system" {
    fn ShellExecuteW(window: *mut c_void, verb: *const u16, file: *const u16, args: *const u16, dir: *const u16, show: i32) -> isize;
}

/// Vero se il programma gira come app del Microsoft Store (pacchetto MSIX): lì gli aggiornamenti li fa lo Store.
pub fn packaged() -> bool {
    let mut len = 0u32;
    // senza pacchetto risponde APPMODEL_ERROR_NO_PACKAGE; con il pacchetto chiede un buffer più grande
    unsafe { GetCurrentPackageFullName(&mut len, null_mut()) != 15700 }
}

/// Nome della famiglia del pacchetto dello Store (es. NotGrown.BuzClient_npg0x6tp7mfp4), o None fuori dallo Store.
pub fn package_family() -> Option<String> {
    let mut buf = [0u16; 256];
    let mut len = buf.len() as u32;
    // SAFETY: buffer e lunghezza corrispondono
    let ok = unsafe { GetCurrentPackageFamilyName(&mut len, buf.as_mut_ptr()) } == 0;
    ok.then(|| String::from_utf16_lossy(&buf[..len.saturating_sub(1) as usize]))
}

/// Apre una pagina, una cartella o un file con il programma predefinito.
pub fn open(what: &std::ffi::OsStr) {
    use std::os::windows::ffi::OsStrExt;
    let file: Vec<u16> = what.encode_wide().chain([0]).collect();
    // SAFETY: stringhe terminate da zero, valide per tutta la chiamata
    unsafe { ShellExecuteW(null_mut(), wide("open").as_ptr(), file.as_ptr(), null(), null(), 1) };
}

/// Impronta SHA-1, quella usata da Mojang e Fabric per i loro file.
pub struct Sha1(*mut c_void);

impl Sha1 {
    pub fn new() -> Result<Self, String> {
        const SHA1: *mut c_void = 0x31 as *mut c_void; // BCRYPT_SHA1_ALG_HANDLE
        let mut h = null_mut();
        // SAFETY: il gestore predefinito è sempre valido e `h` viene scritto solo se la chiamata riesce
        match unsafe { BCryptCreateHash(SHA1, &mut h, null_mut(), 0, null(), 0, 0) } {
            0 => Ok(Self(h)),
            e => Err(format!("SHA-1 non disponibile ({e:#x})")),
        }
    }

    pub fn update(&mut self, data: &[u8]) {
        for part in data.chunks(1 << 30) {
            // SAFETY: puntatore e lunghezza vengono dalla stessa slice
            let ok = unsafe { BCryptHashData(self.0, part.as_ptr(), part.len() as u32, 0) };
            assert_eq!(ok, 0, "SHA-1 fallito");
        }
    }

    pub fn finish(self) -> String {
        let mut out = [0u8; 20];
        // SAFETY: il buffer è lungo quanto un SHA-1
        let ok = unsafe { BCryptFinishHash(self.0, out.as_mut_ptr(), 20, 0) };
        assert_eq!(ok, 0, "SHA-1 fallito");
        crate::net::hex(&out)
    }
}

impl Drop for Sha1 {
    fn drop(&mut self) {
        // SAFETY: il gestore è stato creato in `new` e viene chiuso una volta sola
        unsafe { BCryptDestroyHash(self.0) };
    }
}

/// Byte casuali adatti a dei segreti.
pub fn random() -> Result<[u8; 32], String> {
    const SYSTEM_PREFERRED: u32 = 2;
    let mut out = [0u8; 32];
    // SAFETY: Windows scrive esattamente la lunghezza indicata
    match unsafe { BCryptGenRandom(null_mut(), out.as_mut_ptr(), 32, SYSTEM_PREFERRED) } {
        0 => Ok(out),
        e => Err(format!("numeri casuali non disponibili ({e:#x})")),
    }
}

fn dpapi(data: &[u8], protect: bool) -> Result<Vec<u8>, String> {
    const NO_UI: u32 = 1;
    let input = Blob { len: data.len() as u32, data: data.as_ptr() as *mut u8 };
    let mut out = Blob { len: 0, data: null_mut() };
    // SAFETY: Windows legge solo `input` e alloca `out`, che copiamo e liberiamo
    unsafe {
        let ok = if protect {
            CryptProtectData(&input, null(), null(), null(), null(), NO_UI, &mut out)
        } else {
            CryptUnprotectData(&input, null_mut(), null(), null(), null(), NO_UI, &mut out)
        };
        if ok == 0 {
            return Err(format!("DPAPI: errore {}", GetLastError()));
        }
        let v = std::slice::from_raw_parts(out.data, out.len as usize).to_vec();
        LocalFree(out.data.cast());
        Ok(v)
    }
}

/// Cifra per questo utente di Windows: il file copiato su un altro PC non si può aprire.
pub fn protect(data: &[u8]) -> Result<Vec<u8>, String> {
    dpapi(data, true)
}

pub fn unprotect(data: &[u8]) -> Result<Vec<u8>, String> {
    dpapi(data, false)
}

fn wide(s: &str) -> Vec<u16> {
    s.encode_utf16().chain([0]).collect()
}

/// Falso se il launcher è già aperto: in quel caso porta davanti la sua finestra. Le app di prova hanno un nome a parte.
pub fn single_instance(title: &str, test: bool) -> bool {
    const ALREADY_EXISTS: u32 = 183;
    let name = wide(if test { "BuzClientLauncherTest" } else { "BuzClientLauncher" });
    let title = wide(title);
    let class = wide("Window Class"); // quella di tutte le finestre di winit: una cartella con lo stesso nome non c'entra
    // SAFETY: stringhe terminate da zero; il mutex resta aperto apposta fino alla fine del processo
    unsafe {
        let mutex = CreateMutexW(null(), 0, name.as_ptr());
        if mutex.is_null() || GetLastError() != ALREADY_EXISTS {
            return true;
        }
        let w = FindWindowW(class.as_ptr(), title.as_ptr());
        if !w.is_null() {
            ShowWindow(w, 5); // SW_SHOW: anche se era nascosta in background
            ShowWindow(w, 9); // SW_RESTORE
            SetForegroundWindow(w);
        }
        false
    }
}

/// Memoria del PC in MB.
pub fn total_memory_mb() -> u64 {
    let mut s = MemoryStatus { length: size_of::<MemoryStatus>() as u32, load: 0, total_phys: 0, rest: [0; 6] };
    // SAFETY: la struttura ha la forma di MEMORYSTATUSEX e la lunghezza giusta
    if unsafe { GlobalMemoryStatusEx(&mut s) } == 0 { 8192 } else { s.total_phys >> 20 }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn sha1_matches_known_value() {
        let mut h = Sha1::new().unwrap();
        h.update(b"a");
        h.update(b"bc");
        assert_eq!(h.finish(), "a9993e364706816aba3e25717850c26c9cd0d89d");
    }

    #[test]
    fn secrets_round_trip_and_are_not_readable() {
        let c = protect(b"token segreto").unwrap();
        assert!(!c.windows(5).any(|w| w == b"token"));
        assert_eq!(unprotect(&c).unwrap(), b"token segreto");
        assert!(unprotect(b"spazzatura").is_err());
    }

    #[test]
    fn memory_is_plausible() {
        assert!(total_memory_mb() > 1024);
    }
}

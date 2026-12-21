//! Icona di BuzClient nell'area di notifica (vicino all'orologio): con il launcher in background si riapre o si
//! chiude da lì, senza passare dal Gestione attività. Funzioni di Windows chiamate direttamente.

use eframe::egui;
use std::ffi::c_void;
use std::ptr::{null, null_mut};
use std::sync::OnceLock;

type Hwnd = *mut c_void;

#[repr(C)]
struct WndClass {
    size: u32,
    style: u32,
    proc_: unsafe extern "system" fn(Hwnd, u32, usize, isize) -> isize,
    cls_extra: i32,
    wnd_extra: i32,
    instance: *mut c_void,
    icon: *mut c_void,
    cursor: *mut c_void,
    background: *mut c_void,
    menu_name: *const u16,
    class_name: *const u16,
    icon_small: *mut c_void,
}

#[repr(C)]
struct Msg {
    hwnd: Hwnd,
    message: u32,
    wparam: usize,
    lparam: isize,
    time: u32,
    pt: [i32; 2],
    private: u32,
}

#[repr(C)]
struct NotifyIconData {
    size: u32,
    hwnd: Hwnd,
    id: u32,
    flags: u32,
    callback: u32,
    icon: *mut c_void,
    tip: [u16; 128],
    state: u32,
    state_mask: u32,
    info: [u16; 256],
    version: u32,
    info_title: [u16; 64],
    info_flags: u32,
    guid: [u8; 16],
    balloon_icon: *mut c_void,
}

#[link(name = "user32")]
unsafe extern "system" {
    fn RegisterClassExW(c: *const WndClass) -> u16;
    fn CreateWindowExW(ex: u32, class: *const u16, title: *const u16, style: u32, x: i32, y: i32, w: i32, h: i32, parent: Hwnd, menu: *mut c_void, inst: *mut c_void, param: *mut c_void) -> Hwnd;
    fn DefWindowProcW(h: Hwnd, m: u32, w: usize, l: isize) -> isize;
    fn GetMessageW(msg: *mut Msg, h: Hwnd, min: u32, max: u32) -> i32;
    fn TranslateMessage(msg: *const Msg) -> i32;
    fn DispatchMessageW(msg: *const Msg) -> isize;
    fn CreatePopupMenu() -> *mut c_void;
    fn AppendMenuW(menu: *mut c_void, flags: u32, id: usize, text: *const u16) -> i32;
    fn TrackPopupMenu(menu: *mut c_void, flags: u32, x: i32, y: i32, reserved: i32, h: Hwnd, rect: *const c_void) -> i32;
    fn DestroyMenu(menu: *mut c_void) -> i32;
    fn GetCursorPos(p: *mut [i32; 2]) -> i32;
    fn SetForegroundWindow(h: Hwnd) -> i32;
    fn PostMessageW(h: Hwnd, m: u32, w: usize, l: isize) -> i32;
    fn FindWindowW(class: *const u16, title: *const u16) -> Hwnd;
    fn ShowWindow(h: Hwnd, cmd: i32) -> i32;
    fn RegisterWindowMessageW(name: *const u16) -> u32;
}

#[link(name = "shell32")]
unsafe extern "system" {
    fn Shell_NotifyIconW(msg: u32, data: *mut NotifyIconData) -> i32;
    fn ExtractIconW(inst: *mut c_void, file: *const u16, index: u32) -> *mut c_void;
}

#[link(name = "kernel32")]
unsafe extern "system" {
    fn GetModuleHandleW(name: *const u16) -> *mut c_void;
}

const WM_TRAY: u32 = 0x8000 + 1; // WM_APP + 1
const WM_LBUTTONUP: isize = 0x0202;
const WM_RBUTTONUP: isize = 0x0205;
const OPEN: usize = 1;
const QUIT: usize = 2;

struct State {
    ctx: egui::Context,
    title: String,
    quit: Box<dyn Fn() + Send + Sync>,
    hwnd: usize,
    /// Se Esplora risorse si riavvia, le icone vanno rimesse.
    taskbar_created: u32,
}

static STATE: OnceLock<State> = OnceLock::new();

fn wide(s: &str) -> Vec<u16> {
    s.encode_utf16().chain(Some(0)).collect()
}

fn data(hwnd: Hwnd) -> NotifyIconData {
    // SAFETY: struttura di soli numeri e puntatori, valida tutta a zero
    let mut d: NotifyIconData = unsafe { std::mem::zeroed() };
    d.size = size_of::<NotifyIconData>() as u32;
    d.hwnd = hwnd;
    d.id = 1;
    d
}

fn add(hwnd: Hwnd) {
    let mut d = data(hwnd);
    d.flags = 0x1 | 0x2 | 0x4; // messaggio, icona, suggerimento
    d.callback = WM_TRAY;
    let exe = std::env::current_exe().map(|p| wide(&p.to_string_lossy())).unwrap_or_else(|_| wide(""));
    // SAFETY: percorso terminato da zero; l'icona è quella incorporata nell'eseguibile
    d.icon = unsafe { ExtractIconW(GetModuleHandleW(null()), exe.as_ptr(), 0) };
    for (i, c) in "BuzClient".encode_utf16().enumerate() {
        d.tip[i] = c;
    }
    // SAFETY: struttura compilata sopra
    unsafe { Shell_NotifyIconW(0, &mut d) }; // NIM_ADD
}

/// Mostra la finestra del launcher (anche se era nascosta in background).
fn open(s: &State) {
    let class = wide("Window Class");
    let title = wide(&s.title);
    // SAFETY: stringhe terminate da zero
    unsafe {
        let w = FindWindowW(class.as_ptr(), title.as_ptr());
        if !w.is_null() {
            ShowWindow(w, 5);
            ShowWindow(w, 9);
            SetForegroundWindow(w);
        }
    }
    s.ctx.request_repaint();
}

unsafe extern "system" fn proc_(h: Hwnd, m: u32, w: usize, l: isize) -> isize {
    let Some(s) = STATE.get() else {
        // SAFETY: inoltro standard
        return unsafe { DefWindowProcW(h, m, w, l) };
    };
    if m == WM_TRAY {
        match l & 0xFFFF {
            WM_LBUTTONUP => open(s),
            WM_RBUTTONUP => {
                let it = crate::i18n::it();
                let (o, q) = (wide(if it { "Apri BuzClient" } else { "Open BuzClient" }), wide(if it { "Esci" } else { "Quit" }));
                // SAFETY: menu creato, usato e distrutto qui; il primo piano serve perché il menu si chiuda cliccando fuori
                let chosen = unsafe {
                    let menu = CreatePopupMenu();
                    AppendMenuW(menu, 0, OPEN, o.as_ptr());
                    AppendMenuW(menu, 0x800, 0, null()); // separatore
                    AppendMenuW(menu, 0, QUIT, q.as_ptr());
                    let mut pt = [0i32; 2];
                    GetCursorPos(&mut pt);
                    SetForegroundWindow(h);
                    let c = TrackPopupMenu(menu, 0x0100 | 0x0020, pt[0], pt[1], 0, h, null()); // TPM_RETURNCMD | TPM_BOTTOMALIGN
                    PostMessageW(h, 0, 0, 0);
                    DestroyMenu(menu);
                    c as usize
                };
                match chosen {
                    OPEN => open(s),
                    QUIT => {
                        remove();
                        (s.quit)();
                    }
                    _ => {}
                }
            }
            _ => {}
        }
        return 0;
    }
    if m == s.taskbar_created && m != 0 {
        add(h);
        return 0;
    }
    // SAFETY: inoltro standard
    unsafe { DefWindowProcW(h, m, w, l) }
}

/// Mette l'icona nell'area di notifica, con un suo thread per i messaggi. `quit` chiude del tutto il launcher.
pub fn start(ctx: egui::Context, title: &str, quit: impl Fn() + Send + Sync + 'static) {
    let title = title.to_string();
    std::thread::spawn(move || {
        let class = wide("BuzClientTray");
        // SAFETY: classe e finestra solo per i messaggi, create e usate da questo thread
        unsafe {
            let inst = GetModuleHandleW(null());
            let wc = WndClass {
                size: size_of::<WndClass>() as u32,
                style: 0,
                proc_,
                cls_extra: 0,
                wnd_extra: 0,
                instance: inst,
                icon: null_mut(),
                cursor: null_mut(),
                background: null_mut(),
                menu_name: null(),
                class_name: class.as_ptr(),
                icon_small: null_mut(),
            };
            RegisterClassExW(&wc);
            // una finestra normale ma mai mostrata: le finestre "solo messaggi" non ricevono TaskbarCreated
            let h = CreateWindowExW(0, class.as_ptr(), class.as_ptr(), 0, 0, 0, 0, 0, null_mut(), null_mut(), inst, null_mut());
            if h.is_null() {
                return;
            }
            let tc = wide("TaskbarCreated");
            let _ = STATE.set(State { ctx, title, quit: Box::new(quit), hwnd: h as usize, taskbar_created: RegisterWindowMessageW(tc.as_ptr()) });
            add(h);
            let mut msg: Msg = std::mem::zeroed();
            while GetMessageW(&mut msg, null_mut(), 0, 0) > 0 {
                TranslateMessage(&msg);
                DispatchMessageW(&msg);
            }
        }
    });
}

/// Toglie l'icona (quando il launcher si chiude davvero), così non resta un'icona fantasma.
pub fn remove() {
    if let Some(s) = STATE.get() {
        let mut d = data(s.hwnd as Hwnd);
        // SAFETY: stessa finestra e stesso id usati per aggiungerla
        unsafe { Shell_NotifyIconW(2, &mut d) }; // NIM_DELETE
    }
}

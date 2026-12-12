//! Implementazione Windows: GlobalSystemMediaTransportControlsSessionManager (SMTC).
//!
//! Un solo thread (MTA) possiede gli oggetti WinRT. Gli eventi SMTC e le righe ricevute su stdin
//! arrivano come messaggi su un canale; a ogni evento (e comunque ogni 400 ms) lo stato viene riletto
//! e al client si inviano solo le differenze. Tutte le chiamate asincrone hanno un timeout di 2 s.

use crate::apps::friendly_name;
use crate::artwork;
use crate::output::Output;
use crate::protocol::{self, Action, Controls, Incoming, Playback, SessionEntry, Track};
use base64::Engine;
use std::collections::HashSet;
use std::io::BufRead;
use std::sync::mpsc::{self, RecvTimeoutError, Sender};
use std::time::{Duration, Instant, SystemTime, UNIX_EPOCH};
use windows::Foundation::TypedEventHandler;
use windows::Media::Control::{
    GlobalSystemMediaTransportControlsSession as Session,
    GlobalSystemMediaTransportControlsSessionManager as Manager,
    GlobalSystemMediaTransportControlsSessionMediaProperties as MediaProps,
    GlobalSystemMediaTransportControlsSessionPlaybackStatus as Status,
};
use windows::Media::MediaPlaybackAutoRepeatMode;
use windows::Storage::Streams::DataReader;
use windows::Win32::System::WinRT::{RO_INIT_MULTITHREADED, RoInitialize};
use windows::core::RuntimeType;
use windows_future::{AsyncStatus, IAsyncOperation};

const ASYNC_TIMEOUT: Duration = Duration::from_secs(2);
const POLL: Duration = Duration::from_millis(400);
const IDLE_EXIT: Duration = Duration::from_secs(15);
const PLAYBACK_REFRESH: Duration = Duration::from_secs(1);
const ARTWORK_ATTEMPTS: u32 = 12;
const MAX_ARTWORK_BYTES: u64 = 16 * 1024 * 1024;

enum Msg {
    Wake,
    Line(String),
    Eof,
}

/// Attende un'operazione WinRT con timeout, senza bloccarsi per sempre se l'app non risponde.
fn wait<T: RuntimeType + 'static>(op: IAsyncOperation<T>) -> Result<T, String> {
    let start = Instant::now();
    loop {
        match op.Status() {
            Ok(s) if s == AsyncStatus::Completed => return op.GetResults().map_err(|e| e.message()),
            Ok(s) if s == AsyncStatus::Started => {
                if start.elapsed() > ASYNC_TIMEOUT {
                    let _ = op.Cancel();
                    return Err("timeout".into());
                }
                std::thread::sleep(Duration::from_millis(5));
            }
            Ok(_) => return Err("operazione annullata o fallita".into()),
            Err(e) => return Err(e.message()),
        }
    }
}

fn now_epoch_ms() -> i64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_millis() as i64).unwrap_or(0)
}

fn status_name(s: Status) -> &'static str {
    match s {
        Status::Playing => "playing",
        Status::Paused => "paused",
        Status::Stopped => "stopped",
        Status::Changing => "changing",
        Status::Opened => "opened",
        _ => "closed",
    }
}

fn repeat_name(m: MediaPlaybackAutoRepeatMode) -> &'static str {
    match m {
        MediaPlaybackAutoRepeatMode::Track => "track",
        MediaPlaybackAutoRepeatMode::List => "list",
        _ => "none",
    }
}

fn session_id(s: &Session) -> String {
    s.SourceAppUserModelId().map(|h| h.to_string()).unwrap_or_default()
}

fn session_status(s: &Session) -> &'static str {
    s.GetPlaybackInfo().and_then(|p| p.PlaybackStatus()).map(status_name).unwrap_or("closed")
}

/// Legge la copertina come byte grezzi (JPEG/PNG), se l'app ne fornisce una.
fn read_thumbnail(props: &MediaProps) -> Option<Vec<u8>> {
    let reference = props.Thumbnail().ok()?;
    let stream = wait(reference.OpenReadAsync().ok()?).ok()?;
    let size = stream.Size().ok()?;
    if size == 0 || size > MAX_ARTWORK_BYTES {
        return None;
    }
    let input = stream.GetInputStreamAt(0).ok()?;
    let reader = DataReader::CreateDataReader(&input).ok()?;
    let loaded = wait(reader.LoadAsync(size as u32).ok()?).ok()?;
    let mut buf = vec![0u8; loaded as usize];
    reader.ReadBytes(&mut buf).ok()?;
    Some(buf)
}

struct Followed {
    id: String,
    session: Session,
    tokens: [i64; 3],
}

impl Followed {
    fn unregister(&self) {
        let _ = self.session.RemoveMediaPropertiesChanged(self.tokens[0]);
        let _ = self.session.RemovePlaybackInfoChanged(self.tokens[1]);
        let _ = self.session.RemoveTimelinePropertiesChanged(self.tokens[2]);
    }
}

struct Bridge {
    manager: Manager,
    out: Output,
    tx: Sender<Msg>,
    /// Sessione scelta dall'utente dal widget; `None` = segui quella corrente di Windows.
    locked: Option<String>,
    followed: Option<Followed>,
    last_sessions: Option<(Option<String>, Vec<SessionEntry>)>,
    last_track: Option<Track>,
    track_key: String,
    art_hash: Option<String>,
    art_attempts: u32,
    sent_art: HashSet<String>,
    last_playback: Option<Playback>,
    last_playback_sent: Instant,
}

impl Bridge {
    fn sessions(&self) -> Vec<Session> {
        let mut v = Vec::new();
        if let Ok(list) = self.manager.GetSessions()
            && let Ok(n) = list.Size()
        {
            for i in 0..n {
                if let Ok(s) = list.GetAt(i) {
                    v.push(s);
                }
            }
        }
        v
    }

    fn follow(&mut self, target: Option<(String, Session)>) {
        if let Some(old) = self.followed.take() {
            old.unregister();
        }
        self.last_track = None;
        self.last_playback = None;
        self.track_key.clear();
        self.art_hash = None;
        self.art_attempts = 0;
        let Some((id, session)) = target else {
            self.out.send(&protocol::no_track());
            return;
        };
        let tx1 = self.tx.clone();
        let tx2 = self.tx.clone();
        let tx3 = self.tx.clone();
        let t0 = session
            .MediaPropertiesChanged(&TypedEventHandler::new(move |_, _| {
                let _ = tx1.send(Msg::Wake);
                Ok(())
            }))
            .unwrap_or(0);
        let t1 = session
            .PlaybackInfoChanged(&TypedEventHandler::new(move |_, _| {
                let _ = tx2.send(Msg::Wake);
                Ok(())
            }))
            .unwrap_or(0);
        let t2 = session
            .TimelinePropertiesChanged(&TypedEventHandler::new(move |_, _| {
                let _ = tx3.send(Msg::Wake);
                Ok(())
            }))
            .unwrap_or(0);
        self.followed = Some(Followed { id, session, tokens: [t0, t1, t2] });
    }

    /// Rilegge lo stato e invia al client ciò che è cambiato.
    fn poll(&mut self) {
        let all = self.sessions();
        let entries: Vec<SessionEntry> = all
            .iter()
            .map(|s| {
                let id = session_id(s);
                SessionEntry { app: friendly_name(&id), id, status: session_status(s) }
            })
            .collect();
        let current = self.manager.GetCurrentSession().ok().map(|s| session_id(&s));
        let snapshot = (current.clone(), entries.clone());
        if self.last_sessions.as_ref() != Some(&snapshot) {
            self.out.send(&protocol::sessions(current.as_deref(), &entries));
            self.last_sessions = Some(snapshot);
        }

        // quale sessione seguire: quella scelta a mano, poi un'app di musica (la corrente, una in riproduzione, una
        // qualsiasi). I browser solo se scelti a mano: altrimenti comparirebbe ogni video di YouTube.
        let pick = |id: &str| all.iter().position(|s| session_id(s) == id);
        let music = |i: &usize| !crate::apps::is_browser(&entries[*i].id);
        let index = self
            .locked
            .as_deref()
            .and_then(pick)
            .or_else(|| current.as_deref().and_then(pick).filter(music))
            .or_else(|| (0..entries.len()).filter(music).find(|&i| entries[i].status == "playing"))
            .or_else(|| (0..entries.len()).find(music));
        let target_id = index.map(|i| entries[i].id.clone());
        if target_id.as_deref() != self.followed.as_ref().map(|f| f.id.as_str()) {
            let target = index.map(|i| (entries[i].id.clone(), all[i].clone()));
            self.follow(target);
        }
        let Some(f) = self.followed.as_ref() else {
            return;
        };
        let session = f.session.clone();
        let id = f.id.clone();
        self.read_track(&session, &id);
        self.read_playback(&session, &id);
    }

    fn read_track(&mut self, session: &Session, id: &str) {
        let Ok(props) = session.TryGetMediaPropertiesAsync().map_err(|e| e.message()).and_then(wait) else {
            return;
        };
        let text = |r: windows::core::Result<windows::core::HSTRING>| r.map(|h| h.to_string()).unwrap_or_default();
        let title = text(props.Title());
        let artist = text(props.Artist());
        let album = text(props.AlbumTitle());
        let album_artist = text(props.AlbumArtist());
        let duration_ms = session
            .GetTimelineProperties()
            .map(|t| {
                let start = t.StartTime().map(|v| v.Duration).unwrap_or(0);
                let end = t.EndTime().map(|v| v.Duration).unwrap_or(0);
                ((end - start) / 10_000).max(0)
            })
            .unwrap_or(0);

        let key = format!("{id}\u{1}{title}\u{1}{artist}\u{1}{album}");
        if key != self.track_key {
            self.track_key = key;
            self.art_hash = None;
            self.art_attempts = 0;
        }
        // alcune app pubblicano la copertina qualche istante dopo il titolo: si riprova per un po'
        if self.art_hash.is_none() && self.art_attempts < ARTWORK_ATTEMPTS {
            self.art_attempts += 1;
            if let Some(art) = read_thumbnail(&props).and_then(|b| artwork::process(&b)) {
                if self.sent_art.insert(art.hash.clone()) {
                    let b64 = base64::engine::general_purpose::STANDARD.encode(&art.png);
                    self.out.send(&protocol::artwork(&art.hash, &b64, &art.dominant));
                }
                self.art_hash = Some(art.hash);
            }
        }
        if title.is_empty() && artist.is_empty() {
            if self.last_track.is_some() {
                self.out.send(&protocol::no_track());
                self.last_track = None;
            }
            return;
        }
        let track = Track {
            session: id.to_string(),
            title,
            artist,
            album,
            album_artist,
            duration_ms,
            artwork_hash: self.art_hash.clone(),
        };
        if self.last_track.as_ref() != Some(&track) {
            self.out.send(&protocol::track(&track));
            self.last_track = Some(track);
        }
    }

    fn read_playback(&mut self, session: &Session, id: &str) {
        let Ok(info) = session.GetPlaybackInfo() else {
            return;
        };
        let status = info.PlaybackStatus().map(status_name).unwrap_or("closed");
        let controls = info
            .Controls()
            .map(|c| Controls {
                play: c.IsPlayEnabled().unwrap_or(false),
                pause: c.IsPauseEnabled().unwrap_or(false),
                next: c.IsNextEnabled().unwrap_or(false),
                previous: c.IsPreviousEnabled().unwrap_or(false),
                seek: c.IsPlaybackPositionEnabled().unwrap_or(false),
                shuffle: c.IsShuffleEnabled().unwrap_or(false),
                repeat: c.IsRepeatEnabled().unwrap_or(false),
            })
            .unwrap_or_default();
        let shuffle = info.IsShuffleActive().and_then(|r| r.Value()).unwrap_or(false);
        let repeat = info.AutoRepeatMode().and_then(|r| r.Value()).map(repeat_name).unwrap_or("none");
        let (position_ms, updated) = session
            .GetTimelineProperties()
            .map(|t| {
                let start = t.StartTime().map(|v| v.Duration).unwrap_or(0);
                let pos = t.Position().map(|v| v.Duration).unwrap_or(0);
                let ut = t.LastUpdatedTime().map(|d| d.UniversalTime).unwrap_or(0);
                let updated = if ut > 0 { protocol::filetime_to_epoch_ms(ut) } else { now_epoch_ms() };
                (((pos - start) / 10_000).max(0), updated)
            })
            .unwrap_or((0, now_epoch_ms()));
        let p = Playback {
            session: id.to_string(),
            status,
            position_ms,
            updated_at_epoch_ms: updated,
            shuffle,
            repeat,
            controls,
        };
        let changed = match &self.last_playback {
            None => true,
            Some(last) => {
                !last.same_state(&p)
                    || last.position_ms != p.position_ms
                    || last.updated_at_epoch_ms != p.updated_at_epoch_ms
            }
        };
        let refresh = status == "playing" && self.last_playback_sent.elapsed() >= PLAYBACK_REFRESH;
        if changed || refresh {
            self.out.send(&protocol::playback(&p));
            self.last_playback_sent = Instant::now();
            self.last_playback = Some(p);
        }
    }

    fn command(&mut self, req_id: i64, session: Option<String>, action: Action, value: Option<i64>) {
        // una sessione indicata ma sparita NON ricade su quella seguita: il comando non deve finire
        // per sbaglio su un'altra app
        let target = match session {
            Some(id) => self.sessions().into_iter().find(|s| session_id(s) == id),
            None => self.followed.as_ref().map(|f| f.session.clone()),
        };
        let Some(s) = target else {
            self.out.send(&protocol::result(req_id, false, Some("no_session")));
            return;
        };
        let op = match action {
            Action::Toggle => s.TryTogglePlayPauseAsync(),
            Action::Play => s.TryPlayAsync(),
            Action::Pause => s.TryPauseAsync(),
            Action::Next => s.TrySkipNextAsync(),
            Action::Previous => s.TrySkipPreviousAsync(),
            Action::Seek => {
                let start = s.GetTimelineProperties().and_then(|t| t.StartTime()).map(|v| v.Duration).unwrap_or(0);
                s.TryChangePlaybackPositionAsync(start + value.unwrap_or(0).max(0) * 10_000)
            }
            Action::Shuffle => {
                let current = s
                    .GetPlaybackInfo()
                    .and_then(|i| i.IsShuffleActive())
                    .and_then(|r| r.Value())
                    .unwrap_or(false);
                s.TryChangeShuffleActiveAsync(value.map(|v| v != 0).unwrap_or(!current))
            }
            Action::Repeat => {
                let current = s
                    .GetPlaybackInfo()
                    .and_then(|i| i.AutoRepeatMode())
                    .and_then(|r| r.Value())
                    .unwrap_or(MediaPlaybackAutoRepeatMode::None);
                // ciclo: nessuna → playlist → brano → nessuna
                let next = match value {
                    Some(v) => MediaPlaybackAutoRepeatMode(v.clamp(0, 2) as i32),
                    None => match current {
                        MediaPlaybackAutoRepeatMode::None => MediaPlaybackAutoRepeatMode::List,
                        MediaPlaybackAutoRepeatMode::List => MediaPlaybackAutoRepeatMode::Track,
                        _ => MediaPlaybackAutoRepeatMode::None,
                    },
                };
                s.TryChangeAutoRepeatModeAsync(next)
            }
        };
        let outcome = op.map_err(|e| e.message()).and_then(wait);
        match outcome {
            Ok(true) => self.out.send(&protocol::result(req_id, true, None)),
            Ok(false) => self.out.send(&protocol::result(req_id, false, Some("unsupported"))),
            Err(e) => self.out.send(&protocol::result(req_id, false, Some(&e))),
        }
        let _ = self.tx.send(Msg::Wake);
    }
}

pub fn run(dump: bool) -> i32 {
    let out = Output::new(dump);
    unsafe {
        let _ = RoInitialize(RO_INIT_MULTITHREADED);
    }
    out.send(&protocol::hello());
    let manager = match Manager::RequestAsync().map_err(|e| e.message()).and_then(wait) {
        Ok(m) => m,
        Err(e) => {
            out.send(&protocol::error(&format!("SMTC non disponibile: {e}")));
            return 1;
        }
    };

    let (tx, rx) = mpsc::channel::<Msg>();
    {
        let tx = tx.clone();
        std::thread::spawn(move || {
            let stdin = std::io::stdin();
            for line in stdin.lock().lines() {
                match line {
                    Ok(l) => {
                        if tx.send(Msg::Line(l)).is_err() {
                            return;
                        }
                    }
                    Err(_) => break,
                }
            }
            let _ = tx.send(Msg::Eof);
        });
    }

    let mut bridge = Bridge {
        manager,
        out,
        tx: tx.clone(),
        locked: None,
        followed: None,
        last_sessions: None,
        last_track: None,
        track_key: String::new(),
        art_hash: None,
        art_attempts: 0,
        sent_art: HashSet::new(),
        last_playback: None,
        last_playback_sent: Instant::now(),
    };
    let manager_handler = {
        let tx = tx.clone();
        TypedEventHandler::new(move |_, _| {
            let _ = tx.send(Msg::Wake);
            Ok(())
        })
    };
    let _ = bridge.manager.CurrentSessionChanged(&manager_handler);
    let sessions_handler = {
        let tx = tx.clone();
        TypedEventHandler::new(move |_, _| {
            let _ = tx.send(Msg::Wake);
            Ok(())
        })
    };
    let _ = bridge.manager.SessionsChanged(&sessions_handler);

    let mut last_input = Instant::now();
    bridge.poll();
    loop {
        match rx.recv_timeout(POLL) {
            Ok(Msg::Line(line)) => {
                last_input = Instant::now();
                if line.trim().is_empty() {
                    continue;
                }
                match protocol::parse_incoming(&line) {
                    Ok(Incoming::Ping) => {}
                    Ok(Incoming::Select(s)) => {
                        bridge.locked = s;
                        bridge.poll();
                    }
                    Ok(Incoming::Command { req_id, session, action, value }) => bridge.command(req_id, session, action, value),
                    Err(e) => bridge.out.send(&protocol::error(&e)),
                }
                continue;
            }
            Ok(Msg::Eof) => {
                if !dump {
                    return 0;
                }
            }
            Ok(Msg::Wake) => {
                // raggruppa raffiche di eventi in un'unica lettura
                std::thread::sleep(Duration::from_millis(30));
                while let Ok(m) = rx.try_recv() {
                    if !matches!(m, Msg::Wake) {
                        // righe di stdin e chiusura vanno gestite: rimesse in coda
                        let _ = bridge.tx.send(m);
                        break;
                    }
                }
            }
            Err(RecvTimeoutError::Timeout) => {}
            Err(RecvTimeoutError::Disconnected) => return 0,
        }
        if !dump && last_input.elapsed() > IDLE_EXIT {
            return 0;
        }
        bridge.poll();
    }
}

//! Protocollo NDJSON fra bridge e client (vedi docs/PROTOCOL.md). Un oggetto JSON per riga.

use serde_json::{Value, json};

pub const VERSION: u32 = 1;

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct SessionEntry {
    pub id: String,
    pub app: String,
    pub status: &'static str,
}

#[derive(Clone, Debug, PartialEq, Eq, Default)]
pub struct Track {
    pub session: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub album_artist: String,
    pub duration_ms: i64,
    pub artwork_hash: Option<String>,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Default)]
pub struct Controls {
    pub play: bool,
    pub pause: bool,
    pub next: bool,
    pub previous: bool,
    pub seek: bool,
    pub shuffle: bool,
    pub repeat: bool,
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct Playback {
    pub session: String,
    pub status: &'static str,
    pub position_ms: i64,
    pub updated_at_epoch_ms: i64,
    pub shuffle: bool,
    pub repeat: &'static str,
    pub controls: Controls,
}

impl Playback {
    /// Uguale a meno della posizione: serve a capire se è cambiato qualcosa oltre al tempo che scorre.
    pub fn same_state(&self, other: &Playback) -> bool {
        self.session == other.session
            && self.status == other.status
            && self.shuffle == other.shuffle
            && self.repeat == other.repeat
            && self.controls == other.controls
    }
}

pub fn hello() -> Value {
    json!({"type": "hello", "version": VERSION, "platform": "windows"})
}

pub fn sessions(current: Option<&str>, list: &[SessionEntry]) -> Value {
    let list: Vec<Value> = list
        .iter()
        .map(|s| json!({"id": s.id, "app": s.app, "status": s.status}))
        .collect();
    json!({"type": "sessions", "current": current, "list": list})
}

pub fn track(t: &Track) -> Value {
    json!({
        "type": "track",
        "session": t.session,
        "title": t.title,
        "artist": t.artist,
        "album": t.album,
        "albumArtist": t.album_artist,
        "durationMs": t.duration_ms,
        "artworkHash": t.artwork_hash,
    })
}

/// Nessun brano: la sessione seguita è sparita o non c'è niente in riproduzione.
pub fn no_track() -> Value {
    json!({"type": "track", "session": Value::Null})
}

pub fn artwork(hash: &str, png_base64: &str, dominant: &str) -> Value {
    json!({"type": "artwork", "hash": hash, "pngBase64": png_base64, "dominantColor": dominant})
}

pub fn playback(p: &Playback) -> Value {
    let c = &p.controls;
    json!({
        "type": "playback",
        "session": p.session,
        "status": p.status,
        "positionMs": p.position_ms,
        "updatedAtEpochMs": p.updated_at_epoch_ms,
        "shuffle": p.shuffle,
        "repeat": p.repeat,
        "controls": {
            "play": c.play, "pause": c.pause, "next": c.next, "previous": c.previous,
            "seek": c.seek, "shuffle": c.shuffle, "repeat": c.repeat,
        },
    })
}

pub fn result(req_id: i64, ok: bool, error: Option<&str>) -> Value {
    match error {
        Some(e) => json!({"type": "result", "reqId": req_id, "ok": ok, "error": e}),
        None => json!({"type": "result", "reqId": req_id, "ok": ok}),
    }
}

pub fn error(message: &str) -> Value {
    json!({"type": "error", "message": message})
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Action {
    Toggle,
    Play,
    Pause,
    Next,
    Previous,
    Seek,
    Shuffle,
    Repeat,
}

#[derive(Clone, Debug, PartialEq)]
pub enum Incoming {
    Command { req_id: i64, session: Option<String>, action: Action, value: Option<i64> },
    /// `None` = torna a seguire la sessione corrente di Windows.
    Select(Option<String>),
    Ping,
}

/// Interpreta una riga ricevuta dal client. Righe vuote o sconosciute → `Err` con il motivo.
pub fn parse_incoming(line: &str) -> Result<Incoming, String> {
    let v: Value = serde_json::from_str(line).map_err(|e| format!("JSON non valido: {e}"))?;
    let kind = v.get("type").and_then(Value::as_str).ok_or("campo 'type' mancante")?;
    match kind {
        "ping" => Ok(Incoming::Ping),
        "select" => Ok(Incoming::Select(v.get("session").and_then(Value::as_str).map(str::to_string))),
        "cmd" => {
            let req_id = v.get("reqId").and_then(Value::as_i64).unwrap_or(0);
            let action = match v.get("action").and_then(Value::as_str).unwrap_or("") {
                "toggle" => Action::Toggle,
                "play" => Action::Play,
                "pause" => Action::Pause,
                "next" => Action::Next,
                "previous" => Action::Previous,
                "seek" => Action::Seek,
                "shuffle" => Action::Shuffle,
                "repeat" => Action::Repeat,
                other => return Err(format!("azione sconosciuta: {other}")),
            };
            Ok(Incoming::Command {
                req_id,
                session: v.get("session").and_then(Value::as_str).map(str::to_string),
                action,
                value: v.get("value").and_then(Value::as_i64),
            })
        }
        other => Err(format!("tipo sconosciuto: {other}")),
    }
}

/// `DateTime.UniversalTime` di WinRT (tick da 100 ns dal 1601) → millisecondi Unix.
pub fn filetime_to_epoch_ms(universal_time: i64) -> i64 {
    const EPOCH_DIFF_TICKS: i64 = 116_444_736_000_000_000;
    (universal_time - EPOCH_DIFF_TICKS) / 10_000
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_commands() {
        assert_eq!(parse_incoming(r#"{"type":"ping"}"#), Ok(Incoming::Ping));
        assert_eq!(
            parse_incoming(r#"{"type":"cmd","reqId":7,"session":"Spotify.exe","action":"seek","value":120000}"#),
            Ok(Incoming::Command { req_id: 7, session: Some("Spotify.exe".into()), action: Action::Seek, value: Some(120000) })
        );
        assert_eq!(
            parse_incoming(r#"{"type":"cmd","reqId":1,"action":"toggle"}"#),
            Ok(Incoming::Command { req_id: 1, session: None, action: Action::Toggle, value: None })
        );
        assert_eq!(parse_incoming(r#"{"type":"select","session":"chrome"}"#), Ok(Incoming::Select(Some("chrome".into()))));
        assert_eq!(parse_incoming(r#"{"type":"select","session":null}"#), Ok(Incoming::Select(None)));
    }

    #[test]
    fn rejects_bad_input() {
        assert!(parse_incoming("").is_err());
        assert!(parse_incoming("{}").is_err());
        assert!(parse_incoming(r#"{"type":"cmd","action":"explode"}"#).is_err());
        assert!(parse_incoming(r#"{"type":"boh"}"#).is_err());
    }

    #[test]
    fn messages_have_expected_shape() {
        let t = Track {
            session: "Spotify.exe".into(),
            title: "Song".into(),
            artist: "Artist".into(),
            duration_ms: 215_000,
            artwork_hash: Some("a1b2".into()),
            ..Default::default()
        };
        let v = track(&t);
        assert_eq!(v["type"], "track");
        assert_eq!(v["durationMs"], 215_000);
        assert_eq!(v["artworkHash"], "a1b2");
        assert_eq!(v["albumArtist"], "");

        let p = Playback {
            session: "Spotify.exe".into(),
            status: "playing",
            position_ms: 42_150,
            updated_at_epoch_ms: 1,
            shuffle: false,
            repeat: "none",
            controls: Controls { play: true, next: true, ..Default::default() },
        };
        let v = playback(&p);
        assert_eq!(v["controls"]["next"], true);
        assert_eq!(v["controls"]["seek"], false);
        assert_eq!(serde_json::to_string(&hello()).unwrap(), r#"{"platform":"windows","type":"hello","version":1}"#);
        assert_eq!(result(3, false, Some("unsupported"))["error"], "unsupported");
    }

    #[test]
    fn same_state_ignores_position() {
        let a = Playback {
            session: "x".into(),
            status: "playing",
            position_ms: 1,
            updated_at_epoch_ms: 1,
            shuffle: false,
            repeat: "none",
            controls: Controls::default(),
        };
        let mut b = a.clone();
        b.position_ms = 5000;
        assert!(a.same_state(&b));
        b.status = "paused";
        assert!(!a.same_state(&b));
    }

    #[test]
    fn filetime_conversion() {
        // 2024-11-22T02:40:00Z
        assert_eq!(filetime_to_epoch_ms(133_767_168_000_000_000), 1_732_243_200_000);
    }
}

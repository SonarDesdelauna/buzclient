//! Nome leggibile dell'app a partire dal `SourceAppUserModelId` della sessione SMTC.

/// Restituisce un nome amichevole ("Spotify", "Apple Music", "Google Chrome"…) per l'id dell'app.
pub fn friendly_name(aumid: &str) -> String {
    let lower = aumid.to_ascii_lowercase();
    const KNOWN: &[(&str, &str)] = &[
        ("spotify", "Spotify"),
        ("applemusic", "Apple Music"),
        ("itunes", "iTunes"),
        ("zunemusic", "Media Player"),
        ("zunevideo", "Film e TV"),
        ("msedge", "Microsoft Edge"),
        ("chrome", "Google Chrome"),
        ("firefox", "Firefox"),
        ("opera", "Opera"),
        ("brave", "Brave"),
        ("vivaldi", "Vivaldi"),
        ("vlc", "VLC"),
        ("deezer", "Deezer"),
        ("tidal", "TIDAL"),
        ("amazonmusic", "Amazon Music"),
        ("foobar2000", "foobar2000"),
        ("musicbee", "MusicBee"),
        ("aimp", "AIMP"),
        ("youtubemusic", "YouTube Music"),
        ("soundcloud", "SoundCloud"),
    ];
    for (needle, name) in KNOWN {
        if lower.contains(needle) {
            return (*name).to_string();
        }
    }
    // "Pacchetto_hash!App" → "Pacchetto"; "C:\…\player.exe" → "player"
    let mut s = aumid;
    if let Some(i) = s.find('!') {
        s = &s[..i];
    }
    if let Some(i) = s.rfind(['\\', '/']) {
        s = &s[i + 1..];
    }
    if let Some(i) = s.find('_') {
        s = &s[..i];
    }
    if let Some(i) = s.rfind('.') {
        let ext = &s[i + 1..];
        if ext.eq_ignore_ascii_case("exe") {
            s = &s[..i];
        } else if s.contains('.') {
            // "Editore.NomeApp" → "NomeApp"
            s = ext;
        }
    }
    if s.is_empty() { aumid.to_string() } else { s.to_string() }
}

/// Vero per i browser: le loro sessioni sono spesso video, non musica.
pub fn is_browser(aumid: &str) -> bool {
    let lower = aumid.to_ascii_lowercase();
    ["msedge", "chrome", "firefox", "opera", "brave", "vivaldi", "arc.exe", "thebrowser", "zen.exe", "luma"]
        .iter()
        .any(|b| lower.contains(b))
}

#[cfg(test)]
mod tests {
    use super::{friendly_name, is_browser};

    #[test]
    fn browsers_are_recognised() {
        assert!(is_browser("Chrome"));
        assert!(is_browser("Brave"));
        assert!(is_browser("MSEdge"));
        assert!(!is_browser("Spotify.exe"));
        assert!(!is_browser("AppleInc.AppleMusicWin_nzyj5cx40ttqa!App"));
    }

    #[test]
    fn known_apps() {
        assert_eq!(friendly_name("Spotify.exe"), "Spotify");
        assert_eq!(friendly_name("AppleInc.AppleMusicWin_nzyj5cx40ttqa!App"), "Apple Music");
        assert_eq!(friendly_name("chrome"), "Google Chrome");
        assert_eq!(friendly_name("MSEdge"), "Microsoft Edge");
        assert_eq!(friendly_name("308046B0AF4A39CB"), "308046B0AF4A39CB");
        assert_eq!(friendly_name("Microsoft.ZuneMusic_8wekyb3d8bbwe!Microsoft.ZuneMusic"), "Media Player");
    }

    #[test]
    fn unknown_apps_are_cleaned() {
        assert_eq!(friendly_name("C:\\Programmi\\Player\\coolplayer.exe"), "coolplayer");
        assert_eq!(friendly_name("Contoso.Radio_abc123!App"), "Radio");
        assert_eq!(friendly_name("radio.exe"), "radio");
    }
}

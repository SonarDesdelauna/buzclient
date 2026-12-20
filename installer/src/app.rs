//! L'app "BuzClient" installata sul PC: una copia di questo exe, con le icone sul desktop e nel menu Start e la voce
//! tra le app di Windows. Aprendola compare il launcher (`launcher.rs`).

use std::fs;
use std::os::windows::process::CommandExt;
use std::path::{Path, PathBuf};
use std::process::Command;

const EXE: &str = "BuzClient.exe";
const NO_WINDOW: u32 = 0x0800_0000;
const STORE_PACKAGE: &str = "Microsoft.4297127D64EC6_8wekyb3d8bbwe";

/// Dove finisce l'app. Nelle prove tutto sta sotto una cartella a parte, con una voce di registro diversa.
pub struct Target {
    dir: PathBuf,
    /// File scaricati del gioco, account e impostazioni del launcher.
    pub data: PathBuf,
    /// Vuote: quelle vere di Windows.
    desktop: PathBuf,
    start_menu: PathBuf,
    key: &'static str,
    /// Nelle prove: la cartella da cui vengono le altre, da ripassare all'app che si riapre dopo un aggiornamento.
    pub test_root: Option<PathBuf>,
}

impl Target {
    pub fn user() -> Self {
        let local = std::env::var_os("LOCALAPPDATA").map(PathBuf::from).unwrap_or_else(|| PathBuf::from("."));
        // nell'app dello Store Windows sposta di nascosto i file di AppData nella cartella del pacchetto, ma Java (avviato
        // da noi) non sempre li vede lì: si usa direttamente la cartella vera, la stessa in cui finivano già i file
        let data = match crate::win::package_family() {
            Some(family) => local.join("Packages").join(family).join("LocalCache").join("Local").join("BuzClient"),
            None => local.join("BuzClient"),
        };
        Self { dir: local.join("Programs").join("BuzClient"), data, desktop: PathBuf::new(), start_menu: PathBuf::new(), key: "BuzClient", test_root: None }
    }

    pub fn test(root: &Path) -> Self {
        Self { dir: root.join("app"), data: root.join("data"), desktop: root.join("desktop"), start_menu: root.join("start"), key: "BuzClientTest", test_root: Some(root.to_path_buf()) }
    }

    pub fn exe(&self) -> PathBuf {
        self.dir.join(EXE)
    }
}

/// I percorsi passano dalle variabili d'ambiente: così spazi e apici non possono rompere lo script.
fn powershell(script: &str, target: &Target, mc_dir: &Path) -> Command {
    let mut c = Command::new("powershell.exe");
    c.args(["-NoProfile", "-NonInteractive", "-Command", script])
        .env("BUZ_EXE", target.exe())
        .env("BUZ_DIR", &target.dir)
        .env("BUZ_DESKTOP", &target.desktop)
        .env("BUZ_START", &target.start_menu)
        .env("BUZ_KEY", target.key)
        .env("BUZ_VERSION", crate::install::MOD_VERSION)
        .env("BUZ_MC", mc_dir.to_string_lossy().trim_end_matches(['\\', '/']))
        .creation_flags(NO_WINDOW);
    c
}

const FOLDERS: &str = "$ErrorActionPreference='Stop'
$places = @($env:BUZ_DESKTOP, $env:BUZ_START)
if (-not $places[0]) { $places[0] = [Environment]::GetFolderPath('Desktop') }
if (-not $places[1]) { $places[1] = [Environment]::GetFolderPath('Programs') }
$key = 'HKCU:\\Software\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\' + $env:BUZ_KEY
";

const CREATE: &str = r#"
$shell = New-Object -ComObject WScript.Shell
foreach ($p in $places) {
  New-Item -ItemType Directory -Force -Path $p | Out-Null
  $l = $shell.CreateShortcut((Join-Path $p 'BuzClient.lnk'))
  $l.TargetPath = $env:BUZ_EXE
  $l.Arguments = '--app "' + $env:BUZ_MC + '"'
  $l.WorkingDirectory = $env:BUZ_DIR
  $l.IconLocation = $env:BUZ_EXE + ',0'
  $l.Description = 'BuzClient'
  $l.Save()
}
New-Item -Force -Path $key | Out-Null
$q = '"' + $env:BUZ_EXE + '"'
Set-ItemProperty $key DisplayName 'BuzClient'
Set-ItemProperty $key DisplayVersion $env:BUZ_VERSION
Set-ItemProperty $key Publisher 'BuzClient'
Set-ItemProperty $key DisplayIcon $env:BUZ_EXE
Set-ItemProperty $key InstallLocation $env:BUZ_DIR
Set-ItemProperty $key UninstallString ($q + ' --uninstall "' + $env:BUZ_MC + '"')
Set-ItemProperty $key EstimatedSize ([int]((Get-Item -LiteralPath $env:BUZ_EXE).Length / 1024)) -Type DWord
Set-ItemProperty $key NoModify 1 -Type DWord
Set-ItemProperty $key NoRepair 1 -Type DWord
"#;

const REMOVE: &str = r#"
foreach ($p in $places) {
  $l = Join-Path $p 'BuzClient.lnk'
  if (Test-Path -LiteralPath $l) { Remove-Item -LiteralPath $l }
}
if (Test-Path $key) { Remove-Item $key }
"#;

/// Aspetta che l'exe si chiuda, poi lo cancella; la cartella va via solo se è vuota.
const REMOVE_SELF: &str = r#"
Wait-Process -Id $env:BUZ_PID -ErrorAction SilentlyContinue
Start-Sleep -Milliseconds 500
Remove-Item -LiteralPath $env:BUZ_EXE -ErrorAction SilentlyContinue
if (-not (Get-ChildItem -LiteralPath $env:BUZ_DIR -Force)) { Remove-Item -LiteralPath $env:BUZ_DIR }
"#;

fn run(mut c: Command, what: &str) -> Result<(), String> {
    let out = c.output().map_err(|e| format!("{what}: {e}"))?;
    if out.status.success() { Ok(()) } else { Err(format!("{what}: {}", String::from_utf8_lossy(&out.stderr).trim())) }
}

fn is_self(exe: &Path) -> bool {
    let here = std::env::current_exe().and_then(fs::canonicalize);
    matches!((here, fs::canonicalize(exe)), (Ok(a), Ok(b)) if a == b)
}

pub fn create(target: &Target, mc_dir: &Path) -> Result<(), String> {
    let exe = target.exe();
    if !is_self(&exe) {
        let me = std::env::current_exe().map_err(|e| format!("impossibile trovare l'installer: {e}"))?;
        fs::create_dir_all(&target.dir).map_err(|e| lf!("impossibile creare {}: {e}", "can't create {}: {e}", target.dir.display()))?;
        fs::copy(me, &exe).map_err(|e| lf!("impossibile copiare l'app (se BuzClient è aperto, chiudilo): {e}", "can't copy the app (if BuzClient is open, close it): {e}"))?;
    }
    run(powershell(&format!("{FOLDERS}{CREATE}"), target, mc_dir), l!("impossibile creare le icone dell'app", "can't create the app icons"))
}

pub fn remove(target: &Target, mc_dir: &Path) -> Result<(), String> {
    run(powershell(&format!("{FOLDERS}{REMOVE}"), target, mc_dir), l!("impossibile rimuovere le icone dell'app", "can't remove the app icons"))?;
    let exe = target.exe();
    if is_self(&exe) {
        powershell(REMOVE_SELF, target, mc_dir)
            .env("BUZ_PID", std::process::id().to_string())
            .spawn()
            .map_err(|e| lf!("impossibile rimuovere l'app: {e}", "can't remove the app: {e}"))?;
    } else if exe.exists() {
        fs::remove_file(&exe).map_err(|e| lf!("impossibile rimuovere {}: {e}", "can't remove {}: {e}", exe.display()))?;
        let _ = fs::remove_dir(&target.dir);
    }
    Ok(())
}

pub fn store_launcher_installed() -> bool {
    std::env::var_os("LOCALAPPDATA").is_some_and(|l| PathBuf::from(l).join("Packages").join(STORE_PACKAGE).is_dir())
}

pub fn official_launcher_installed() -> bool {
    let exe = |var| std::env::var_os(var).is_some_and(|b| PathBuf::from(b).join("Minecraft Launcher").join("MinecraftLauncher.exe").is_file());
    store_launcher_installed() || exe("ProgramFiles(x86)") || exe("ProgramFiles")
}

/// I file scaricati e gli account salvati; mondi e impostazioni di gioco stanno altrove e restano.
pub fn remove_data(target: &Target) -> Result<(), String> {
    if target.data.exists() {
        fs::remove_dir_all(&target.data).map_err(|e| lf!("impossibile rimuovere {} (il gioco è aperto?): {e}", "can't remove {} (is the game open?): {e}", target.data.display()))?;
    }
    Ok(())
}

/// Apre una cartella o una pagina web con il programma predefinito.
pub fn open(what: impl AsRef<std::ffi::OsStr>) {
    crate::win::open(what.as_ref());
}

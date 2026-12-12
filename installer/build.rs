//! Build script dell'installer:
//! - legge le versioni da `../gradle.properties` (unica fonte di verità) e le espone come variabili d'ambiente;
//! - controlla che il jar della mod sia stato copiato in `assets/` (lo fa il task Gradle `:installer:dist`);
//! - incorpora icona e metadati nell'eseguibile Windows.

use std::{collections::HashMap, fs, path::Path};

fn main() {
    let props_path = Path::new("../gradle.properties");
    println!("cargo:rerun-if-changed=../gradle.properties");
    println!("cargo:rerun-if-changed=assets/buzclient.jar");
    println!("cargo:rerun-if-changed=../branding/buzclient.ico");

    let text = fs::read_to_string(props_path).expect("impossibile leggere ../gradle.properties");
    let props: HashMap<&str, &str> = text
        .lines()
        .map(str::trim)
        .filter(|l| !l.is_empty() && !l.starts_with('#'))
        .filter_map(|l| l.split_once('='))
        .map(|(k, v)| (k.trim(), v.trim()))
        .collect();
    for (key, env) in [
        ("minecraft_version", "BUZ_MC_VERSION"),
        ("old_minecraft_version", "BUZ_OLD_MC_VERSION"),
        ("loader_version", "BUZ_LOADER_VERSION"),
        ("mod_version", "BUZ_MOD_VERSION"),
    ] {
        let value = props.get(key).unwrap_or_else(|| panic!("{key} mancante in gradle.properties"));
        println!("cargo:rustc-env={env}={value}");
    }

    println!("cargo:rerun-if-changed=assets/buzclient-old.jar");
    println!("cargo:rerun-if-changed=assets/buzclient-1.8.9.jar");
    if !Path::new("assets/buzclient.jar").exists() || !Path::new("assets/buzclient-old.jar").exists() || !Path::new("assets/buzclient-1.8.9.jar").exists() {
        panic!(
            "i jar della mod in assets/ non ci sono: compila l'installer con `./gradlew :installer:dist` \
             (che compila la mod e la copia qui) invece di `cargo build` diretto."
        );
    }

    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("windows") {
        let version = props["mod_version"];
        let mut res = winresource::WindowsResource::new();
        res.set_icon("../branding/buzclient.ico")
            .set("ProductName", "BuzClient")
            .set("FileDescription", "BuzClient")
            .set("CompanyName", "BuzClient")
            .set("LegalCopyright", "BuzClient — non affiliato a Mojang o Microsoft")
            .set("ProductVersion", version)
            .set("FileVersion", version);
        res.compile().expect("impossibile incorporare le risorse Windows (icona)");
    }
}

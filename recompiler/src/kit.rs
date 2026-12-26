//! the kit's build of a game for the handhelds without a container, what
//! scripts/container/inside.sh does: the game unpacked when it is a Z3DS
//! one, recompiled, its shaders found, and Apricot Native put together
//! around it in the output folder from the kit's own files.

use std::path::{Path, PathBuf};

use crate::abi;
use crate::abi::folders::Folders;
use crate::build::{self, Event};
use crate::decrypt::{self, Keys};

/// the version a game was built with, in its folder.
pub const BUILT: &str = "built.txt";

/// where the system font and the Mii placeholder come from, Azahar's
/// open-source archives as C headers.
const FONT_URL: &str = "https://raw.githubusercontent.com/azahar-emu/azahar/c9e1e946a0b5d30a58ae14dee83c1f203a49622d/externals/open_source_archives/include/shared_font.app.romfs.h";
const MII_URL: &str = "https://raw.githubusercontent.com/azahar-emu/azahar/c9e1e946a0b5d30a58ae14dee83c1f203a49622d/externals/open_source_archives/include/mii.app.romfs.h";

#[derive(Clone, Copy)]
pub struct Kit<'a> {
    pub rom: &'a Path,
    /// the folder the card's "Apricot Native" folder goes in.
    pub out: &'a Path,
    /// the kit's files: titles, scripts/device, the licences, and the
    /// handheld's engine at bin/aarch64/apricot-native.
    pub kit: &'a Path,
    /// where the build keeps what it makes along the way.
    pub work: &'a Path,
    pub precache: bool,
    /// the console's aes_keys.txt, for a game still encrypted and its Mii
    /// parts.
    pub keys: Option<&'a Path>,
    /// only the game's own folder, as the Android app takes it, without
    /// the handheld's engine, scripts and titles around it.
    pub game_only: bool,
    /// how to download a file, where curl isn't there to: an app's or a
    /// page's own way.
    pub fetch: Option<&'a (dyn Fn(&str) -> Result<Vec<u8>, String> + Sync)>,
    /// the updates and mods picked for the games. Apricot still finds its
    /// own beside the ROM when none are given.
    pub extras: Option<&'a [zakuro_fs::extras::Extra]>,
    /// out is the folder on the card, the shaders left to update-shaders.
    pub on_card: bool,
    /// the game's file is moved into it, not copied.
    pub moves: bool,
    /// asked before each stage and after each compiled file. false stops the
    /// build; the call may block while the build is paused.
    pub pace: Option<&'a (dyn Fn() -> bool + Sync)>,
}

fn pace(kit: &Kit<'_>) -> Result<(), String> {
    if kit.pace.is_some_and(|pace| !pace()) {
        Err("stopped".to_owned())
    } else {
        Ok(())
    }
}

impl Kit<'_> {
    /// the file at url, or a copy put in the work folder beforehand under
    /// its last name, as a web page does, having no curl.
    fn get(&self, url: &str) -> Result<Vec<u8>, String> {
        if let Ok(kept) = std::fs::read(self.work.join(url.rsplit('/').next().unwrap_or_default())) {
            return Ok(kept);
        }
        let download = |url: &str| self.fetch.map_or_else(|| fetch(url), |fetch| fetch(url));
        download(url).or_else(|error| {
            // a network that can't reach GitHub's raw files often reaches
            // jsDelivr's copy of the same commit
            let mut parts = url.strip_prefix("https://raw.githubusercontent.com/").map(|rest| rest.splitn(4, '/'));
            let Some((Some(owner), Some(repo), Some(commit), Some(path))) = parts.as_mut().map(|parts| (parts.next(), parts.next(), parts.next(), parts.next())) else {
                return Err(error);
            };
            download(&format!("https://cdn.jsdelivr.net/gh/{owner}/{repo}@{commit}/{path}")).map_err(|mirror| format!("{error}, and from jsDelivr, {mirror}"))
        })
    }
}

/// the child a card hands out through Download Play, decrypted into the
/// work folder.
pub fn child_of(game: &Path, work: &Path, keys: Option<&Keys>) -> Result<Option<PathBuf>, String> {
    let Some(cia) = child_cia(game)? else { return Ok(None) };
    let (packed, child) = (work.join("child.cia"), work.join("child.cci"));
    std::fs::write(&packed, cia).map_err(|e| format!("{}, {e}", packed.display()))?;
    let decrypted = decrypt::decrypt(&packed, &child, keys);
    let _ = std::fs::remove_file(&packed);
    if decrypted.is_err() {
        let _ = std::fs::remove_file(&child);
    }
    decrypted.map(|()| Some(child))
}

/// the .cia in the RomFS of a card's third partition, Download Play's child.
fn child_cia(game: &Path) -> Result<Option<Vec<u8>>, String> {
    use std::io::{Read, Seek, SeekFrom};
    let at = |error: std::io::Error| format!("{}, {error}", game.display());
    let mut file = std::fs::File::open(game).map_err(at)?;
    let mut read = |offset: u64, size: usize| -> Result<Vec<u8>, String> {
        let mut bytes = vec![0u8; size];
        file.seek(SeekFrom::Start(offset)).and_then(|_| file.read_exact(&mut bytes)).map_err(at)?;
        Ok(bytes)
    };
    let word = |bytes: &[u8], at: usize| u32::from_le_bytes(bytes[at..at + 4].try_into().unwrap()) as u64;
    let card = read(0, 0x200)?;
    if &card[0x100..0x104] != b"NCSD" || word(&card, 0x134) == 0 {
        return Ok(None);
    }
    let unit = 0x200u64 << card[0x18E];
    let partition = word(&card, 0x130) * unit;
    let ncch = read(partition, 0x200)?;
    if &ncch[0x100..0x104] != b"NCCH" || ncch[0x18F] & 4 == 0 {
        return Err("its Download Play child is still encrypted".to_owned());
    }
    let (romfs, size) = (partition + word(&ncch, 0x1B0) * unit, (word(&ncch, 0x1B4) * unit) as usize);
    let ivfc = read(romfs, 0x60)?;
    if &ivfc[..4] != b"IVFC" {
        return Ok(None);
    }
    let block = 1u64 << word(&ivfc, 0x4C);
    let level3 = (0x60 + word(&ivfc, 8)).div_ceil(block) * block;
    let data = read(romfs + level3, size.saturating_sub(level3 as usize))?;
    Ok(romfs_files(&data).into_iter().find(|(name, _)| name.to_ascii_lowercase().ends_with(".cia")).map(|(_, cia)| cia.to_vec()))
}

/// the pack whose code mods and code cheats this build should bake, when
/// that pack is already on disk. Android sets ZAKURO_PACK on a rebuild.
fn pack_folders(kit: &Kit, id: &str) -> Option<abi::folders::Folders> {
    if let Some(pack) = std::env::var_os("ZAKURO_PACK").map(PathBuf::from).filter(|path| path.is_dir()) {
        return Some(abi::folders::Folders::in_pack(pack));
    }
    let games = kit.out.join("Apricot Native").join("apricot-native").join("games").join(id);
    games.is_dir().then(|| abi::folders::Folders::in_pack(games))
}

/// what an error starts with where a compiler might still build the game.
pub const UNTRANSLATED: &str = "could not translate the game";

/// the build, saying how it goes through events as build::build does.
pub fn run(kit: &Kit, events: &(dyn Fn(Event) + Sync)) -> Result<(), String> {
    pace(kit)?;
    if std::env::var_os("RECOMP_C").is_none() {
        match translated(kit, events) {
            Ok(_) => return Ok(()),
            Err(error) if error.starts_with(UNTRANSLATED) => {
                events(Event::Note(format!("{error}, compiling it instead")));
            }
            Err(error) => return Err(error),
        }
    }
    crate::compile::check()?;
    pace(kit)?;
    let prepared = prepare(kit, events)?;
    pace(kit)?;
    let start = std::time::Instant::now();
    events(Event::Note(format!("compiling {} files, up to {} at a time, the longest part", prepared.sources.len(), crate::compile::jobs())));
    let progress = |done, total| {
        events(Event::Compiled { done, total });
        kit.pace.map_or(true, |pace| pace())
    };
    crate::compile::compile(&prepared.dir, &prepared.sources, &prepared.library, &progress, &|text| events(Event::Note(text)))?;
    let (most, gave_way) = (crate::compile::MOST_AT_ONCE.load(std::sync::atomic::Ordering::Relaxed), crate::compile::GAVE_WAY.load(std::sync::atomic::Ordering::Relaxed));
    events(Event::Note(format!("compiled in {} s, at most {most} at once, {gave_way} gave way for memory", start.elapsed().as_secs())));
    events(Event::Built { library: prepared.library.clone(), took: start.elapsed() });
    pace(kit)?;
    finish(kit, &prepared, events)?;
    let keys = kit.keys.map(decrypt::load_keys).transpose()?;
    let child = if abi::folders::is_child(&prepared.id) { Ok(None) } else { child_of(&prepared.game, kit.work, keys.as_ref()) };
    match child {
        Ok(Some(child)) => {
            let built = run(&Kit { rom: &child, game_only: true, ..*kit }, events);
            let _ = std::fs::remove_file(&child);
            if let Err(error) = built {
                events(Event::Note(format!("== its Download Play child didn't build: {error}")));
            }
        }
        Ok(None) => {}
        Err(error) => events(Event::Note(format!("== its Download Play child is left out: {error}"))),
    }
    Ok(())
}

/// a game translated without a compiler, keeping Apricot pack folders,
/// baked updates and DLC. gives its title id.
pub fn translated(kit: &Kit, events: &(dyn Fn(Event) + Sync)) -> Result<String, String> {
    pace(kit)?;
    if kit.on_card {
        return translated_on_card(kit, events);
    }
    let say = |text: String| events(Event::Note(text));
    std::fs::create_dir_all(kit.work).map_err(|e| format!("{}, {e}", kit.work.display()))?;
    let keys = kit.keys.map(decrypt::load_keys).transpose()?;
    let game = unpacked(kit.rom, kit.work, keys.as_ref(), &say)?;
    let id = title_id(&game)?;
    let name = std::fs::read_to_string(kit.kit.join("titles").join(&id).join("profile.toml"))
        .ok()
        .and_then(|profile| profile.lines().find_map(|line| line.strip_prefix("name = \"")?.strip_suffix('"').map(str::to_owned)));
    say(format!("== {id} {}", name.as_deref().unwrap_or("(no profile yet)")));

    let baked_update = bake_update(kit, &id, keys.as_ref(), &say)?;
    let baked_dlc = bake_dlc(kit, &id, keys.as_ref(), &say)?;
    let update_code = baked_update.as_deref().filter(|update| update_has_code(update));
    if update_code.is_some() {
        say("== translating from the baked title update (.code overlay)".to_owned());
    }

    say("== translating the game for the handheld".to_owned());
    let played = kit.out.join("Apricot Native").join("apricot-native").join("games").join(&id).join("title.hints");
    std::env::set_var("RECOMP_HINTS", &played);
    let dir = kit.work.join("recomp").join(&id);
    std::fs::create_dir_all(&dir).map_err(|e| format!("{}, {e}", dir.display()))?;
    let title = crate::rom::Title::load(&game).map_err(|error| format!("{UNTRANSLATED}, could not load {}, {error}", game.display()))?;
    let library = dir.join(recomp_abi::library_name(title.program_id()));
    let folders = pack_folders(kit, &id).unwrap_or_else(|| {
        let games = kit.out.join("Apricot Native").join("apricot-native").join("games").join(&id);
        abi::folders::Folders::in_pack(games)
    });
    let titles = kit.kit.join("titles");
    let loaded = crate::bare::on_card(&game, update_code, &folders, &titles, &library, events).map_err(|error| format!("{UNTRANSLATED}, {error}"))?;
    if let Some(parts) = loaded.mii_parts() {
        std::fs::write(dir.join("CFL_Res.dat"), parts).map_err(|error| format!("could not write the Mii parts, {error}"))?;
        say("the game carries the console's Mii parts, kept for Mii heads (experimental)".to_owned());
    }
    let prepared = Prepared {
        game: game.clone(),
        update: baked_update,
        dlc: baked_dlc,
        id: id.clone(),
        dir,
        sources: Vec::new(),
        library,
    };
    prepared.save(kit.work)?;
    events(Event::Built { library: prepared.library.clone(), took: std::time::Duration::ZERO });
    finish(kit, &prepared, events)?;
    let child = if abi::folders::is_child(&id) { Ok(None) } else { child_of(&game, kit.work, keys.as_ref()) };
    match child {
        Ok(Some(child)) => {
            let built = translated(&Kit { rom: &child, game_only: true, ..*kit }, events);
            let _ = std::fs::remove_file(&child);
            if let Err(error) = built {
                events(Event::Note(format!("== its Download Play child didn't build: {error}")));
            }
        }
        Ok(None) => {}
        Err(error) => events(Event::Note(format!("== its Download Play child is left out: {error}"))),
    }
    Ok(id)
}

/// a game translated onto a card folder, for an on-handheld update.
fn translated_on_card(kit: &Kit, events: &(dyn Fn(Event) + Sync)) -> Result<String, String> {
    let say = |text: String| events(Event::Note(text));
    std::fs::create_dir_all(kit.work).map_err(|e| format!("{}, {e}", kit.work.display()))?;
    let keys = kit.keys.map(decrypt::load_keys).transpose()?;
    let game = unpacked(kit.rom, kit.work, keys.as_ref(), &say)?;
    let id = title_id(&game)?;
    let folders = abi::folders::Folders::new(kit.out);
    let dir = kit.work.join("recomp").join(&id);
    std::fs::create_dir_all(&dir).map_err(|e| format!("{}, {e}", dir.display()))?;
    let library = dir.join("title.so");
    let update = Some(folders.rom(&id).with_extension("update.3ds")).filter(|update| update.is_file());
    let titles = kit.kit.join("titles");
    crate::bare::on_card(&game, update.as_deref(), &folders, &titles, &library, events).map_err(|error| format!("{UNTRANSLATED}, {error}"))?;
    let dest = folders.game(&id);
    std::fs::create_dir_all(&dest).map_err(|e| format!("{}, {e}", dest.display()))?;
    std::fs::copy(&library, dest.join("title.so")).map_err(|e| format!("{}, {e}", dest.join("title.so").display()))?;
    Ok(id)
}

/// an update or DLC put beside a Pocket Native card ROM. Apricot keeps
/// packs, so this leaves the pack as it is.
pub fn beside_too(_folders: &Folders, _id: &str, _own: &Path, _say: &dyn Fn(String)) -> Result<(), String> {
    Ok(())
}

/// what prepare leaves for the compile and finish: the game unpacked, its
/// title id, and its C, in dir, with the library it compiles to.
pub struct Prepared {
    pub game: PathBuf,
    /// Decrypted title update baked beside the pack, when one was found.
    pub update: Option<PathBuf>,
    /// Decrypted DLC CIAs baked into the pack.
    pub dlc: Vec<PathBuf>,
    pub id: String,
    pub dir: PathBuf,
    pub sources: Vec<String>,
    pub library: PathBuf,
}

impl Prepared {
    /// kept in the work folder, for a host that compiles between two runs.
    fn path(work: &Path) -> PathBuf {
        work.join("prepared.txt")
    }

    pub fn save(&self, work: &Path) -> Result<(), String> {
        let mut text = format!("game\t{}\nid\t{}\ndir\t{}\nlibrary\t{}\n", self.game.display(), self.id, self.dir.display(), self.library.display());
        if let Some(update) = &self.update {
            text += &format!("update\t{}\n", update.display());
        }
        self.dlc.iter().for_each(|path| text += &format!("dlc\t{}\n", path.display()));
        self.sources.iter().for_each(|source| text += &format!("source\t{source}\n"));
        std::fs::write(Self::path(work), text).map_err(|e| format!("{}, {e}", Self::path(work).display()))
    }

    pub fn load(work: &Path) -> Result<Prepared, String> {
        let text = std::fs::read_to_string(Self::path(work)).map_err(|e| format!("{}, {e}, the game isn't prepared", Self::path(work).display()))?;
        let mut prepared = Prepared {
            game: PathBuf::new(),
            update: None,
            dlc: Vec::new(),
            id: String::new(),
            dir: PathBuf::new(),
            sources: Vec::new(),
            library: PathBuf::new(),
        };
        for (key, value) in text.lines().filter_map(|line| line.split_once('\t')) {
            match key {
                "game" => prepared.game = value.into(),
                "update" => prepared.update = Some(value.into()),
                "dlc" => prepared.dlc.push(value.into()),
                "id" => prepared.id = value.into(),
                "dir" => prepared.dir = value.into(),
                "library" => prepared.library = value.into(),
                "source" => prepared.sources.push(value.into()),
                _ => {}
            }
        }
        Ok(prepared)
    }
}

/// the game unpacked and recompiled to C, up to its compile.
pub fn prepare(kit: &Kit, events: &(dyn Fn(Event) + Sync)) -> Result<Prepared, String> {
    let at = |path: &Path, error: std::io::Error| format!("{}, {error}", path.display());
    let say = |text: String| events(Event::Note(text));
    std::fs::create_dir_all(kit.work).map_err(|e| at(kit.work, e))?;
    // zig's cache in work, cleared for each game rather than growing
    let cache = kit.work.join("zig-cache");
    let _ = std::fs::remove_dir_all(&cache);
    std::env::set_var("ZIG_GLOBAL_CACHE_DIR", &cache);
    std::env::set_var("ZIG_LOCAL_CACHE_DIR", &cache);
    let keys = kit.keys.map(decrypt::load_keys).transpose()?;
    let game = unpacked(kit.rom, kit.work, keys.as_ref(), &say)?;
    let id = title_id(&game)?;
    let name = std::fs::read_to_string(kit.kit.join("titles").join(&id).join("profile.toml"))
        .ok()
        .and_then(|profile| profile.lines().find_map(|line| line.strip_prefix("name = \"")?.strip_suffix('"').map(str::to_owned)));
    say(format!("== {id} {}", name.as_deref().unwrap_or("(no profile yet)")));

    let baked_update = bake_update(kit, &id, keys.as_ref(), &say)?;
    let baked_dlc = bake_dlc(kit, &id, keys.as_ref(), &say)?;
    let update_code = baked_update.as_deref().filter(|update| update_has_code(update));
    if update_code.is_some() {
        say("== recompiling from the baked title update (.code overlay)".to_owned());
    }

    say("== recompiling the game for the handheld".to_owned());
    // the places the handheld ran the interpreter at, for the build to take,
    // and none of this PC's own
    let played = kit.out.join("Apricot Native").join("apricot-native").join("games").join(&id).join("title.hints");
    std::env::set_var("RECOMP_HINTS", &played);
    if std::fs::metadata(&played).is_ok_and(|meta| meta.len() > 0) {
        say("== with the places the handheld interpreted".to_owned());
    }
    let recomp = kit.work.join("recomp").join(&id);
    let overrides = kit.kit.join("titles").join(&id).join("overrides");
    let folders = pack_folders(kit, &id);
    let titles = kit.kit.join("titles");
    let generated = build::generate(&game, |_| recomp.clone(), overrides.is_dir().then_some(overrides.as_path()), folders.as_ref(), titles.is_dir().then_some(titles.as_path()), update_code, events)?;
    if let Some(parts) = generated.title.mii_parts() {
        std::fs::write(generated.dir.join("CFL_Res.dat"), parts).map_err(|error| format!("could not write the Mii parts, {error}"))?;
        say("the game carries the console's Mii parts, kept for Mii heads (experimental)".to_owned());
    }
    let library = generated.dir.join(recomp_abi::library_name(generated.title.program_id()));
    let prepared = Prepared {
        game,
        update: baked_update,
        dlc: baked_dlc,
        id,
        dir: generated.dir,
        sources: generated.sources,
        library,
    };
    prepared.save(kit.work)?;
    Ok(prepared)
}

/// what comes after the compile: the shaders, the font, and Apricot Native
/// put together around the game.
pub fn finish(kit: &Kit, prepared: &Prepared, events: &(dyn Fn(Event) + Sync)) -> Result<(), String> {
    let at = |path: &Path, error: std::io::Error| format!("{}, {error}", path.display());
    let say = |text: String| events(Event::Note(text));
    let (game, id) = (&prepared.game, &prepared.id);
    let keys = kit.keys.map(decrypt::load_keys).transpose()?;
    let top = kit.out.join("Apricot Native");
    let pn = top.join("apricot-native");
    let games = if abi::folders::is_child(id) {
        pn.join("games").join(abi::folders::DOWNLOAD_PLAY).join(id)
    } else {
        pn.join("games").join(id)
    };

    say("== finding the game's shaders".to_owned());
    // the title's own list first, with what the handheld built while it
    // played, then every other title's, whose lines count for the shaders
    // this one shares
    let titles = kit.kit.join("titles");
    let mut lists = Vec::new();
    if kit.precache {
        let mut own = titles.join(&id).join("shaders.txt");
        let played = pn.join("games").join(&id).join("data").join("shaders.txt");
        let learned = kit.work.join(format!("played-{id}.txt"));
        let _ = std::fs::remove_file(&learned);
        let learning = played.is_file().then(|| std::panic::catch_unwind(|| crate::precache::learn_into(&game, &played, &learned)));
        if let Some(Ok(Ok(summary))) = learning {
            say(summary);
            copy(&learned, &top.join("shaders to share").join(format!("{id}.txt")))?;
            let text = std::fs::read_to_string(&learned).unwrap_or_default();
            let ours = std::fs::read_to_string(&own).unwrap_or_default();
            let mut lines: Vec<&str> = text.lines().skip(1).chain(ours.lines().skip(1)).collect();
            lines.sort_unstable();
            lines.dedup();
            own = kit.work.join(format!("own-{id}.txt"));
            let header = text.lines().next().unwrap_or_default();
            std::fs::write(&own, std::iter::once(header).chain(lines).map(|line| format!("{line}\n")).collect::<String>()).map_err(|e| at(&own, e))?;
        }
        lists.push(own);
        let others = std::fs::read_dir(&titles).into_iter().flatten().flatten().map(|entry| entry.path().join("shaders.txt"));
        lists.extend(others.filter(|list| list.is_file() && *list != titles.join(&id).join("shaders.txt")));
    }
    let vertex = kit.work.join("vertex");
    let _ = std::fs::remove_dir_all(&vertex);
    let lists: Vec<&Path> = lists.iter().map(PathBuf::as_path).collect();
    let found = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| crate::shaders::extract(&game, Some(&vertex), kit.precache.then_some(lists.as_slice()), &say)));
    if !matches!(found, Ok(Ok(()))) {
        say("== none found, they get built as the game needs them".to_owned());
    }

    let font = kit.work.join("shared_font.bin");
    if !font.is_file() {
        say("== making the system font".to_owned());
        std::fs::write(&font, shared_font(&kit.get(FONT_URL)?)?).map_err(|e| at(&font, e))?;
    }

    say("== putting Apricot Native together".to_owned());
    let sysdata = games.join("sysdata");
    std::fs::create_dir_all(&sysdata).map_err(|e| at(&sysdata, e))?;
    if !kit.game_only {
        let engine_bin = ["apricot-native", "pocket-native"].into_iter()
            .map(|name| kit.kit.join("bin").join("aarch64").join(name))
            .find(|path| path.is_file())
            .ok_or_else(|| "missing handheld engine binary".to_owned())?;
        copy(&engine_bin, &pn.join("apricot-native"))?;
        let titles = pn.join("titles");
        let _ = std::fs::remove_dir_all(&titles);
        copy_tree(&kit.kit.join("titles"), &titles)?;
        for script in ["run.sh", "power.sh", "3ds.sh"] {
            copy(&kit.kit.join("scripts").join("device").join(script), &pn.join(script))?;
        }
        for licence in ["LICENSE", "CREDITS.md", "assets/fonts/OFL.txt", "bin/aarch64/THIRD_PARTY_LICENSES.txt"] {
            let from = kit.kit.join(licence);
            copy(&from, &pn.join(from.file_name().unwrap_or_default()))?;
        }
    }
    stripped(&prepared.library, &games.join("title.so"))?;
    copy(&font, &sysdata.join("shared_font.bin"))?;
    mii_parts_everywhere(kit, keys.as_ref(), &prepared.dir, &pn, &say)?;

    // the handheld's ports list shows the game by its launcher beside
    // Apricot Native, named as the game, which FAT cards and Windows take
    let name = std::fs::read_to_string(kit.kit.join("titles").join(id).join("profile.toml"))
        .ok()
        .and_then(|profile| profile.lines().find_map(|line| line.strip_prefix("name = \"")?.strip_suffix('"').map(str::to_owned)))
        .unwrap_or_else(|| id.clone());
    let named: String = name.replace(": ", " - ").chars().filter(|c| !"\\/:*?\"<>|".contains(*c)).collect();
    if !abi::folders::is_child(id) {
    let launcher = top.join(format!("{named}.sh"));
    std::fs::write(&launcher, format!("#!/bin/bash\nexec \"$(dirname \"$0\")/apricot-native/run.sh\" {id}\n")).map_err(|e| at(&launcher, e))?;
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        let _ = std::fs::set_permissions(&launcher, std::fs::Permissions::from_mode(0o755));
    }
    if !kit.game_only && !abi::folders::is_child(id) {
        let play = top.join("Download Play.sh");
        std::fs::write(&play, "#!/bin/bash\nexec \"$(dirname \"$0\")/apricot-native/run.sh\" download-play\n").map_err(|e| at(&play, e))?;
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            let _ = std::fs::set_permissions(&play, std::fs::Permissions::from_mode(0o755));
        }
    }
    }

    say("== copying the game".to_owned());
    let size = trimmed_size(&game).map_err(|e| at(&game, e))?;
    let mut from = std::fs::File::open(&game).map_err(|e| at(&game, e))?;
    // beside it first, a build from a built folder's own copy reading it whole
    let target = games.join("game.3ds");
    let part = games.join("game.3ds.part");
    {
        let mut to = std::fs::File::create(&part).map_err(|e| at(&part, e))?;
        std::io::copy(&mut std::io::Read::take(&mut from, size), &mut to).map_err(|e| at(&part, e))?;
    }
    drop(from);
    std::fs::rename(&part, &target).map_err(|e| at(&target, e))?;
    if let Some(update) = &prepared.update {
        say("== copying the baked title update".to_owned());
        copy(update, &games.join("update.cia"))?;
        let stamp = format!(
            "title={}\nsource={}\n",
            update_title_id(update).unwrap_or_else(|_| "unknown".into()),
            update.display()
        );
        std::fs::write(games.join("update.txt"), stamp).map_err(|e| at(&games.join("update.txt"), e))?;
    } else {
        let _ = std::fs::remove_file(games.join("update.cia"));
        let _ = std::fs::remove_file(games.join("update.txt"));
    }
    let baked_dlc = games.join("dlc");
    if baked_dlc.exists() {
        std::fs::remove_dir_all(&baked_dlc).map_err(|e| at(&baked_dlc, e))?;
    }
    if !prepared.dlc.is_empty() {
        std::fs::create_dir_all(&baked_dlc).map_err(|e| at(&baked_dlc, e))?;
        for dlc in &prepared.dlc {
            let name = dlc.file_name().ok_or_else(|| {
                format!("baked DLC path has no filename: {}", dlc.display())
            })?;
            copy(dlc, &baked_dlc.join(name))?;
        }
    }
    // the unpacked and decrypted copies, up to a card's size each
    for name in ["game.cci", "game.cia", "game.3ds", "game.decrypted.3ds", "update.cia", "update.raw"] {
        let _ = std::fs::remove_file(kit.work.join(name));
    }
    let kept = games.join("vertex");
    let _ = std::fs::remove_dir_all(&kept);
    if vertex.join("vertex.txt").is_file() {
        for entry in std::fs::read_dir(&vertex).map_err(|e| at(&vertex, e))?.flatten() {
            let name = entry.file_name();
            let name = name.to_string_lossy();
            if name == "vertex.txt" || name == "precache.txt" || name.ends_with(".pica") {
                copy(&entry.path(), &kept.join(&*name))?;
            }
        }
    }
    let _ = std::fs::remove_dir_all(kit.work.join("zig-cache"));
    Ok(())
}

/// the library without its symbol table, through zig's objcopy or the
/// llvm-strip beside the compiler, which keep the symbols the engine looks up.
fn stripped(from: &Path, to: &Path) -> Result<(), String> {
    let compiler = PathBuf::from(std::env::var_os("CC").unwrap_or_default());
    let llvm = compiler.with_file_name(if cfg!(windows) { "llvm-strip.exe" } else { "llvm-strip" });
    let mut strip = crate::compile::program(&compiler);
    if compiler.file_stem().is_some_and(|stem| stem == "zig") {
        strip.args(["objcopy", "--strip-all"]).args([from, to]);
    } else if llvm.is_file() {
        strip = crate::compile::program(&llvm);
        strip.arg("-o").args([to, from]);
    } else {
        return copy(from, to);
    }
    if let Some(parent) = to.parent() {
        std::fs::create_dir_all(parent).map_err(|e| format!("{}, {e}", parent.display()))?;
    }
    if strip.status().is_ok_and(|s| s.success()) { Ok(()) } else { copy(from, to) }
}

/// Look for a title-update dump beside the base ROM (or already in a pack).
/// Prefers conventional names, then any `.cia` whose TMD id is `0004000E`
/// with the same low word as `base_id` (when known).
fn find_update_rom(rom: &Path, base_id: Option<&str>, staged_inputs: &Path) -> Option<PathBuf> {
    let parent = rom.parent()?;
    let stem = rom.file_stem()?.to_string_lossy();
    let names = [
        format!("{stem}.update.cia"),
        format!("{stem}.update.zcia"),
        "update.cia".into(),
        "update.zcia".into(),
    ];
    for directory in [staged_inputs, parent] {
        if let Some(path) = names
            .iter()
            .map(|name| directory.join(name))
            .find(|path| path.is_file())
        {
            return Some(path);
        }
    }
    let base_low = base_id.and_then(|id| u64::from_str_radix(id, 16).ok()).map(|id| id & 0xFFFF_FFFF);
    let mut updates = Vec::new();
    for directory in [staged_inputs, parent] {
        let Ok(entries) = std::fs::read_dir(directory) else {
            continue;
        };
        for entry in entries.flatten() {
            let path = entry.path();
            if !path.is_file() {
                continue;
            }
            let Some(ext) = path.extension().and_then(|e| e.to_str()) else {
                continue;
            };
            if !ext.eq_ignore_ascii_case("cia") {
                continue;
            }
            let Ok(id_text) = cia_update_title_id(&path) else {
                continue;
            };
            let Ok(id) = u64::from_str_radix(&id_text, 16) else {
                continue;
            };
            if id >> 32 != 0x0004_000E {
                continue;
            }
            updates.push((path, id));
        }
    }
    if let Some(low) = base_low {
        return updates
            .into_iter()
            .find(|(_, id)| id & 0xFFFF_FFFF == low)
            .map(|(path, _)| path);
    }
    if updates.len() == 1 {
        return Some(updates.remove(0).0);
    }
    None
}

/// Decrypt/unpack an update CIA into `work/update.cia` for the pack.
fn bake_update(
    kit: &Kit,
    base_id: &str,
    keys: Option<&Keys>,
    say: &dyn Fn(String),
) -> Result<Option<PathBuf>, String> {
    let staged_inputs = kit.work.join("inputs");
    let Some(found) = find_update_rom(kit.rom, Some(base_id), &staged_inputs) else {
        let parent = kit.rom.parent().map(|p| p.display().to_string()).unwrap_or_else(|| "?".into());
        say(format!(
            "== no title update beside {} or in staged inputs (looked for update.cia / *.update.cia / matching 0004000E CIA; base {base_id})",
            parent
        ));
        return Ok(None);
    };
    say(format!("== baking title update from {}", found.display()));
    match bake_update_file(kit, &found, base_id, keys, say) {
        Ok(path) => Ok(Some(path)),
        Err(error) if update_bake_skippable(&error) => {
            // Matching an encrypted update next to a dump must not block
            // building the base game (Mario Kart 7 + ENC update without
            // commonN keys). Rebuild later once aes_keys.txt is complete.
            say(format!(
                "== skipping title update {}: {error}",
                found.file_name().and_then(|n| n.to_str()).unwrap_or("update")
            ));
            say("== continuing the build without a baked update".to_owned());
            let _ = std::fs::remove_file(kit.work.join("update.cia"));
            let _ = std::fs::remove_file(kit.work.join("update.decrypted.cia"));
            Ok(None)
        }
        Err(error) => Err(error),
    }
}

/// Bakes every matching DLC CIA beside the source game or under its pack's
/// `dlc/` directory, keeping the TMD indexes intact for runtime access.
fn bake_dlc(
    kit: &Kit,
    base_id: &str,
    keys: Option<&Keys>,
    say: &dyn Fn(String),
) -> Result<Vec<PathBuf>, String> {
    let base = u64::from_str_radix(base_id, 16).map_err(|_| format!("bad title id {base_id}"))?;
    let candidates = find_dlc_roms(kit.rom, &kit.work.join("inputs"));
    if candidates.is_empty() {
        say("== no DLC CIA found beside the game, in staged inputs, or in the pack's dlc/ folder".to_owned());
        return Ok(Vec::new());
    }

    let mut latest = std::collections::BTreeMap::<u64, (u16, PathBuf)>::new();
    for (index, candidate) in candidates.iter().enumerate() {
        let extension = candidate
            .extension()
            .and_then(|ext| ext.to_str())
            .unwrap_or_default();
        let source = if extension.eq_ignore_ascii_case("zcia") {
            let raw = kit.work.join(format!("dlc-source-{index}.cia"));
            say(format!("== decompressing DLC {}", candidate.display()));
            match unpack_z3ds(candidate, &raw) {
                Ok(raw) => raw,
                Err(error) => {
                    say(format!("== skipping DLC {}: {error}", candidate.display()));
                    continue;
                }
            }
        } else {
            candidate.clone()
        };
        let (title_id, version) = match cia_title_info(&source) {
            Ok(info) => info,
            Err(error) => {
                say(format!("== skipping DLC {}: {error}", candidate.display()));
                continue;
            }
        };
        if title_id >> 32 != 0x0004_008C || title_id as u32 != base as u32 {
            continue;
        }
        let replace = latest
            .get(&title_id)
            .is_none_or(|(current_version, _)| version > *current_version);
        if replace {
            latest.insert(title_id, (version, source));
        }
    }

    if latest.is_empty() {
        say(format!("== no DLC title matched base game {base_id}"));
        return Ok(Vec::new());
    }

    let output = kit.work.join("dlc-baked");
    if output.exists() {
        std::fs::remove_dir_all(&output).map_err(|e| format!("{}, {e}", output.display()))?;
    }
    std::fs::create_dir_all(&output).map_err(|e| format!("{}, {e}", output.display()))?;
    let mut baked = Vec::new();
    for (title_id, (version, source)) in latest {
        let target = output.join(format!("{title_id:016X}.cia"));
        say(format!(
            "== baking DLC {title_id:016X} v{} from {}",
            version_name(version),
            source.display()
        ));
        match decrypt::decrypt_cia(&source, &target, keys) {
            Ok(()) => baked.push(target),
            Err(error) if update_bake_skippable(&error) => {
                say(format!(
                    "== skipping DLC {title_id:016X}: {error}"
                ));
                let _ = std::fs::remove_file(&target);
            }
            Err(error) => return Err(format!("DLC {title_id:016X}: {error}")),
        }
    }
    if baked.is_empty() {
        say("== continuing the build without DLC".to_owned());
    } else {
        say(format!("== baked {} DLC title(s)", baked.len()));
    }
    Ok(baked)
}

fn find_dlc_roms(rom: &Path, staged_inputs: &Path) -> Vec<PathBuf> {
    let Some(parent) = rom.parent() else {
        return Vec::new();
    };
    let dlc_dir = parent.join("dlc");
    let input_dir = parent.join("dlc-inputs");
    let mut found = Vec::new();
    for directory in [parent, dlc_dir.as_path(), input_dir.as_path(), staged_inputs] {
        let Ok(entries) = std::fs::read_dir(directory) else {
            continue;
        };
        for entry in entries.flatten() {
            let path = entry.path();
            if !path.is_file() || path == rom {
                continue;
            }
            let Some(extension) = path.extension().and_then(|ext| ext.to_str()) else {
                continue;
            };
            let is_cia = extension.eq_ignore_ascii_case("cia");
            let is_named_zcia = extension.eq_ignore_ascii_case("zcia")
                && (directory == dlc_dir.as_path() || directory == input_dir.as_path()
                    || path.file_name().and_then(|name| name.to_str()).is_some_and(|name| {
                        let name = name.to_ascii_lowercase();
                        name == "dlc.zcia" || name.ends_with(".dlc.zcia")
                    }));
            if (is_cia || is_named_zcia) && !found.contains(&path) {
                found.push(path);
            }
        }
    }
    found.sort();
    found
}

fn version_name(version: u16) -> String {
    format!("{}.{}.{}", version >> 10, version >> 4 & 0x3F, version & 0xF)
}

/// Encrypted / incomplete-keys update failures must not block baking the base.
fn update_bake_skippable(error: &str) -> bool {
    let lower = error.to_ascii_lowercase();
    lower.contains("title key")
        || lower.contains("aes_keys")
        || lower.contains("encrypted")
        || lower.contains("seeded")
        || lower.contains("common")
        || lower.contains("crypto")
}

fn bake_update_file(
    kit: &Kit,
    found: &Path,
    base_id: &str,
    keys: Option<&Keys>,
    say: &dyn Fn(String),
) -> Result<PathBuf, String> {
    let base = u64::from_str_radix(base_id, 16)
        .map_err(|_| format!("bad title id {base_id}"))?;
    // Always write under work/, never onto the source (decrypt refuses that).
    let baked = kit.work.join("update.cia");
    let extension = found
        .extension()
        .and_then(|e| e.to_str())
        .unwrap_or_default()
        .to_ascii_lowercase();
    let mut source = found.to_path_buf();
    if extension == "zcia" {
        // Reuse the Z3DS path via a side name so we do not clobber game.3ds.
        let zstd_out = kit.work.join("update.raw");
        say("== decompressing the .zcia (Z3DS)".to_owned());
        source = unpack_z3ds(found, &zstd_out)?;
    }
    if source.extension().is_some_and(|e| e.eq_ignore_ascii_case("cia"))
        || encrypted(&source).unwrap_or(false)
    {
        say("== decrypting the title update".to_owned());
        let staging = kit.work.join("update.decrypted.cia");
        if staging.exists() {
            let _ = std::fs::remove_file(&staging);
        }
        decrypt::decrypt(&source, &staging, keys).map_err(|error| {
            format!(
                "title update {}: {error}",
                found.file_name().and_then(|n| n.to_str()).unwrap_or("update.cia")
            )
        })?;
        if baked.exists() {
            let _ = std::fs::remove_file(&baked);
        }
        std::fs::rename(&staging, &baked)
            .or_else(|_| {
                copy(&staging, &baked).and_then(|_| {
                    let _ = std::fs::remove_file(&staging);
                    Ok(())
                })
            })
            .map_err(|e| format!("{}, {e}", baked.display()))?;
    } else if source.canonicalize().ok() == baked.canonicalize().ok() && baked.exists() {
        // Already the work copy (e.g. decrypted NCSD left from a prior step).
    } else {
        copy(&source, &baked)?;
    }
    let update_id = update_title_id(&baked)?;
    let update_num = u64::from_str_radix(&update_id, 16)
        .map_err(|_| format!("bad update title id {update_id}"))?;
    if (update_num & 0xFFFF_FFFF) != (base & 0xFFFF_FFFF) {
        return Err(format!(
            "update {update_id} does not match base game {base_id}"
        ));
    }
    if update_num >> 32 != 0x0004_000E {
        return Err(format!(
            "{} is not a title update (expected title id 0004000E…)",
            found.display()
        ));
    }
    say(format!("== update {update_id} matched base {base_id}"));
    Ok(baked)
}

fn unpack_z3ds(rom: &Path, out: &Path) -> Result<PathBuf, String> {
    use std::io::{BufRead, Read, Seek};
    use ruzstd::decoding::errors::{FrameDecoderError, ReadFrameHeaderError};
    let mut data = std::fs::File::open(rom).map_err(|e| format!("{}, {e}", rom.display()))?;
    let mut head = [0u8; 32];
    data.read_exact(&mut head).map_err(|_| "the Z3DS header is cut short")?;
    let skip = u16::from_le_bytes([head[10], head[11]]) as u64
        + u32::from_le_bytes(head[12..16].try_into().unwrap()) as u64;
    let size = u64::from_le_bytes(head[24..32].try_into().unwrap());
    data.seek(std::io::SeekFrom::Start(skip))
        .map_err(|e| format!("{}, {e}", rom.display()))?;
    let mut data = std::io::BufReader::new(data);
    let mut file = std::fs::File::create(out).map_err(|e| format!("{}, {e}", out.display()))?;
    let failed = |e: std::io::Error| format!("decompressing, {e}");
    let mut written = 0;
    while !data.fill_buf().map_err(failed)?.is_empty() {
        let skipped = match ruzstd::decoding::StreamingDecoder::new(&mut data) {
            Ok(mut frame) => {
                written += std::io::copy(&mut frame, &mut file).map_err(failed)?;
                0
            }
            Err(FrameDecoderError::ReadFrameHeaderError(ReadFrameHeaderError::SkipFrame {
                length,
                ..
            })) => length as u64,
            Err(e) => return Err(format!("the Z3DS data, {e}")),
        };
        std::io::copy(&mut (&mut data).take(skipped), &mut std::io::sink()).map_err(failed)?;
    }
    if size != 0 && written != size {
        return Err(format!(
            "the Z3DS game came out {written} bytes, its header says {size}"
        ));
    }
    Ok(out.to_path_buf())
}

fn update_has_code(update: &Path) -> bool {
    crate::rom::Title::load_update(update).is_ok()
}

/// Title id from an update image (CIA / NCSD / NCCH), 16 hex digits.
fn update_title_id(update: &Path) -> Result<String, String> {
    use std::io::{Read, Seek, SeekFrom};
    let mut file = std::fs::File::open(update).map_err(|e| format!("{}, {e}", update.display()))?;
    let mut start = [0u8; 0x200];
    file.read_exact(&mut start).map_err(|_| format!("{} is cut short", update.display()))?;
    let ncch_at = if &start[0x100..0x104] == b"NCSD" {
        u32::from_le_bytes(start[0x120..0x124].try_into().unwrap()) as u64 * 0x200
    } else if &start[0x100..0x104] == b"NCCH" {
        0
    } else if u32::from_le_bytes(start[0..4].try_into().unwrap()) == 0x2020 {
        // CIA: walk to content 0 like rom::cia_executable, enough for the id.
        return cia_update_title_id(update);
    } else {
        return Err(format!("{} is not an update image", update.display()));
    };
    let mut ncch = [0u8; 0x200];
    file.seek(SeekFrom::Start(ncch_at))
        .and_then(|_| file.read_exact(&mut ncch))
        .map_err(|_| "the update NCCH is cut short".to_owned())?;
    if &ncch[0x100..0x104] != b"NCCH" {
        return Err("the update has no NCCH header".into());
    }
    let id = u64::from_le_bytes(ncch[0x118..0x120].try_into().unwrap());
    Ok(format!("{id:016X}"))
}

fn cia_update_title_id(update: &Path) -> Result<String, String> {
    cia_title_info(update).map(|(id, _)| format!("{id:016X}"))
}

fn cia_title_info(path: &Path) -> Result<(u64, u16), String> {
    use std::io::{Read, Seek, SeekFrom};
    let mut file = std::fs::File::open(path).map_err(|e| format!("{}, {e}", path.display()))?;
    let mut header = [0u8; 0x2020];
    file.read_exact(&mut header).map_err(|_| format!("{} is cut short", path.display()))?;
    let align = |n: u64| n.next_multiple_of(0x40);
    let tmd_offset = align(
        align(align(0x2020) + u32::from_le_bytes(header[0x08..0x0C].try_into().unwrap()) as u64)
            + u32::from_le_bytes(header[0x0C..0x10].try_into().unwrap()) as u64,
    );
    let tmd_size = u32::from_le_bytes(header[0x10..0x14].try_into().unwrap()) as usize;
    let mut tmd = vec![0u8; tmd_size];
    file.seek(SeekFrom::Start(tmd_offset))
        .and_then(|_| file.read_exact(&mut tmd))
        .map_err(|_| "the CIA TMD is cut short".to_owned())?;
    let signature = match u32::from_be_bytes(
        tmd.get(..4)
            .ok_or("the CIA TMD signature is cut short")?
            .try_into()
            .unwrap(),
    ) & 0xFFFF {
        0x0000 | 0x0003 => 0x240,
        0x0001 | 0x0004 => 0x140,
        0x0002 | 0x0005 => 0x80,
        _ => return Err("the CIA TMD has an unknown signature".into()),
    };
    let body = tmd.get(signature..).ok_or("the CIA TMD signature is cut short")?;
    let id = u64::from_be_bytes(body.get(0x4C..0x54).ok_or("the CIA TMD title id is cut short")?.try_into().unwrap());
    let version = u16::from_be_bytes(body.get(0x9C..0x9E).ok_or("the CIA TMD version is cut short")?.try_into().unwrap());
    Ok((id, version))
}

/// the game itself, decrypted into work when it is a .cia or still
/// encrypted, and unpacked first when it is a Z3DS one.
fn unpacked(rom: &Path, work: &Path, keys: Option<&Keys>, say: &dyn Fn(String)) -> Result<PathBuf, String> {
    let extension = rom.extension().and_then(|e| e.to_str()).unwrap_or_default().to_ascii_lowercase();
    let mut game = rom.to_path_buf();
    if extension == "zcci" || extension == "zcia" {
        say(format!("== decompressing the .{extension} (Z3DS)"));
        // read as it goes, a game being up to 4 GiB and a phone or a page
        // not having that to spare
        use std::io::{BufRead, Read, Seek};
        use ruzstd::decoding::errors::{FrameDecoderError, ReadFrameHeaderError};
        let mut data = std::fs::File::open(rom).map_err(|e| format!("{}, {e}", rom.display()))?;
        let mut head = [0u8; 32];
        data.read_exact(&mut head).map_err(|_| "the Z3DS header is cut short")?;
        let skip = u16::from_le_bytes([head[10], head[11]]) as u64 + u32::from_le_bytes(head[12..16].try_into().unwrap()) as u64;
        let size = u64::from_le_bytes(head[24..32].try_into().unwrap());
        data.seek(std::io::SeekFrom::Start(skip)).map_err(|e| format!("{}, {e}", rom.display()))?;
        let mut data = std::io::BufReader::new(data);
        game = work.join(format!("game.{}", &extension[1..]));
        let mut file = std::fs::File::create(&game).map_err(|e| format!("{}, {e}", game.display()))?;
        let failed = |e: std::io::Error| format!("decompressing, {e}");
        // zstd's seekable format: a frame for each piece, the seek table in a frame to skip
        let mut written = 0;
        while !data.fill_buf().map_err(failed)?.is_empty() {
            let skipped = match ruzstd::decoding::StreamingDecoder::new(&mut data) {
                Ok(mut frame) => {
                    written += std::io::copy(&mut frame, &mut file).map_err(failed)?;
                    0
                }
                Err(FrameDecoderError::ReadFrameHeaderError(ReadFrameHeaderError::SkipFrame { length, .. })) => length as u64,
                Err(e) => return Err(format!("the Z3DS data, {e}")),
            };
            std::io::copy(&mut (&mut data).take(skipped), &mut std::io::sink()).map_err(failed)?;
        }
        if size != 0 && written != size {
            return Err(format!("the Z3DS game came out {written} bytes, its header says {size}"));
        }
    }
    if game.extension().is_some_and(|e| e.eq_ignore_ascii_case("cia")) {
        say("== decrypting the .cia".to_owned());
        let out = work.join("game.3ds");
        decrypt::decrypt(&game, &out, keys)?;
        return Ok(out);
    }
    if encrypted(&game)? {
        say("== decrypting the game".to_owned());
        let out = work.join("game.decrypted.3ds");
        decrypt::decrypt(&game, &out, keys)?;
        return Ok(out);
    }
    Ok(game)
}

/// whether a card image's first partition lacks the no-crypto flag, as one
/// encrypted or decrypted by an older tool that left the flag set.
fn encrypted(game: &Path) -> Result<bool, String> {
    use std::io::{Read, Seek, SeekFrom};
    let mut file = std::fs::File::open(game).map_err(|e| format!("{}, {e}", game.display()))?;
    let mut header = [0u8; 0x200];
    if file.read_exact(&mut header).is_err() || &header[0x100..0x104] != b"NCSD" {
        return Ok(false);
    }
    let first = u32::from_le_bytes(header[0x120..0x124].try_into().unwrap()) as u64 * 0x200;
    let mut flags = [0u8];
    file.seek(SeekFrom::Start(first + 0x18F)).and_then(|_| file.read_exact(&mut flags)).map_err(|_| "the image's first partition is cut short")?;
    Ok(flags[0] & 4 == 0)
}

/// the image's title id, refusing one still encrypted.
fn title_id(game: &Path) -> Result<String, String> {
    use std::io::{Read, Seek, SeekFrom};
    let mut file = std::fs::File::open(game).map_err(|e| format!("{}, {e}", game.display()))?;
    let mut header = [0u8; 0x200];
    file.read_exact(&mut header).map_err(|_| format!("{} is not a .3ds/.cci image", game.display()))?;
    if &header[0x100..0x104] != b"NCSD" {
        return Err(format!("{} is not a .3ds/.cci image", game.display()));
    }
    let id = u64::from_le_bytes(header[0x108..0x110].try_into().unwrap());
    let first = u32::from_le_bytes(header[0x120..0x124].try_into().unwrap()) as u64 * 0x200;
    let mut ncch = [0u8; 0x200];
    file.seek(SeekFrom::Start(first)).and_then(|_| file.read_exact(&mut ncch)).map_err(|_| "the image's first partition is cut short")?;
    if &ncch[0x100..0x104] != b"NCCH" {
        return Err("the image's first partition is not an NCCH".into());
    }
    if ncch[0x18F] & 4 == 0 {
        return Err("the image is still encrypted after decrypting it".into());
    }
    Ok(format!("{id:016X}"))
}

/// the image without the card's padding: up to the end of its last
/// partition, as the card's table gives them.
fn trimmed_size(game: &Path) -> std::io::Result<u64> {
    use std::io::Read;
    let size = std::fs::metadata(game)?.len();
    let mut header = [0u8; 0x200];
    std::fs::File::open(game)?.read_exact(&mut header)?;
    let unit = 0x200u64 << header[0x18E];
    let end = (0..8)
        .map(|i| {
            let word = |at: usize| u32::from_le_bytes(header[at..at + 4].try_into().unwrap()) as u64;
            word(0x120 + 8 * i) + word(0x124 + 8 * i)
        })
        .max()
        .unwrap_or(0);
    Ok(if end > 0 && end * unit < size { end * unit } else { size })
}

/// the file at url, through curl, which Windows and Linux both have.
fn fetch(url: &str) -> Result<Vec<u8>, String> {
    let output = std::process::Command::new("curl").args(["-sSfL", "--connect-timeout", "30", url]).output().map_err(|e| format!("could not run curl, {e}"))?;
    if !output.status.success() {
        return Err(format!("could not download {url}, {}", String::from_utf8_lossy(&output.stderr).trim()));
    }
    Ok(output.stdout)
}

/// the bytes of an archive written out as a C header.
fn header_bytes(text: &[u8]) -> Vec<u8> {
    let text = String::from_utf8_lossy(text);
    text.split("0x").skip(1).filter_map(|hex| u8::from_str_radix(hex.get(..2)?, 16).ok()).collect()
}

/// the files of a level 3 RomFS, by name.
fn romfs_files(data: &[u8]) -> Vec<(String, &[u8])> {
    let word = |at: usize| data.get(at..at + 4).map(|bytes| u32::from_le_bytes(bytes.try_into().unwrap()) as usize);
    let quad = |at: usize| data.get(at..at + 8).map(|bytes| u64::from_le_bytes(bytes.try_into().unwrap()) as usize);
    let (Some(0x28), Some(files_at), Some(files_size), Some(data_at)) = (word(0), word(0x1C), word(0x20), word(0x24)) else {
        return Vec::new();
    };
    let mut files = Vec::new();
    let mut at = 0;
    while at + 0x20 <= files_size {
        let entry = files_at + at;
        let (Some(offset), Some(size), Some(name_size)) = (quad(entry + 8), quad(entry + 16), word(entry + 0x1C)) else { break };
        let name: Vec<u16> = data.get(entry + 0x20..entry + 0x20 + name_size).unwrap_or_default().chunks_exact(2).map(|pair| u16::from_le_bytes([pair[0], pair[1]])).collect();
        if let Some(bytes) = data.get(data_at + offset..data_at + offset + size) {
            files.push((String::from_utf16_lossy(&name), bytes));
        }
        at += 0x20 + (name_size + 3 & !3);
    }
    files
}

/// LZ11, as the system archives keep their files.
fn lz11(source: &[u8]) -> Option<Vec<u8>> {
    if source.first() != Some(&0x11) {
        return None;
    }
    let size = source.get(1..4).map(|bytes| bytes[0] as usize | (bytes[1] as usize) << 8 | (bytes[2] as usize) << 16)?;
    let mut out: Vec<u8> = Vec::with_capacity(size);
    let mut i = 4;
    while out.len() < size {
        let flags = *source.get(i)?;
        i += 1;
        for bit in 0..8 {
            if out.len() >= size {
                break;
            }
            if flags & (0x80 >> bit) == 0 {
                out.push(*source.get(i)?);
                i += 1;
                continue;
            }
            let byte = |k: usize| source.get(i + k).map(|&b| b as usize);
            let (count, distance) = match byte(0)? >> 4 {
                0 => {
                    let found = ((byte(0)? & 0xF) << 4 | byte(1)? >> 4) + 0x11;
                    let distance = (byte(1)? & 0xF) << 8 | byte(2)?;
                    i += 3;
                    (found, distance)
                }
                1 => {
                    let found = ((byte(0)? & 0xF) << 12 | byte(1)? << 4 | byte(2)? >> 4) + 0x111;
                    let distance = (byte(2)? & 0xF) << 8 | byte(3)?;
                    i += 4;
                    (found, distance)
                }
                short => {
                    let distance = (byte(0)? & 0xF) << 8 | byte(1)?;
                    i += 2;
                    (short + 1, distance)
                }
            };
            for _ in 0..count {
                let from = out.len().checked_sub(distance + 1)?;
                out.push(out[from]);
            }
        }
    }
    Some(out)
}

/// shared_font.bin, the 0x80-byte APT header and the BCFNT unrelocated,
/// from Azahar's open-source font archive.
fn shared_font(archive_header: &[u8]) -> Result<Vec<u8>, String> {
    let romfs = header_bytes(archive_header);
    let compressed = romfs_files(&romfs).into_iter().find(|(name, _)| name == "cbf_std.bcfnt.lz").ok_or("the font archive has no cbf_std.bcfnt.lz")?.1;
    let mut font = lz11(compressed).filter(|font| font.starts_with(b"CFNT")).ok_or("the font archive's font is not LZ11 BCFNT")?;
    font[3] = b'U';
    let mut out = vec![0u8; 0x80];
    out[..12].copy_from_slice(&[2u32, 1, font.len() as u32].map(u32::to_le_bytes).concat());
    out.extend(font);
    Ok(out)
}

/// whether data is the console's Mii parts: their version, then the twenty
/// parts' offsets in order, the first just past them, inside the file.
fn is_mii_parts(data: &[u8]) -> bool {
    let words: Vec<u32> = data.chunks_exact(4).take(21).map(|bytes| u32::from_le_bytes(bytes.try_into().unwrap())).collect();
    words.len() == 21 && words[0] == 0x0509_0014 && words[1] == 0x54 && words[1..].windows(2).all(|pair| pair[0] <= pair[1]) && (words[20] as usize) < data.len()
}

/// the Mii parts in data, itself or a file of its RomFS.
fn mii_parts(data: &[u8]) -> Option<Vec<u8>> {
    std::iter::once(data).chain(romfs_files(data).into_iter().map(|(_, file)| file)).find(|found| is_mii_parts(found)).map(<[u8]>::to_vec)
}

/// the console's Mii parts in every game's sysdata, from the kit's folder,
/// a game that carries them (Animal Crossing: New Leaf does) or Nintendo's
/// servers with the keys' common key, kept in work for the builds after,
/// else Azahar's placeholder.
fn mii_parts_everywhere(kit: &Kit, keys: Option<&Keys>, recomp: &Path, pn: &Path, say: &dyn Fn(String)) -> Result<(), String> {
    let write = |path: &Path, data: &[u8]| std::fs::write(path, data).map_err(|e| format!("{}, {e}", path.display()));
    let kept = kit.work.join("mii_parts.dat");
    let own = ["CFL_Res.dat", "00000000.app.romfs"].iter().filter_map(|name| std::fs::read(kit.kit.join(name)).ok()).find_map(|data| mii_parts(&data));
    if let Some(parts) = own {
        write(&kept, &parts)?;
    } else if !kept.is_file() {
        if let Some(parts) = std::fs::read(recomp.join("CFL_Res.dat")).ok().or_else(|| keys.and_then(|keys| mii_parts_from_nintendo(kit, keys, say))) {
            write(&kept, &parts)?;
        }
    }
    let placeholder = kit.work.join("mii_placeholder.dat");
    if !kept.is_file() && !placeholder.is_file() {
        match kit.get(MII_URL).map(|header| mii_parts(&header_bytes(&header))) {
            Ok(Some(parts)) => write(&placeholder, &parts)?,
            _ => say("== no Mii placeholder, Mii heads stay blank".to_owned()),
        }
    }
    let (parts, placeholder) = (std::fs::read(&kept).ok(), std::fs::read(&placeholder).ok());
    for sysdata in std::fs::read_dir(pn.join("games")).into_iter().flatten().flatten().map(|entry| entry.path().join("sysdata")).filter(|dir| dir.is_dir()) {
        if let Some(parts) = &parts {
            write(&sysdata.join("CFL_Res.dat"), parts)?;
            let _ = std::fs::remove_file(sysdata.join("CFL_Res.placeholder.dat"));
        } else if let Some(parts) = &placeholder {
            write(&sysdata.join("CFL_Res.placeholder.dat"), parts)?;
        }
    }
    Ok(())
}

/// the console's Mii parts from Nintendo's update servers, the way a 3DS gets
/// its system data: the Mii data title's ticket, metadata and content, the
/// title key opened with the keys' common key.
fn mii_parts_from_nintendo(kit: &Kit, keys: &Keys, say: &dyn Fn(String)) -> Option<Vec<u8>> {
    const CDN: &str = "http://nus.cdn.c.shop.nintendowifi.net/ccs/download/0004009b00010202/";
    let (ticket, tmd) = match kit.get(&format!("{CDN}cetk")).and_then(|ticket| Ok((ticket, kit.get(&format!("{CDN}tmd"))?))) {
        Ok(both) => both,
        Err(error) => {
            say(format!("== Nintendo's servers can't be reached for the Mii parts, {error}"));
            return None;
        }
    };
    let Ok(key) = decrypt::title_key(&ticket, Some(keys)) else {
        say("== the aes_keys.txt has no common key, no Mii parts from Nintendo's servers".to_owned());
        return None;
    };
    for (id, index, kind, size) in decrypt::contents(&tmd).ok()? {
        let mut content = kit.get(&format!("{CDN}{id:08x}")).ok()?;
        content.truncate(size as usize);
        if kind & 1 != 0 {
            decrypt::cbc(&key, decrypt::content_iv(index), &mut content);
        }
        let mut plain = std::io::Cursor::new(Vec::new());
        decrypt::ncch(&mut std::io::Cursor::new(&content), 0, &mut plain, 0, content.len() as u64, Some(keys), true).ok()?;
        let ncch = plain.into_inner();
        let word = |at: usize| ncch.get(at..at + 4).map(|bytes| u32::from_le_bytes(bytes.try_into().unwrap()) as usize);
        // the RomFS's level 3, past the IVFC header and master hash, on a
        // block of its own
        let romfs = word(0x1B0)? * 0x200;
        let block = 1usize.checked_shl(word(romfs + 0x4C)? as u32)?;
        let level3 = ncch.get(romfs + (0x60 + word(romfs + 0x08)?).div_ceil(block) * block..)?;
        if let Some((_, parts)) = romfs_files(level3).into_iter().find(|(_, file)| is_mii_parts(file)) {
            say("== the console's Mii parts from Nintendo's servers, for Mii heads (experimental)".to_owned());
            return Some(parts.to_vec());
        }
    }
    None
}

/// the game's shaders found and the list of those to build before it
/// starts, in a folder of work.
pub fn shaders(game: &Path, id: &str, titles: &Path, root: &Folders, work: &Path, precache: bool, say: &(dyn Fn(String) + Sync)) -> Result<PathBuf, String> {
    let at = |path: &Path, error: std::io::Error| format!("{}, {error}", path.display());
    say("== finding the game's shaders".to_owned());
    // the title's own list first, with what the handheld built, then every
    // other title's
    let mut lists = Vec::new();
    if precache {
        let mut own = titles.join(id).join("shaders.txt");
        let played = root.saves(id).join("shaders.txt");
        let learned = work.join(format!("played-{id}.txt"));
        let _ = std::fs::remove_file(&learned);
        let learning = played.is_file().then(|| std::panic::catch_unwind(|| crate::precache::learn_into(game, &played, &learned)));
        if let Some(Ok(Ok(summary))) = learning {
            say(summary);
            copy(&learned, &root.root().join("shaders to share").join(format!("{id}.txt")))?;
            let text = std::fs::read_to_string(&learned).unwrap_or_default();
            let ours = std::fs::read_to_string(&own).unwrap_or_default();
            let mut lines: Vec<&str> = text.lines().skip(1).chain(ours.lines().skip(1)).collect();
            lines.sort_unstable();
            lines.dedup();
            own = work.join(format!("own-{id}.txt"));
            let header = text.lines().next().unwrap_or_default();
            std::fs::write(&own, std::iter::once(header).chain(lines).map(|line| format!("{line}\n")).collect::<String>()).map_err(|e| at(&own, e))?;
        }
        lists.push(own);
        let others = std::fs::read_dir(titles).into_iter().flatten().flatten().map(|entry| entry.path().join("shaders.txt"));
        lists.extend(others.filter(|list| list.is_file() && *list != titles.join(id).join("shaders.txt")));
    }
    let vertex = work.join("vertex");
    let _ = std::fs::remove_dir_all(&vertex);
    let lists: Vec<&Path> = lists.iter().map(PathBuf::as_path).collect();
    let found = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| crate::shaders::extract(game, Some(&vertex), precache.then_some(lists.as_slice()), say)));
    if !matches!(found, Ok(Ok(()))) {
        say("== none found, they get built as the game needs them".to_owned());
    }
    Ok(vertex)
}

/// what the engine takes of the shaders found, put in kept, a new folder.
pub fn keep_shaders(vertex: &Path, kept: &Path) -> Result<(), String> {
    if vertex.join("vertex.txt").is_file() {
        for entry in std::fs::read_dir(vertex).map_err(|e| format!("{}, {e}", vertex.display()))?.flatten() {
            let name = entry.file_name();
            let name = name.to_string_lossy();
            if name == "vertex.txt" || name == "precache.txt" || name.ends_with(".pica") {
                copy(&entry.path(), &kept.join(&*name))?;
            }
        }
    }
    Ok(())
}

/// copies a file, its permissions with it, the folder it goes in made.
fn copy(from: &Path, to: &Path) -> Result<(), String> {
    if let Some(parent) = to.parent() {
        std::fs::create_dir_all(parent).map_err(|e| format!("{}, {e}", parent.display()))?;
    }
    std::fs::copy(from, to).map(|_| ()).map_err(|e| format!("copying {} to {}, {e}", from.display(), to.display()))
}

fn copy_tree(from: &Path, to: &Path) -> Result<(), String> {
    for entry in std::fs::read_dir(from).map_err(|e| format!("{}, {e}", from.display()))?.flatten() {
        let target = to.join(entry.file_name());
        if entry.path().is_dir() {
            copy_tree(&entry.path(), &target)?;
        } else {
            copy(&entry.path(), &target)?;
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn update_bake_skips_missing_keys_and_encrypted_cia() {
        assert!(update_bake_skippable("missing title key for update"));
        assert!(update_bake_skippable("aes_keys.txt incomplete"));
        assert!(update_bake_skippable("CIA is encrypted"));
        assert!(update_bake_skippable("seeded title needs seeddb"));
        assert!(update_bake_skippable("commonN key not in aes_keys"));
        assert!(update_bake_skippable("the game's crypto, 0xFF, is not one known"));
        assert!(!update_bake_skippable("disk full while copying update.cia"));
        assert!(!update_bake_skippable("TMD title id mismatch"));
    }

    #[test]
    fn rebuild_uses_staged_sibling_addons_before_pack_inputs() {
        let root = std::env::temp_dir().join(format!("kit-staged-addons-{}", std::process::id()));
        let pack = root.join("pack");
        let staged = root.join("work/inputs");
        std::fs::create_dir_all(&pack).unwrap();
        std::fs::create_dir_all(&staged).unwrap();
        let rom = pack.join("game.3ds");
        std::fs::write(&rom, b"pack").unwrap();

        let base_id: u64 = 0x0004_0000_0016_4800;
        let update_id = 0x0004_000E_0016_4800;
        let old_update = pack.join("update.cia");
        let sibling_update = staged.join("update.cia");
        write_test_cia(&old_update, update_id, 1);
        write_test_cia(&sibling_update, update_id, 2);
        assert_eq!(
            find_update_rom(&rom, Some(&format!("{base_id:016X}")), &staged),
            Some(sibling_update.clone())
        );

        let staged_dlc = staged.join("dlc.cia");
        write_test_cia(&staged_dlc, 0x0004_008C_0016_4800, 1);
        assert!(find_dlc_roms(&rom, &staged).contains(&staged_dlc));
        std::fs::remove_dir_all(root).unwrap();
    }

    fn write_test_cia(path: &Path, title_id: u64, version: u16) {
        let tmd_offset = 0x2DC0;
        let tmd_size = 0x200;
        let mut data = vec![0u8; tmd_offset + tmd_size];
        data[0x08..0x0C].copy_from_slice(&0xA00u32.to_le_bytes());
        data[0x0C..0x10].copy_from_slice(&0x350u32.to_le_bytes());
        data[0x10..0x14].copy_from_slice(&(tmd_size as u32).to_le_bytes());
        data[tmd_offset..tmd_offset + 4].copy_from_slice(&0x0001_0004u32.to_be_bytes());
        let body = tmd_offset + 0x140;
        data[body + 0x4C..body + 0x54].copy_from_slice(&title_id.to_be_bytes());
        data[body + 0x9C..body + 0x9E].copy_from_slice(&version.to_be_bytes());
        std::fs::write(path, data).unwrap();
    }

    #[test]
    fn a_github_file_comes_from_jsdelivr_when_github_is_out_of_reach() {
        let asked = std::sync::Mutex::new(Vec::new());
        let fetch = |url: &str| {
            asked.lock().unwrap().push(url.to_owned());
            if url.starts_with("https://cdn.jsdelivr.net/") { Ok(b"font".to_vec()) } else { Err("blocked".to_owned()) }
        };
        let none = Path::new("/nonexistent-pocket-native-test");
        let kit = Kit { rom: none, out: none, kit: none, work: none, precache: false, keys: None, game_only: true, fetch: Some(&fetch), extras: None, on_card: false, moves: false, pace: None };
        assert_eq!(kit.get(FONT_URL).unwrap(), b"font");
        assert_eq!(asked.lock().unwrap()[1], "https://cdn.jsdelivr.net/gh/azahar-emu/azahar@c9e1e946a0b5d30a58ae14dee83c1f203a49622d/externals/open_source_archives/include/shared_font.app.romfs.h");
    }

    #[test]
    fn lz11_takes_literals_and_back_references() {
        // "ab", then three bytes from two back: "ababa"
        assert_eq!(lz11(&[0x11, 5, 0, 0, 0b0010_0000, b'a', b'b', 0x20, 0x01]).unwrap(), b"ababa");
    }

    #[test]
    fn a_z3ds_game_is_its_zstd_stream_after_the_header_and_metadata() {
        let dir = std::env::temp_dir().join(format!("z3ds-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let game: Vec<u8> = (0..100_000u32).map(|i| (i * 7 % 251) as u8).collect();
        let mut file = vec![0u8; 0x20];
        file[10..12].copy_from_slice(&0x20u16.to_le_bytes());
        file[12..16].copy_from_slice(&8u32.to_le_bytes());
        file[24..32].copy_from_slice(&(game.len() as u64).to_le_bytes());
        file.extend([0xAA; 8]);
        for piece in game.chunks(40_000) {
            file.extend(ruzstd::encoding::compress_to_vec(piece, ruzstd::encoding::CompressionLevel::Fastest));
        }
        file.extend(0x184D2A5Eu32.to_le_bytes());
        file.extend(4u32.to_le_bytes());
        file.extend([1, 2, 3, 4]);
        std::fs::write(dir.join("game.zcci"), &file).unwrap();
        let unpacked = unpacked(&dir.join("game.zcci"), &dir, None, &|_| {}).unwrap();
        assert_eq!(std::fs::read(unpacked).unwrap(), game);
        std::fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn a_card_image_is_trimmed_to_its_last_partition() {
        let dir = std::env::temp_dir().join(format!("trim-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let mut image = vec![0u8; 0x4000];
        image[0x120..0x124].copy_from_slice(&1u32.to_le_bytes());
        image[0x124..0x128].copy_from_slice(&3u32.to_le_bytes());
        std::fs::write(dir.join("game.3ds"), &image).unwrap();
        assert_eq!(trimmed_size(&dir.join("game.3ds")).unwrap(), 4 * 0x200);
        std::fs::remove_dir_all(&dir).unwrap();
    }
}

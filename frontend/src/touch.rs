//! buttons and a circle pad drawn over the screens for a touch screen with
//! no gamepad, a phone's: where they go around the screens, or where the
//! player moved them and how big they made them, which of them the fingers
//! hold, and the overlay they are drawn in.
//!
//! Hit tests, paired face buttons, D-pad diagonals and stick grab follow
//! Peanuts Native's host mapper. A button presses one or more 3DS buttons.

use std::collections::{BTreeMap, HashSet};
use std::sync::Arc;

use serde::{Deserialize, Serialize};
use zakuro_gpu::Overlay;

use crate::font::{rgba, Canvas, Font};
use crate::input::{A, B, BLOW, DOWN, FN, L1, L2, LEFT, R1, R2, RIGHT, SELECT, START, UP, X, Y};
use crate::touch_map::{self, Map};

/// the font's faces, the menu's list and its small one.
const BIG: usize = 0;
const SMALL: usize = 1;
/// the editor's tools along the top, Peanuts' without the picture place.
const TOOLS: [&str; 7] = ["Undo", "Grid", "Add", "Buttons", "Colors", "Reset", "Done"];
const LOOKS: [&str; 4] = ["default", "light", "red_blue", "four_colors"];
const PRESS_CHIPS: [&str; 16] = ["A", "B", "X", "Y", "L", "R", "ZL", "ZR", "Select", "Start", "Menu", "Blow", "Up", "Down", "Left", "Right"];
const OPACITY: f32 = 0.7;
const GRID: f32 = 24.0;

#[derive(Clone, Copy, PartialEq)]
enum Kind {
    Round(u16, &'static str),
    /// a small flat one, select, start and the menu's.
    Flat(u16, &'static str),
    Dpad,
    Stick,
    /// the New 3DS's C-stick, for its games.
    CStick,
    /// a stick that tilts the console, for a phone with no gyroscope.
    Tilt,
}

#[derive(Clone)]
struct Control {
    kind: Kind,
    /// the control's id in touch.toml, A, Stick, Dpad, …
    id: &'static str,
    /// the older group that moved with it, Face for the face buttons.
    group: &'static str,
    at: [f32; 2],
    /// a flat one's half width, and its half height.
    radius: f32,
    tall: f32,
    /// the 3DS buttons this control presses, Peanuts-style.
    presses: Vec<String>,
    shown: bool,
    /// a shoulder's pill rather than a round button.
    shoulder: bool,
    /// the D-pad drawn as a cross.
    cross: bool,
    opacity: f32,
}

/// what the fingers hold: keys, the circle pad and the C-stick from -1 to 1
/// across and down, and the fingers on none of them, which touch the
/// screens.
pub struct Held {
    pub keys: HashSet<u16>,
    pub stick: Option<(f32, f32)>,
    pub c_stick: Option<(f32, f32)>,
    pub tilt: Option<(f32, f32)>,
    pub free: Vec<(f32, f32)>,
}

/// where the player put each group or control, its middle across and down
/// the layout from 0 to 1, and how many times its size, held upright and
/// sideways. `presses` is Peanuts' list of what a button holds; leftover
/// `buttons` from the older single-key map is still read.
#[derive(Clone, Default, Serialize, Deserialize)]
#[serde(default)]
struct Custom {
    portrait: BTreeMap<String, [f32; 3]>,
    landscape: BTreeMap<String, [f32; 3]>,
    buttons: BTreeMap<String, u16>,
    presses: BTreeMap<String, Vec<String>>,
    hidden: BTreeMap<String, bool>,
    look: String,
    cross: bool,
    opacity: BTreeMap<String, f32>,
    grid: bool,
}

#[derive(Clone, Copy, PartialEq)]
enum Panel {
    None,
    Buttons,
    Presses,
}

struct Editing {
    id: Option<&'static str>,
    bar: bool,
    panel: Panel,
    drag: Option<(i32, [f32; 2], [f32; 2])>,
    moved: bool,
    pinch: Option<(i32, f32, f32)>,
    undo: Vec<Custom>,
    bar_start: Option<Custom>,
    /// the fingers down the frame before, none on the first frame, whose
    /// fingers were down already.
    down: Option<HashSet<i32>>,
}

#[derive(Default)]
pub struct Controls {
    placed: Vec<Control>,
    /// the layout's size and the screens' areas they were placed around.
    around: Option<((u32, u32), [Option<[i32; 4]>; 2])>,
    /// the keys, circle pad and C-stick the overlay last drawn shows held.
    drawn: Option<(Vec<u16>, [Option<(i8, i8)>; 3], Arc<Overlay>)>,
    custom: Custom,
    editing: Option<Editing>,
    map: Map,
    /// fingers the mapper still holds, including ones lifted this frame so
    /// a tap that came and went between samples still presses.
    down: HashSet<i32>,
}

fn global_path() -> std::path::PathBuf {
    crate::settings::config_dir().join("touch.toml")
}

fn game_path() -> Option<std::path::PathBuf> {
    std::env::var_os("POCKET_NATIVE_TOUCH_LAYOUT")
        .filter(|path| !path.is_empty())
        .map(std::path::PathBuf::from)
}

fn custom_path(
    game_path: Option<&std::path::Path>,
    global_path: &std::path::Path,
) -> std::path::PathBuf {
    game_path.map_or_else(|| global_path.to_path_buf(), std::path::Path::to_path_buf)
}

fn load_custom(
    game_path: Option<&std::path::Path>,
    global_path: &std::path::Path,
) -> Custom {
    let path = game_path.filter(|path| path.is_file()).unwrap_or(global_path);
    crate::settings::load(path)
}

fn save_custom(
    custom: &Custom,
    game_path: Option<&std::path::Path>,
    global_path: &std::path::Path,
) {
    crate::settings::save(&custom_path(game_path, global_path), custom);
}

fn remove_game_override(path: &std::path::Path) -> std::io::Result<()> {
    for candidate in [path.with_extension("new"), path.to_path_buf()] {
        match std::fs::remove_file(candidate) {
            Ok(()) => {}
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => {}
            Err(error) => return Err(error),
        }
    }
    Ok(())
}

/// the control nearest a point, within its reach, of those which takes.
fn nearest(placed: &[Control], (x, y): (f32, f32), which: impl Fn(&Control) -> bool) -> Option<usize> {
    let reach = |control: &Control| control.radius * if matches!(control.kind, Kind::Stick | Kind::CStick | Kind::Tilt) { 1.4 } else { 1.5 };
    (0..placed.len())
        .filter(|&index| which(&placed[index]))
        .map(|index| ((x - placed[index].at[0]).hypot(y - placed[index].at[1]) / reach(&placed[index]), index))
        .filter(|(distance, _)| *distance < 1.0)
        .min_by(|a, b| a.0.total_cmp(&b.0))
        .map(|(_, index)| index)
}

fn button(kind: Kind) -> Option<(&'static str, u16)> {
    let (key, name) = match kind {
        Kind::Round(key, name) | Kind::Flat(key, name) => (key, name),
        Kind::Dpad | Kind::Stick | Kind::CStick | Kind::Tilt => return None,
    };
    Some((name, key))
}

fn key_name(key: u16) -> &'static str {
    match key {
        A => "A",
        B => "B",
        X => "X",
        Y => "Y",
        L1 => "L",
        R1 => "R",
        L2 => "ZL",
        R2 => "ZR",
        SELECT => "Select",
        START => "Start",
        FN => "Menu",
        UP => "Up",
        DOWN => "Down",
        LEFT => "Left",
        RIGHT => "Right",
        BLOW => "Blow",
        0 => "Off",
        _ => "?",
    }
}

fn press_name(name: &str) -> &'static str {
    match name {
        "A" | "a" => "A",
        "B" | "b" => "B",
        "X" | "x" => "X",
        "Y" | "y" => "Y",
        "L" | "l" => "L",
        "R" | "r" => "R",
        "ZL" | "zl" => "ZL",
        "ZR" | "zr" => "ZR",
        "Select" | "select" | "minus" => "Select",
        "Start" | "start" | "plus" => "Start",
        "Menu" | "menu" => "Menu",
        "Up" | "up" => "Up",
        "Down" | "down" => "Down",
        "Left" | "left" => "Left",
        "Right" | "right" => "Right",
        "Blow" | "blow" => "Blow",
        _ => "?",
    }
}

fn press_key(name: &str) -> Option<u16> {
    Some(match press_name(name) {
        "A" => A,
        "B" => B,
        "X" => X,
        "Y" => Y,
        "L" => L1,
        "R" => R1,
        "ZL" => L2,
        "ZR" => R2,
        "Select" => SELECT,
        "Start" => START,
        "Menu" => FN,
        "Up" => UP,
        "Down" => DOWN,
        "Left" => LEFT,
        "Right" => RIGHT,
        "Blow" => BLOW,
        _ => return None,
    })
}

fn bits_of(presses: &[String]) -> u64 {
    presses.iter().filter_map(|name| press_key(name)).fold(0, |all, key| all | touch_map::key_bits(key))
}

fn label_for(presses: &[String], name: &str) -> String {
    if presses.len() == 1 && press_name(&presses[0]) == name {
        name.to_owned()
    } else if presses.is_empty() {
        format!("{name}→Off")
    } else {
        presses.iter().map(|press| press_name(press)).collect::<Vec<_>>().join("+")
    }
}

impl Controls {
    /// the controls, as the player last edited them.
    pub fn load() -> Controls {
        let global_path = global_path();
        let game_path = game_path();
        Controls {
            custom: load_custom(game_path.as_deref(), &global_path),
            ..Default::default()
        }
    }

    /// Discard this game's touch layout and immediately restore the global one.
    pub fn use_global_layout(&mut self) -> std::io::Result<()> {
        let game_path = game_path().ok_or_else(|| {
            std::io::Error::new(
                std::io::ErrorKind::InvalidInput,
                "no per-game touch layout is configured",
            )
        })?;
        remove_game_override(&game_path)?;
        self.custom = crate::settings::load(&global_path());
        self.rest();
        self.around = None;
        self.drawn = None;
        Ok(())
    }

    /// let every finger go, when the overlay hides or the game pauses.
    pub fn rest(&mut self) {
        if !self.down.is_empty() {
            self.map.cancel();
            self.down.clear();
        }
    }

    fn custom_for(&mut self, (width, height): (u32, u32)) -> &mut BTreeMap<String, [f32; 3]> {
        if height > width { &mut self.custom.portrait } else { &mut self.custom.landscape }
    }

    fn saved_for(&self, (width, height): (u32, u32)) -> &BTreeMap<String, [f32; 3]> {
        if height > width { &self.custom.portrait } else { &self.custom.landscape }
    }

    fn presses_for(&self, name: &str) -> Vec<String> {
        if let Some(presses) = self.custom.presses.get(name) {
            return presses.clone();
        }
        if let Some(&key) = self.custom.buttons.get(name) {
            return if key == 0 { Vec::new() } else { vec![key_name(key).to_owned()] };
        }
        vec![name.to_owned()]
    }

    /// the controls under the screens of a portrait window, else beside
    /// them, out of their way where there is room, then moved and sized as
    /// the player edited them.
    fn place(&mut self, font: &Font, size: (u32, u32), screens: [Option<[i32; 4]>; 2]) {
        if self.around == Some((size, screens)) {
            return;
        }
        (self.around, self.drawn) = (Some((size, screens)), None);
        let (w, h) = (size.0 as f32, size.1 as f32);
        let u = w.min(h) * 0.075;
        let placed = || screens.iter().flatten();
        let round = |key, name, group, x: f32, y: f32, radius: f32| Control {
            kind: Kind::Round(key, name),
            id: name,
            group,
            at: [x, y],
            radius: radius * u,
            tall: radius * u,
            presses: vec![name.to_owned()],
            shown: true,
            shoulder: matches!(name, "L" | "R" | "ZL" | "ZR"),
            cross: false,
            opacity: OPACITY,
        };
        let flat = |key, name, x: f32, y: f32| Control {
            kind: Kind::Flat(key, name),
            id: name,
            group: name,
            at: [x, y],
            radius: (font.faces[SMALL].width(name) / 2.0 + 0.3 * u).max(0.8 * u),
            tall: 0.42 * u,
            presses: vec![name.to_owned()],
            shown: true,
            shoulder: false,
            cross: false,
            opacity: OPACITY,
        };
        let other = |kind, id, x: f32, y: f32, radius: f32| Control { kind, id, group: id, at: [x, y], radius: radius * u, tall: radius * u, presses: Vec::new(), shown: true, shoulder: false, cross: false, opacity: OPACITY };
        let face = |x: f32, y: f32| [(A, "A", 1.2, 0.0), (B, "B", 0.0, 1.2), (X, "X", 0.0, -1.2), (Y, "Y", -1.2, 0.0)].map(|(key, name, dx, dy)| round(key, name, "Face", x + dx * u, y + dy * u, 0.78));
        let mut controls = if h > w {
            let band = placed().map(|a| (a[1] + a[3]) as f32).fold(0.0, f32::max);
            let row = |fraction: f32| band + (h - band) * fraction;
            let top = band + 1.1 * u;
            vec![
                round(L2, "ZL", "L2", 1.3 * u, top, 0.75),
                round(L1, "L", "L", 3.2 * u, top, 0.75),
                round(R1, "R", "R", w - 3.2 * u, top, 0.75),
                round(R2, "ZR", "R2", w - 1.3 * u, top, 0.75),
                flat(FN, "Menu", w / 2.0, top),
                other(Kind::Stick, "Stick", 2.6 * u, row(0.42), 1.7),
                other(Kind::Dpad, "Dpad", 2.6 * u, row(0.78), 1.45),
                other(Kind::CStick, "C-stick", w - 2.7 * u, row(0.88), 1.1),
                flat(SELECT, "Select", w / 2.0 - 1.3 * u, h - 0.9 * u),
                flat(START, "Start", w / 2.0 + 1.3 * u, h - 0.9 * u),
                other(Kind::Tilt, "Tilt", w / 2.0, row(0.62), 1.2),
                flat(BLOW, "Blow", w / 2.0, row(0.22)),
            ]
            .into_iter()
            .chain(face(w - 2.7 * u, row(0.58)))
            .collect::<Vec<_>>()
        } else {
            // the middle of the room left and right of the screens, or near
            // the edge over them when there is little
            let (left, right) = (placed().map(|a| a[0] as f32).fold(w, f32::min), placed().map(|a| (a[0] + a[2]) as f32).fold(0.0, f32::max));
            let left = if left >= 5.0 * u { left / 2.0 } else { 2.5 * u };
            let right = if w - right >= 5.0 * u { (right + w) / 2.0 } else { w - 2.5 * u };
            vec![
                round(L2, "ZL", "L2", 1.3 * u, 1.0 * u, 0.75),
                round(L1, "L", "L", 3.3 * u, 1.0 * u, 0.75),
                round(R1, "R", "R", w - 3.3 * u, 1.0 * u, 0.75),
                round(R2, "ZR", "R2", w - 1.3 * u, 1.0 * u, 0.75),
                other(Kind::Stick, "Stick", left, 0.40 * h, 1.6),
                other(Kind::Dpad, "Dpad", left, 0.74 * h, 1.4),
                other(Kind::CStick, "C-stick", right, 0.78 * h, 0.95),
                flat(FN, "Menu", left, h - 0.75 * u),
                flat(SELECT, "Select", right - 1.2 * u, h - 0.75 * u),
                flat(START, "Start", right + 1.2 * u, h - 0.75 * u),
                other(Kind::Tilt, "Tilt", w / 2.0, 0.55 * h, 1.15),
                flat(BLOW, "Blow", w / 2.0, 0.18 * h),
            ]
            .into_iter()
            .chain(face(right, 0.48 * h))
            .collect()
        };
        let saved = self.saved_for(size).clone();
        for group in ["Face"] {
            if let Some(&[x, y, scale]) = saved.get(group) {
                let members: Vec<usize> = (0..controls.len()).filter(|&index| controls[index].group == group && !saved.contains_key(controls[index].id)).collect();
                let [cx, cy] = middle(&controls, &members);
                for index in members {
                    let control = &mut controls[index];
                    control.at = [x * w + (control.at[0] - cx) * scale, y * h + (control.at[1] - cy) * scale];
                    control.radius *= scale;
                    control.tall *= scale;
                }
            }
        }
        for control in &mut controls {
            if let Some(&[x, y, scale]) = saved.get(control.id).or_else(|| {
                if control.group == control.id { None } else { saved.get(control.group) }
            }) {
                if saved.contains_key(control.id) || control.group != "Face" {
                    control.at = [x * w, y * h];
                    control.radius *= scale;
                    control.tall *= scale;
                }
            }
            if button(control.kind).is_some() {
                control.presses = self.presses_for(control.id);
            }
            let extra = matches!(control.kind, Kind::Tilt) || control.id == "Blow";
            control.shown = !self.custom.hidden.get(control.id).copied().unwrap_or(extra);
            control.cross = control.kind == Kind::Dpad && self.custom.cross;
            control.opacity = self.custom.opacity.get(control.id).copied().unwrap_or(OPACITY);
        }
        self.placed = controls;
        self.sync_map(size);
    }

    fn sync_map(&mut self, size: (u32, u32)) {
        let (w, h) = (size.0 as f32, size.1 as f32);
        self.map.set_screen(w, h);
        let controls = self.placed.iter().filter(|control| control.shown).map(|control| {
            let kind = match control.kind {
                Kind::Dpad => touch_map::DPAD,
                Kind::Stick | Kind::CStick | Kind::Tilt => touch_map::STICK,
                _ => touch_map::BUTTON,
            };
            let buttons = if kind == touch_map::DPAD { touch_map::PAD } else { bits_of(&control.presses) };
            let radius = match control.kind {
                Kind::Flat(..) => control.radius.max(control.tall),
                _ => control.radius,
            };
            touch_map::Control {
                kind,
                buttons,
                stick: match control.kind { Kind::CStick => 1, Kind::Tilt => 2, _ => 0 },
                x: control.at[0] / w,
                y: control.at[1] / h,
                r: (radius / h).max(0.01),
            }
        }).collect();
        self.map.set_layout(controls);
        self.down.clear();
    }

    fn feed(&mut self, size: (u32, u32), fingers: &[(i32, f32, f32)], lifted: &[(i32, f32, f32)]) {
        let (w, h) = (size.0.max(1) as f32, size.1.max(1) as f32);
        let mut now: Vec<(i32, f32, f32)> = fingers.to_vec();
        for &finger in lifted {
            if !now.iter().any(|held| held.0 == finger.0) {
                now.push(finger);
            }
        }
        let seen: HashSet<i32> = now.iter().map(|finger| finger.0).collect();
        for &(id, x, y) in &now {
            let (nx, ny) = (x / w, y / h);
            if self.down.contains(&id) {
                self.map.moved(id, nx, ny);
            } else {
                self.map.down(id, nx, ny);
            }
        }
        let gone: Vec<i32> = self.down.difference(&seen).copied().collect();
        for id in gone {
            self.map.up(id);
        }
        self.down = seen;
    }

    /// what fingers at these places in the layout hold, by their ids.
    /// Lifted fingers stay down for this sample so a tap between frames
    /// still presses, then lift on the next.
    pub fn hold(&mut self, font: &Font, size: (u32, u32), screens: [Option<[i32; 4]>; 2], picture: Option<[i32; 4]>, fingers: &[(i32, f32, f32)], lifted: &[(i32, f32, f32)]) -> Held {
        self.place(font, size, screens);
        let (w, h) = (size.0.max(1) as f32, size.1.max(1) as f32);
        if let Some([left, top, width, height]) = picture {
            self.map.set_picture(left as f32 / w, top as f32 / h, width as f32 / w, height as f32 / h);
        } else {
            self.map.set_picture(0.0, 0.0, 0.0, 0.0);
        }
        self.feed(size, fingers, lifted);
        let mut held = Held { keys: HashSet::new(), stick: None, c_stick: None, tilt: None, free: Vec::new() };
        held.keys.extend(touch_map::keys_from_bits(self.map.buttons()));
        if self.map.stick_held(0) {
            held.stick = Some((self.map.sx[0], -self.map.sy[0]));
        }
        if self.map.stick_held(1) {
            held.c_stick = Some((self.map.sx[1], -self.map.sy[1]));
        }
        if self.map.stick_held(2) {
            held.tilt = Some((self.map.sx[2], -self.map.sy[2]));
        }
        if let Some([left, top, width, height]) = picture {
            for (_, across, down) in self.map.stylus() {
                held.free.push((left as f32 + across * width as f32, top as f32 + down * height as f32));
            }
        }
        held
    }

    /// the controls drawn over the whole layout, the ones held lit, the
    /// same overlay again while nothing changed.
    pub fn overlay(&mut self, font: &Font, held: &Held) -> Arc<Overlay> {
        let mut keys: Vec<u16> = held.keys.iter().copied().collect();
        keys.sort_unstable();
        let stick = [held.stick, held.c_stick, held.tilt].map(|at| at.map(|(x, y)| ((x * 8.0) as i8, (y * 8.0) as i8)));
        if let Some((drawn_keys, drawn_stick, overlay)) = &self.drawn {
            if *drawn_keys == keys && *drawn_stick == stick {
                return overlay.clone();
            }
        }
        let mut canvas = Canvas::new(font, self.size());
        let mut host = 0;
        let pressed: Vec<bool> = self.placed.iter().map(|control| {
            if !control.shown {
                return false;
            }
            let on = self.map.pressed(host) != 0;
            host += 1;
            on
        }).collect();
        self.draw(&mut canvas, |index, control| match control.kind {
            Kind::Round(..) | Kind::Flat(..) => pressed.get(index).copied().unwrap_or(false),
            Kind::Dpad => false,
            Kind::Stick => held.stick.is_some(),
            Kind::CStick => held.c_stick.is_some(),
            Kind::Tilt => held.tilt.is_some(),
        }, held);
        let overlay = finish(canvas);
        self.drawn = Some((keys, stick, overlay.clone()));
        overlay
    }

    fn size(&self) -> (u32, u32) {
        self.around.map_or((640, 480), |(size, _)| size)
    }

    fn draw(&self, canvas: &mut Canvas, lit: impl Fn(usize, &Control) -> bool, held: &Held) {
        let look = if self.custom.look.is_empty() { "default" } else { self.custom.look.as_str() };
        for (index, control) in self.placed.iter().enumerate() {
            if !control.shown && self.editing.is_none() {
                continue;
            }
            let ([x, y], mut r) = (control.at, control.radius);
            let on = lit(index, control);
            let rgb = fill_of(look, control.id);
            let opacity = if control.shown { control.opacity } else { control.opacity * 0.35 };
            match control.kind {
                Kind::Round(_, name) | Kind::Flat(_, name) => {
                    if on {
                        r *= 0.94;
                    }
                    paint_button(canvas, [x, y], r, control.shoulder || matches!(control.kind, Kind::Flat(..)), &label_for(&control.presses, name), on, rgb, opacity);
                }
                Kind::Dpad => {
                    let dir = [held.keys.contains(&UP), held.keys.contains(&RIGHT), held.keys.contains(&DOWN), held.keys.contains(&LEFT)];
                    paint_dpad(canvas, [x, y], r, dir, rgb, opacity, control.cross);
                }
                Kind::Stick | Kind::CStick | Kind::Tilt => {
                    let (across, down) = match control.kind {
                        Kind::Stick => held.stick,
                        Kind::CStick => held.c_stick,
                        _ => held.tilt,
                    }.unwrap_or_default();
                    paint_stick(canvas, [x, y], r, across, down, rgb, opacity, control.kind != Kind::Stick);
                }
            }
        }
    }

    pub fn editing(&self) -> bool {
        self.editing.is_some()
    }

    pub fn start_editing(&mut self) {
        self.rest();
        self.editing = Some(Editing { id: None, bar: false, panel: Panel::None, drag: None, moved: false, pinch: None, undo: Vec::new(), bar_start: None, down: None });
    }

    fn unit(&self) -> f32 {
        let (w, h) = self.size();
        (w.min(h) as f32 / 420.0).clamp(0.85, 1.6)
    }

    /// the tools along the top, in rows when the screen is narrow.
    fn tools(&self, _font: &Font) -> Vec<([f32; 4], &'static str)> {
        let (w, _) = self.size();
        let u = self.unit();
        let (m, gap, bh) = (14.0 * u, 8.0 * u, 34.0 * u);
        let mut per = TOOLS.len();
        while per > 1 && per as f32 * 64.0 * u + (per as f32 - 1.0) * gap > w as f32 - 2.0 * m {
            per = (per + 1) / 2;
        }
        let bw = (74.0 * u).min((w as f32 - 2.0 * m - (per as f32 - 1.0) * gap) / per as f32);
        let x0 = (w as f32 - (per as f32 * bw + (per as f32 - 1.0) * gap)) / 2.0;
        TOOLS.iter().enumerate().map(|(at, name)| {
            let x = x0 + (at % per) as f32 * (bw + gap);
            let y = m + (at / per) as f32 * (bh + gap);
            ([x, y, x + bw, y + bh], *name)
        }).collect()
    }

    fn control_index(&self, id: &str) -> Option<usize> {
        self.placed.iter().position(|control| control.id == id)
    }

    fn inside(area: [f32; 4], x: f32, y: f32) -> bool {
        x >= area[0] && x <= area[2] && y >= area[1] && y <= area[3]
    }

    fn bar_box(&self, id: &str) -> [f32; 4] {
        let (w, h) = self.size();
        let u = self.unit();
        let y = self.control_index(id).map_or(0.5, |index| self.placed[index].at[1] / h as f32);
        let (m, pad, row) = (14.0 * u, 8.0 * u, 34.0 * u);
        let bw = (w as f32 - 2.0 * m).min(460.0 * u);
        let bh = 3.0 * pad + 2.0 * row;
        let left = (w as f32 - bw) / 2.0;
        let top = if y > 0.5 { m } else { h as f32 - m - bh };
        [left, top, left + bw, top + bh]
    }

    fn bar_buttons(&self, id: &str) -> Vec<([f32; 4], &'static str)> {
        let u = self.unit();
        let [left, top, right, _] = self.bar_box(id);
        let (pad, row, gap) = (8.0 * u, 34.0 * u, 8.0 * u);
        let name_w = 72.0 * u;
        let val_w = 52.0 * u;
        let y1 = top + pad;
        let mut buttons = vec![
            ([left + pad + name_w, y1, left + pad + name_w + row, y1 + row], "-"),
            ([right - pad - val_w - row, y1, right - pad - val_w, y1 + row], "+"),
        ];
        let kind = self.control_index(id).map(|index| self.placed[index].kind);
        let mut row_labels: Vec<&'static str> = Vec::new();
        if matches!(kind, Some(Kind::Round(..) | Kind::Flat(..))) {
            row_labels.push("Presses");
        } else if kind == Some(Kind::Dpad) {
            row_labels.push(if self.custom.cross { "Cross" } else { "Round" });
        }
        row_labels.extend(["Look", "Hide", "Reset", "Cancel", "OK"]);
        let y2 = y1 + row + pad;
        let width = (right - left - 2.0 * pad - (row_labels.len() as f32 - 1.0) * gap) / row_labels.len() as f32;
        for (k, label) in row_labels.into_iter().enumerate() {
            let x = left + pad + k as f32 * (width + gap);
            buttons.push(([x, y2, x + width, y2 + row], label));
        }
        buttons
    }

    fn slider(&self, id: &str) -> [f32; 4] {
        let buttons = self.bar_buttons(id);
        let minus = buttons[0].0;
        let plus = buttons[1].0;
        let mid = (minus[1] + minus[3]) / 2.0;
        [minus[2] + 14.0 * self.unit(), mid - 8.0 * self.unit(), plus[0] - 14.0 * self.unit(), mid + 8.0 * self.unit()]
    }

    fn set_size(&mut self, size: (u32, u32), id: &str, scale: f32) {
        let Some(index) = self.control_index(id) else { return };
        let [x, y] = self.placed[index].at;
        let (w, h) = (size.0 as f32, size.1 as f32);
        let entry = self.custom_for(size).entry(id.to_owned()).or_insert([x / w, y / h, 1.0]);
        entry[2] = ((scale * 10.0).round() / 10.0).clamp(0.5, 4.0);
        self.around = None;
    }

    fn move_control(&mut self, size: (u32, u32), id: &str, x: f32, y: f32) {
        let (w, h) = (size.0 as f32, size.1 as f32);
        let mut px = x;
        let mut py = y;
        if self.custom.grid {
            px = (px / GRID).round() * GRID;
            py = (py / GRID).round() * GRID;
        }
        let scale = self.control_index(id).and_then(|_| self.saved_for(size).get(id).map(|entry| entry[2])).unwrap_or(1.0);
        self.custom_for(size).insert(id.to_owned(), [(px / w).clamp(0.0, 1.0), (py / h).clamp(0.0, 1.0), scale]);
        self.around = None;
    }

    /// a frame of editing with these fingers. True once Done, or when done anyway.
    pub fn edit(&mut self, font: &Font, size: (u32, u32), screens: [Option<[i32; 4]>; 2], fingers: &[(i32, f32, f32)], mut done: bool) -> bool {
        self.place(font, size, screens);
        let tools = self.tools(font);
        let Some(mut editing) = self.editing.take() else { return true };
        let down = editing.down.replace(fingers.iter().map(|finger| finger.0).collect());
        let fresh: Vec<(i32, f32, f32)> = fingers.iter().copied().filter(|finger| down.as_ref().is_some_and(|down| !down.contains(&finger.0))).collect();
        for &(id, x, y) in &fresh {
            if editing.panel != Panel::None {
                self.panel_tap(&mut editing, size, x, y);
                continue;
            }
            if editing.bar {
                if let Some(control) = editing.id {
                    if Self::inside(self.slider(control), x, y) {
                        editing.moved = true;
                        self.slide(size, control, x);
                        continue;
                    }
                    if let Some((_, action)) = self.bar_buttons(control).into_iter().find(|(area, _)| Self::inside(*area, x, y)) {
                        self.bar_tap(&mut editing, size, control, action);
                        continue;
                    }
                    if Self::inside(self.bar_box(control), x, y) {
                        continue;
                    }
                    if let Some(start) = editing.bar_start.take() {
                        if start.portrait != self.custom.portrait || start.landscape != self.custom.landscape || start.presses != self.custom.presses || start.hidden != self.custom.hidden || start.cross != self.custom.cross || start.opacity != self.custom.opacity {
                            editing.undo.push(start);
                        }
                    }
                    editing.bar = false;
                    editing.id = None;
                    self.around = None;
                }
            }
            if !editing.bar {
                if let Some(tool) = tools.iter().position(|(area, _)| Self::inside(*area, x, y)) {
                    match tool {
                        0 => {
                            if let Some(previous) = editing.undo.pop() {
                                self.custom = previous;
                                editing.id = None;
                                editing.bar = false;
                                self.around = None;
                            }
                        }
                        1 => self.custom.grid = !self.custom.grid,
                        2 => {
                            self.snapshot_into(&mut editing);
                            self.custom.hidden.insert("Tilt".into(), false);
                            self.custom.hidden.insert("Blow".into(), false);
                            self.around = None;
                        }
                        3 => editing.panel = Panel::Buttons,
                        4 => {
                            self.snapshot_into(&mut editing);
                            let now = LOOKS.iter().position(|look| *look == self.custom.look).unwrap_or(0);
                            self.custom.look = LOOKS[(now + 1) % LOOKS.len()].to_owned();
                            self.around = None;
                        }
                        5 => {
                            self.snapshot_into(&mut editing);
                            self.custom_for(size).clear();
                            self.custom.buttons.clear();
                            self.custom.presses.clear();
                            self.custom.hidden.clear();
                            self.custom.opacity.clear();
                            self.custom.cross = false;
                            editing.id = None;
                            self.around = None;
                        }
                        _ => done = true,
                    }
                    continue;
                }
            }
            if let Some(index) = nearest(&self.placed, (x, y), |_| true) {
                let control = &self.placed[index];
                editing.id = Some(control.id);
                editing.moved = false;
                editing.drag = Some((id, [x, y], control.at));
            } else if editing.bar {
                editing.bar = false;
            }
        }
        if let Some((finger, start, origin)) = editing.drag {
            if let Some(pinch) = fingers.iter().find(|other| other.0 != finger) {
                if let (Some(held), Some(control)) = (fingers.iter().find(|held| held.0 == finger), editing.id) {
                    let dist = (held.1 - pinch.1).hypot(held.2 - pinch.2);
                    let (pinch_id, start_dist, start_size) = editing.pinch.unwrap_or((pinch.0, dist.max(1.0), self.saved_for(size).get(control).map_or(1.0, |entry| entry[2])));
                    if editing.pinch.is_none() {
                        self.snapshot_into(&mut editing);
                        editing.moved = true;
                    }
                    editing.pinch = Some((pinch_id, start_dist, start_size));
                    self.set_size(size, control, start_size * dist / start_dist.max(1.0));
                }
            } else if let Some(&(_, x, y)) = fingers.iter().find(|held| held.0 == finger) {
                if !editing.moved && (x - start[0]).hypot(y - start[1]) > 12.0 {
                    self.snapshot_into(&mut editing);
                    editing.moved = true;
                }
                if editing.moved {
                    if let Some(control) = editing.id {
                        self.move_control(size, control, origin[0] + x - start[0], origin[1] + y - start[1]);
                    }
                }
            } else {
                if !editing.moved {
                    if let Some(control) = editing.id {
                        editing.bar = true;
                        editing.bar_start = Some(self.custom.clone());
                        editing.id = Some(control);
                    }
                }
                editing.drag = None;
                editing.pinch = None;
            }
        }
        self.place(font, size, screens);
        if done {
            let global_path = global_path();
            save_custom(&self.custom, game_path().as_deref(), &global_path);
            self.drawn = None;
        } else {
            self.editing = Some(editing);
        }
        done
    }

    fn snapshot_into(&self, editing: &mut Editing) {
        if editing.bar_start.is_none() {
            editing.undo.push(self.custom.clone());
        }
    }

    fn slide(&mut self, size: (u32, u32), id: &str, x: f32) {
        let slider = self.slider(id);
        let t = ((x - slider[0]) / (slider[2] - slider[0]).max(1.0)).clamp(0.0, 1.0);
        self.set_size(size, id, 0.5 + t * 3.5);
    }

    fn bar_tap(&mut self, editing: &mut Editing, size: (u32, u32), id: &'static str, action: &str) {
        let scale = self.saved_for(size).get(id).map_or(1.0, |entry| entry[2]);
        match action {
            "-" => self.set_size(size, id, scale - 0.1),
            "+" => self.set_size(size, id, scale + 0.1),
            "Presses" => editing.panel = Panel::Presses,
            "Round" | "Cross" => {
                self.custom.cross = !self.custom.cross;
                self.around = None;
            }
            "Look" => {
                let next = match self.custom.opacity.get(id).copied() {
                    None => Some(0.4),
                    Some(value) if value < 0.95 => Some((value + 0.3).min(1.0)),
                    Some(_) => None,
                };
                if let Some(value) = next {
                    self.custom.opacity.insert(id.to_owned(), value);
                } else {
                    self.custom.opacity.remove(id);
                }
                self.around = None;
            }
            "Hide" => {
                self.custom.hidden.insert(id.to_owned(), true);
                editing.bar = false;
                editing.bar_start = None;
                editing.id = None;
                self.around = None;
            }
            "Reset" => {
                self.custom_for(size).remove(id);
                self.custom.presses.remove(id);
                self.custom.buttons.remove(id);
                self.custom.hidden.remove(id);
                self.custom.opacity.remove(id);
                if id == "Dpad" {
                    self.custom.cross = false;
                }
                self.around = None;
            }
            "Cancel" => {
                if let Some(start) = editing.bar_start.take() {
                    self.custom = start;
                }
                editing.bar = false;
                editing.id = None;
                self.around = None;
            }
            _ => {
                editing.bar = false;
                editing.bar_start = None;
                editing.id = None;
            }
        }
    }

    fn panel_tap(&mut self, editing: &mut Editing, size: (u32, u32), x: f32, y: f32) {
        let chips = self.panel_chips(editing.panel, editing.id);
        if let Some((_, name)) = chips.iter().find(|(area, _)| Self::inside(*area, x, y)) {
            self.snapshot_into(editing);
            match (*name, editing.panel, editing.id) {
                ("Done", _, _) | ("Show all", Panel::Buttons, _) => {
                    if *name == "Show all" {
                        self.custom.hidden.clear();
                        self.around = None;
                    }
                    editing.panel = Panel::None;
                }
                (name, Panel::Buttons, _) => {
                    let hidden = self.custom.hidden.get(name).copied().unwrap_or(false);
                    if hidden {
                        self.custom.hidden.remove(name);
                    } else {
                        self.custom.hidden.insert(name.to_owned(), true);
                    }
                    self.around = None;
                }
                (name, Panel::Presses, Some(id)) => {
                    let mut presses = self.presses_for(id);
                    if let Some(at) = presses.iter().position(|press| press == name) {
                        if presses.len() > 1 {
                            presses.remove(at);
                        }
                    } else {
                        presses.push(name.to_owned());
                    }
                    self.custom.buttons.remove(id);
                    if presses == [id.to_owned()] {
                        self.custom.presses.remove(id);
                    } else {
                        self.custom.presses.insert(id.to_owned(), presses);
                    }
                    self.around = None;
                }
                _ => {}
            }
        } else {
            editing.panel = Panel::None;
        }
        let _ = size;
    }

    fn panel_chips(&self, panel: Panel, id: Option<&str>) -> Vec<([f32; 4], &'static str)> {
        let (w, h) = self.size();
        let u = self.unit();
        let names: Vec<&'static str> = match panel {
            Panel::Buttons => self.placed.iter().map(|control| control.id).chain(["Show all", "Done"]).collect(),
            Panel::Presses => PRESS_CHIPS.iter().copied().chain(["Done"]).collect(),
            Panel::None => return Vec::new(),
        };
        let _ = id;
        let cols = 4;
        let chip_w = ((w as f32 - 40.0 * u) / cols as f32).min(140.0 * u);
        let chip_h = 32.0 * u;
        let rows = names.len().div_ceil(cols);
        let top = h as f32 * 0.5 - rows as f32 * (chip_h + 8.0 * u) / 2.0;
        let left = (w as f32 - cols as f32 * chip_w - (cols as f32 - 1.0) * 8.0 * u) / 2.0;
        names.into_iter().enumerate().map(|(at, name)| {
            let x = left + (at % cols) as f32 * (chip_w + 8.0 * u);
            let y = top + (at / cols) as f32 * (chip_h + 8.0 * u);
            ([x, y, x + chip_w, y + chip_h], name)
        }).collect()
    }

    /// the controls as they are edited, the Peanuts editor chrome over them.
    pub fn edit_overlay(&self, font: &Font) -> Arc<Overlay> {
        let (w, h) = self.size();
        let mut canvas = Canvas::new(font, (w, h));
        let editing = self.editing.as_ref();
        if self.custom.grid {
            let mut x = GRID;
            while x < w as f32 {
                canvas.fill([x, 0.0, x + 1.0, h as f32], rgba([255, 255, 255], 36));
                x += GRID;
            }
            let mut y = GRID;
            while y < h as f32 {
                canvas.fill([0.0, y, w as f32, y + 1.0], rgba([255, 255, 255], 36));
                y += GRID;
            }
        }
        let id = editing.and_then(|editing| editing.id);
        let held = Held { keys: HashSet::new(), stick: None, c_stick: None, tilt: None, free: Vec::new() };
        self.draw(&mut canvas, |_, _| false, &held);
        if let Some(id) = id {
            if let Some(index) = self.control_index(id) {
                let control = &self.placed[index];
                ring(&mut canvas, control.at, control.radius + 6.0, rgba([255, 210, 60], 230));
                let grab = if matches!(control.kind, Kind::Stick | Kind::CStick | Kind::Tilt) { 1.4 } else if control.kind == Kind::Dpad { 1.3 } else { 1.0 };
                ring(&mut canvas, control.at, control.radius * grab, rgba([255, 210, 60], 140));
            }
        }
        let bar = editing.is_some_and(|editing| editing.bar);
        if !bar {
            for (area, name) in self.tools(font) {
                let style = if name == "Done" { 2 } else if name == "Grid" && self.custom.grid { 1 } else if name == "Undo" && editing.is_none_or(|editing| editing.undo.is_empty()) { 3 } else { 0 };
                tool_button(&mut canvas, area, name, style);
            }
        } else if let Some(id) = id {
            let area = self.bar_box(id);
            canvas.fill(area, rgba([30, 30, 30], 225));
            label(&mut canvas, SMALL, id, [area[0] + 40.0 * self.unit(), (area[1] + area[3]) / 2.0 - 16.0 * self.unit()]);
            let scale = self.saved_for(self.size()).get(id).map_or(1.0, |entry| entry[2]);
            label(&mut canvas, SMALL, &format!("{scale:.1}×"), [area[2] - 28.0 * self.unit(), area[1] + 10.0 * self.unit()]);
            for (button, name) in self.bar_buttons(id) {
                tool_button(&mut canvas, button, name, if name == "OK" { 2 } else { 0 });
            }
            let slider = self.slider(id);
            canvas.fill(slider, rgba([255, 255, 255], 120));
            let t = ((scale - 0.5) / 3.5).clamp(0.0, 1.0);
            let knob = slider[0] + t * (slider[2] - slider[0]);
            canvas.fill([slider[0], slider[1], knob, slider[3]], rgba([255, 210, 60], 255));
            canvas.disc([knob, (slider[1] + slider[3]) / 2.0], 10.0 * self.unit(), rgba([255, 210, 60], 255));
        }
        if let Some(panel) = editing.map(|editing| editing.panel).filter(|panel| *panel != Panel::None) {
            canvas.fill([0.0, 0.0, w as f32, h as f32], rgba([0, 0, 0], 140));
            for (area, name) in self.panel_chips(panel, id) {
                let on = match panel {
                    Panel::Buttons => name == "Show all" || name == "Done" || !self.custom.hidden.get(name).copied().unwrap_or(false),
                    Panel::Presses => name == "Done" || id.is_some_and(|id| self.presses_for(id).iter().any(|press| press == name)),
                    Panel::None => false,
                };
                tool_button(&mut canvas, area, name, if on { 1 } else { 0 });
            }
        }
        let hint = if bar { "" } else { "Drag a control to move it. Tap it for its size. Two fingers resize it." };
        if !hint.is_empty() {
            let y = self.tools(font).last().map_or(40.0, |tool| tool.0[3] + 18.0);
            label(&mut canvas, SMALL, hint, [w as f32 / 2.0, y]);
        }
        finish(canvas)
    }
}

/// the middle of some controls.
fn middle(controls: &[Control], members: &[usize]) -> [f32; 2] {
    let count = members.len().max(1) as f32;
    let sum = members.iter().fold([0.0, 0.0], |[x, y], &index| [x + controls[index].at[0], y + controls[index].at[1]]);
    [sum[0] / count, sum[1] / count]
}

/// text centred on a point.
fn label(canvas: &mut Canvas, face: usize, name: &str, [x, y]: [f32; 2]) {
    let width = canvas.measure(face, name);
    let top = y - canvas.ascent(face) * 0.6;
    canvas.text(face, name, x - width / 2.0, top, rgba([255, 255, 255], 220), false);
}

fn fill_of(look: &str, id: &str) -> Option<[u8; 3]> {
    match look {
        "light" => Some([244, 244, 246]),
        "red_blue" => Some(if matches!(id, "ZL" | "L" | "Select" | "Stick" | "Dpad" | "Menu") { [0, 150, 200] } else { [230, 55, 40] }),
        "four_colors" => match id {
            "A" => Some([205, 45, 45]),
            "B" => Some([235, 185, 25]),
            "X" => Some([45, 95, 205]),
            "Y" => Some([35, 150, 75]),
            _ => None,
        },
        _ => None,
    }
}

fn alpha(opacity: f32, share: f32) -> u8 {
    (255.0 * (opacity * share).clamp(0.0, 1.0)) as u8
}

fn ink(rgb: Option<[u8; 3]>, held: bool, opacity: f32) -> [u8; 4] {
    let clear = (opacity / 0.4).min(1.0);
    if held || rgb.is_some_and(light_fill) {
        rgba([20, 20, 24], alpha(clear, 0.95))
    } else {
        rgba([255, 255, 255], alpha(clear, 0.95))
    }
}

fn light_fill([r, g, b]: [u8; 3]) -> bool {
    let lin = |c: u8| {
        let c = c as f32 / 255.0;
        if c <= 0.04045 { c / 12.92 } else { ((c + 0.055) / 1.055).powf(2.4) }
    };
    let luminance = 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b);
    1.05 / (luminance + 0.05) < 3.0
}

fn paint_base(canvas: &mut Canvas, at: [f32; 2], r: f32, shoulder: bool, held: bool, rgb: Option<[u8; 3]>, opacity: f32) {
    let fill = if held {
        rgba([255, 255, 255], alpha((opacity / 0.4).min(1.0), 0.93))
    } else if let Some(rgb) = rgb {
        rgba(rgb, alpha(opacity, 1.25))
    } else {
        rgba([18, 18, 19], alpha(opacity, 0.8))
    };
    let edge = rgba([255, 255, 255], alpha((opacity / 0.4).min(1.0), 0.22));
    if shoulder {
        pill(canvas, at, r, r * 0.62, edge);
        pill(canvas, at, r - 1.5, r * 0.62 - 1.5, fill);
    } else {
        canvas.disc(at, r, edge);
        canvas.disc(at, (r - 1.5).max(1.0), fill);
    }
}

fn paint_button(canvas: &mut Canvas, at: [f32; 2], r: f32, shoulder: bool, text: &str, held: bool, rgb: Option<[u8; 3]>, opacity: f32) {
    paint_base(canvas, at, r, shoulder, held, rgb, opacity);
    let face = if text.len() > 2 { SMALL } else { BIG };
    let color = ink(rgb, held, opacity);
    let width = canvas.measure(face, text);
    let top = at[1] - canvas.ascent(face) * 0.6;
    canvas.text(face, text, at[0] - width / 2.0, top, color, false);
}

fn paint_dpad(canvas: &mut Canvas, [x, y]: [f32; 2], r: f32, held: [bool; 4], rgb: Option<[u8; 3]>, opacity: f32, cross: bool) {
    if cross {
        let arm = r * 0.36;
        paint_base(canvas, [x, y], arm, true, false, rgb, opacity);
        canvas.fill([x - arm, y - r, x + arm, y + r], rgba(rgb.unwrap_or([18, 18, 19]), alpha(opacity, if rgb.is_some() { 1.25 } else { 0.8 })));
        canvas.fill([x - r, y - arm, x + r, y + arm], rgba(rgb.unwrap_or([18, 18, 19]), alpha(opacity, if rgb.is_some() { 1.25 } else { 0.8 })));
    } else {
        paint_base(canvas, [x, y], r, false, false, rgb, opacity);
    }
    let marks = ["↑", "→", "↓", "←"];
    let spots = [[x, y - r * 0.58], [x + r * 0.58, y], [x, y + r * 0.58], [x - r * 0.58, y]];
    for (k, mark) in marks.iter().enumerate() {
        if held[k] {
            canvas.disc(spots[k], r * 0.24, rgba([255, 255, 255], alpha((opacity / 0.4).min(1.0), 0.93)));
        }
        let color = if held[k] { rgba([20, 20, 24], 240) } else { ink(rgb, false, opacity) };
        let width = canvas.measure(BIG, mark);
        canvas.text(BIG, mark, spots[k][0] - width / 2.0, spots[k][1] - canvas.ascent(BIG) * 0.6, color, false);
    }
}

fn paint_stick(canvas: &mut Canvas, [x, y]: [f32; 2], r: f32, across: f32, down: f32, rgb: Option<[u8; 3]>, opacity: f32, c_stick: bool) {
    let held = across != 0.0 || down != 0.0;
    let base = if let Some(rgb) = rgb { rgba(rgb, alpha(opacity, 0.9)) } else { rgba([18, 18, 19], alpha(opacity, 0.56)) };
    canvas.disc([x, y], r, rgba([255, 255, 255], alpha((opacity / 0.4).min(1.0), 0.22)));
    canvas.disc([x, y], (r - 1.5).max(1.0), base);
    let kr = r * 0.52;
    let knob = [x + across * r * 0.5, y + down * r * 0.5];
    let fill = if held { rgba([255, 255, 255], 230) } else if rgb.is_some() { rgba([220, 220, 224], alpha(opacity, 0.95)) } else { rgba([85, 85, 94], alpha(opacity, 0.95)) };
    canvas.disc(knob, kr, fill);
    if c_stick {
        let color = if held { rgba([20, 20, 24], 240) } else { rgba([255, 255, 255], 220) };
        let width = canvas.measure(SMALL, "C");
        canvas.text(SMALL, "C", knob[0] - width / 2.0, knob[1] - canvas.ascent(SMALL) * 0.6, color, false);
    }
}

fn pill(canvas: &mut Canvas, [x, y]: [f32; 2], half_w: f32, half_h: f32, color: [u8; 4]) {
    canvas.fill([x - half_w + half_h, y - half_h, x + half_w - half_h, y + half_h], color);
    canvas.disc([x - half_w + half_h, y], half_h, color);
    canvas.disc([x + half_w - half_h, y], half_h, color);
}

fn ring(canvas: &mut Canvas, [x, y]: [f32; 2], radius: f32, color: [u8; 4]) {
    let steps = (radius * 0.7).max(18.0) as i32;
    for step in 0..steps {
        let angle = step as f32 / steps as f32 * std::f32::consts::TAU;
        canvas.disc([x + angle.cos() * radius, y + angle.sin() * radius], 1.6, color);
    }
}

fn tool_button(canvas: &mut Canvas, [left, top, right, bottom]: [f32; 4], name: &str, style: u8) {
    let fill = match style {
        2 => rgba([255, 210, 60], 230),
        1 => rgba([255, 255, 255], 230),
        _ => rgba([40, 40, 40], 200),
    };
    canvas.fill([left, top, right, bottom], fill);
    canvas.outline([left, top, right, bottom], 1.5, rgba([255, 255, 255], if style == 3 { 90 } else { 220 }));
    let color = if style == 1 || style == 2 { rgba([0, 0, 0], 255) } else { rgba([255, 255, 255], if style == 3 { 110 } else { 255 }) };
    let width = canvas.measure(SMALL, name);
    let y = (top + bottom) / 2.0 - canvas.ascent(SMALL) * 0.6;
    canvas.text(SMALL, name, (left + right) / 2.0 - width / 2.0, y, color, false);
}

fn finish(canvas: Canvas) -> Arc<Overlay> {
    let mut overlay = canvas.finish();
    overlay.whole = true;
    Arc::new(overlay)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn game_touch_layout_inherits_global_until_overridden_and_cleared() {
        let root = std::env::temp_dir().join(format!(
            "apricot-touch-layout-{}-{}",
            std::process::id(),
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap()
                .as_nanos()
        ));
        let global_path = root.join("global/touch.toml");
        let game_path = root.join("game/data/touch.toml");
        let mut global = Custom::default();
        global.grid = true;
        global.look = "light".into();
        save_custom(&global, None, &global_path);

        assert!(load_custom(Some(&game_path), &global_path).grid);

        let mut game = Custom::default();
        game.look = "red_blue".into();
        save_custom(&game, Some(&game_path), &global_path);
        let overridden = load_custom(Some(&game_path), &global_path);
        assert!(!overridden.grid);
        assert_eq!(overridden.look, "red_blue");
        assert!(load_custom(None, &global_path).grid);

        std::fs::write(game_path.with_extension("new"), "interrupted write").unwrap();
        remove_game_override(&game_path).unwrap();
        let inherited = load_custom(Some(&game_path), &global_path);
        assert!(inherited.grid);
        assert_eq!(inherited.look, "light");

        std::fs::remove_dir_all(root).unwrap();
    }

    fn bottom() -> Option<[i32; 4]> {
        Some([135, 648, 810, 607])
    }

    /// a phone held upright: a finger on each stick keeps it however far it
    /// slides off, the C-stick as the circle pad, both pushed all the way
    /// that way, while a third finger holds A
    #[test]
    fn both_sticks_keep_their_fingers_off_them() {
        let font = Font::load();
        let mut controls = Controls::default();
        let (size, screens) = ((1080, 2340), [Some([0, 0, 1080, 648]), Some([135, 648, 810, 607])]);
        controls.place(&font, size, screens);
        let where_is = |kind: Kind| controls.placed.iter().find(|control| control.kind == kind).unwrap().at;
        let (stick, c_stick, a) = (where_is(Kind::Stick), where_is(Kind::CStick), where_is(Kind::Round(A, "A")));
        let held = controls.hold(&font, size, screens, bottom(), &[(1, stick[0], stick[1]), (2, c_stick[0], c_stick[1]), (3, a[0], a[1])], &[]);
        assert_eq!((held.stick, held.c_stick), (Some((0.0, 0.0)), Some((0.0, 0.0))));
        assert!(held.keys.contains(&A));
        let held = controls.hold(&font, size, screens, bottom(), &[(1, stick[0] - 900.0, stick[1]), (2, c_stick[0], c_stick[1] - 1500.0), (3, a[0], a[1])], &[]);
        let near = |at: Option<(f32, f32)>, want: (f32, f32)| at.is_some_and(|(x, y)| (x - want.0).abs() < 1e-5 && (y - want.1).abs() < 1e-5);
        assert!(near(held.stick, (-1.0, 0.0)), "{:?}", held.stick);
        assert!(near(held.c_stick, (0.0, -1.0)), "{:?}", held.c_stick);
        assert!(held.keys.contains(&A) && held.free.is_empty());
        // the C-stick's finger lifted, the circle pad's still held
        let held = controls.hold(&font, size, screens, bottom(), &[(1, stick[0] - 900.0, stick[1])], &[]);
        assert!(held.c_stick.is_none() && near(held.stick, (-1.0, 0.0)));
    }

    #[test]
    fn touch_button_mapping_changes_emitted_key_and_is_saved_compatibly() {
        let font = Font::load();
        let mut controls = Controls::default();
        let size = (1080, 2340);
        let screens = [Some([0, 0, 1080, 648]), Some([135, 648, 810, 607])];
        controls.custom.buttons.insert("A".into(), B);
        controls.place(&font, size, screens);
        let at = controls.placed.iter().find(|control| matches!(control.kind, Kind::Round(_, "A"))).unwrap().at;
        let held = controls.hold(&font, size, screens, bottom(), &[(1, at[0], at[1])], &[]);
        assert!(held.keys.contains(&B));
        assert!(!held.keys.contains(&A));
        assert_eq!(label_for(&["B".into()], "A"), "B");

        let legacy: Custom = toml::from_str("portrait = { Face = [0.5, 0.5, 1.0] }").unwrap();
        assert!(legacy.buttons.is_empty());
        controls.custom.presses.insert("A".into(), vec!["B".into()]);
        let serialized = toml::to_string(&controls.custom).unwrap();
        let loaded: Custom = toml::from_str(&serialized).unwrap();
        assert_eq!(loaded.presses.get("A").map(Vec::as_slice), Some(["B".to_owned()].as_slice()));
    }

    #[test]
    fn editor_opens_a_control_bar_and_a_press_can_be_added() {
        let font = Font::load();
        let mut controls = Controls::default();
        let size = (1080, 2340);
        let screens = [Some([0, 0, 1080, 648]), Some([135, 648, 810, 607])];
        controls.start_editing();
        controls.edit(&font, size, screens, &[], false);
        let a = controls.placed.iter().find(|control| control.id == "A").unwrap().at;
        controls.edit(&font, size, screens, &[(1, a[0], a[1])], false);
        controls.edit(&font, size, screens, &[], false);
        assert!(controls.editing.as_ref().is_some_and(|editing| editing.bar));
        let presses = controls.bar_buttons("A").into_iter().find(|(_, name)| *name == "Presses").unwrap().0;
        let tap = [(2, (presses[0] + presses[2]) / 2.0, (presses[1] + presses[3]) / 2.0)];
        controls.edit(&font, size, screens, &tap, false);
        controls.edit(&font, size, screens, &[], false);
        let chip = controls.panel_chips(Panel::Presses, Some("A")).into_iter().find(|(_, name)| *name == "B").unwrap().0;
        controls.edit(&font, size, screens, &[(3, (chip[0] + chip[2]) / 2.0, (chip[1] + chip[3]) / 2.0)], false);
        assert_eq!(controls.custom.presses.get("A").map(Vec::as_slice), Some(["A".to_owned(), "B".to_owned()].as_slice()));
        assert_eq!(controls.placed.iter().find(|control| control.id == "A").unwrap().at, a);
    }

    #[test]
    fn a_hidden_button_is_left_out_of_play() {
        let font = Font::load();
        let mut controls = Controls::default();
        let size = (1080, 2340);
        let screens = [Some([0, 0, 1080, 648]), Some([135, 648, 810, 607])];
        controls.custom.hidden.insert("A".into(), true);
        controls.place(&font, size, screens);
        let at = controls.placed.iter().find(|control| control.id == "A").unwrap().at;
        let held = controls.hold(&font, size, screens, bottom(), &[(1, at[0], at[1])], &[]);
        assert!(!held.keys.contains(&A));
    }

    #[test]
    fn a_finger_between_a_and_b_presses_both_and_a_tap_that_lifted_still_counts() {
        let font = Font::load();
        let mut controls = Controls::default();
        let size = (1080, 2340);
        let screens = [Some([0, 0, 1080, 648]), Some([135, 648, 810, 607])];
        controls.place(&font, size, screens);
        let a = controls.placed.iter().find(|control| control.id == "A").unwrap().at;
        let b = controls.placed.iter().find(|control| control.id == "B").unwrap().at;
        let mid = [(a[0] + b[0]) / 2.0, (a[1] + b[1]) / 2.0];
        let held = controls.hold(&font, size, screens, bottom(), &[(1, mid[0], mid[1])], &[]);
        assert!(held.keys.contains(&A) && held.keys.contains(&B), "{:?}", held.keys);
        controls.rest();
        let held = controls.hold(&font, size, screens, bottom(), &[], &[(2, a[0], a[1])]);
        assert!(held.keys.contains(&A));
        let held = controls.hold(&font, size, screens, bottom(), &[], &[]);
        assert!(!held.keys.contains(&A));
    }

    #[test]
    fn a_chord_mapping_presses_every_listed_button() {
        let font = Font::load();
        let mut controls = Controls::default();
        let size = (1080, 2340);
        let screens = [Some([0, 0, 1080, 648]), Some([135, 648, 810, 607])];
        controls.custom.presses.insert("A".into(), vec!["A".into(), "B".into()]);
        controls.place(&font, size, screens);
        let at = controls.placed.iter().find(|control| control.id == "A").unwrap().at;
        let held = controls.hold(&font, size, screens, bottom(), &[(1, at[0], at[1])], &[]);
        assert!(held.keys.contains(&A) && held.keys.contains(&B));
        assert_eq!(label_for(&["A".into(), "B".into()], "A"), "A+B");
    }
}

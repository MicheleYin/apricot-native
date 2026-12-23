//! Peanuts Native on-screen control input (`dm/host/android/input_map.c`):
//! hit tests, paired face buttons, D-pad diagonals, stick grab, and the
//! fingers that miss every control and become the 3DS touch screen.

pub const MAX: usize = 24;
pub const FINGERS: usize = 16;

pub const BUTTON: i32 = 0;
pub const STICK: i32 = 1;
pub const DPAD: i32 = 2;

pub const A: u64 = 1 << 0;
pub const B: u64 = 1 << 1;
pub const X: u64 = 1 << 2;
pub const Y: u64 = 1 << 3;
pub const L: u64 = 1 << 6;
pub const R: u64 = 1 << 7;
pub const ZL: u64 = 1 << 8;
pub const ZR: u64 = 1 << 9;
pub const PLUS: u64 = 1 << 10;
pub const MINUS: u64 = 1 << 11;
pub const LEFT: u64 = 1 << 12;
pub const UP: u64 = 1 << 13;
pub const RIGHT: u64 = 1 << 14;
pub const DOWN: u64 = 1 << 15;
pub const MENU: u64 = 1 << 16;
pub const BLOW: u64 = 1 << 17;
pub const FACE: u64 = A | B | X | Y;
pub const PAD: u64 = UP | DOWN | LEFT | RIGHT;

const STICK_GRAB: f32 = 1.4;
const STICK_FULL: f32 = 0.8;
const STICK_DEAD: f32 = 0.1;
const DPAD_GRAB: f32 = 1.3;
const DPAD_HOLD: f32 = 1.4;
const BUTTON_GRAB: f32 = 1.5;
const BUTTON_HOLD: f32 = 1.5;

#[derive(Clone, Copy, Debug)]
pub struct Control {
    pub kind: i32,
    pub buttons: u64,
    pub stick: i32,
    pub x: f32,
    pub y: f32,
    pub r: f32,
}

#[derive(Clone, Copy, Debug, Default)]
struct Pointer {
    id: i32,
    ctl: i32,
    slot: i32,
    x: f32,
    y: f32,
    on: u32,
    dir: u64,
}

#[derive(Clone, Debug)]
pub struct Map {
    pub controls: Vec<Control>,
    sw: f32,
    sh: f32,
    gx: f32,
    gy: f32,
    gw: f32,
    gh: f32,
    pointers: Vec<Pointer>,
    pub pressed: Vec<u64>,
    pub sx: [f32; 3],
    pub sy: [f32; 3],
    pair: i32,
    diagonal: i32,
    dpad_slide: bool,
}

impl Default for Map {
    fn default() -> Self {
        let map = Self {
            controls: Vec::new(),
            sw: 16.0,
            sh: 9.0,
            gx: 0.0,
            gy: 0.0,
            gw: 1.0,
            gh: 1.0,
            pointers: Vec::new(),
            pressed: Vec::new(),
            sx: [0.0; 3],
            sy: [0.0; 3],
            pair: 50,
            diagonal: 80,
            dpad_slide: true,
        };
        map
    }
}

impl Map {
    pub fn set_screen(&mut self, width: f32, height: f32) {
        if width > 0.0 && height > 0.0 {
            self.sw = width;
            self.sh = height;
        }
    }

    /// Normalized picture rectangle. Free touches inside it become stylus input.
    /// A zero width or height drops every free touch.
    pub fn set_picture(&mut self, x: f32, y: f32, w: f32, h: f32) {
        self.gx = x;
        self.gy = y;
        self.gw = w;
        self.gh = h;
    }

    pub fn stick_held(&self, stick: i32) -> bool {
        self.pointers.iter().any(|pointer| {
            pointer.ctl >= 0
                && self.controls.get(pointer.ctl as usize).is_some_and(|control| control.kind == STICK && control.stick == stick)
        })
    }

    pub fn pressed(&self, index: usize) -> u64 {
        self.pressed.get(index).copied().unwrap_or(0)
    }

    pub fn set_layout(&mut self, controls: Vec<Control>) {
        self.pointers.clear();
        self.controls = controls.into_iter().take(MAX).collect();
        for control in &mut self.controls {
            if control.stick != 1 && control.stick != 2 {
                control.stick = 0;
            }
            if control.r <= 0.0 {
                control.r = 0.01;
            }
        }
        self.pressed = vec![0; self.controls.len()];
        self.sx = [0.0; 3];
        self.sy = [0.0; 3];
    }

    pub fn down(&mut self, id: i32, x: f32, y: f32) {
        if self.pointers.iter().any(|p| p.id == id) || self.pointers.len() >= FINGERS {
            return;
        }
        let mut pointer = Pointer {
            id,
            ctl: self.hit(x, y),
            slot: -1,
            x,
            y,
            on: 0,
            dir: 0,
        };
        if pointer.ctl >= 0 && self.controls[pointer.ctl as usize].kind == STICK {
            if self.pointers.iter().any(|p| p.ctl == pointer.ctl) {
                pointer.ctl = -2;
                self.pointers.push(pointer);
                return;
            }
        }
        if pointer.ctl >= 0 {
            if self.controls[pointer.ctl as usize].kind != STICK {
                self.feel(&mut pointer);
            }
            self.pointers.push(pointer);
            self.update();
            return;
        }
        if !self.in_picture(x, y) {
            pointer.ctl = -2;
            self.pointers.push(pointer);
            return;
        }
        pointer.ctl = -1;
        let mut used = 0u32;
        for other in &self.pointers {
            if other.ctl == -1 && other.slot >= 0 {
                used |= 1 << other.slot;
            }
        }
        for slot in 0..FINGERS as i32 {
            if used & (1 << slot) == 0 {
                pointer.slot = slot;
                break;
            }
        }
        self.pointers.push(pointer);
    }

    pub fn moved(&mut self, id: i32, x: f32, y: f32) {
        let Some(index) = self.pointers.iter().position(|p| p.id == id) else {
            return;
        };
        self.pointers[index].x = x;
        self.pointers[index].y = y;
        let ctl = self.pointers[index].ctl;
        if ctl >= 0 {
            if self.controls[ctl as usize].kind != STICK {
                let mut pointer = self.pointers[index];
                self.feel(&mut pointer);
                self.pointers[index] = pointer;
            }
            self.update();
        }
    }

    pub fn up(&mut self, id: i32) {
        let Some(index) = self.pointers.iter().position(|p| p.id == id) else {
            return;
        };
        let ctl = self.pointers[index].ctl;
        self.pointers.swap_remove(index);
        if ctl >= 0 {
            self.update();
        }
    }

    pub fn cancel(&mut self) {
        self.pointers.clear();
        self.update();
    }

    pub fn buttons(&self) -> u64 {
        self.pressed.iter().copied().fold(0, |all, bits| all | bits)
    }

    /// Stylus fingers in picture coordinates, 0..1.
    pub fn stylus(&self) -> Vec<(i32, f32, f32)> {
        self.pointers
            .iter()
            .filter(|p| p.ctl == -1)
            .map(|p| {
                let mut x = (p.x - self.gx) / if self.gw > 0.0 { self.gw } else { 1.0 };
                let mut y = (p.y - self.gy) / if self.gh > 0.0 { self.gh } else { 1.0 };
                x = x.clamp(0.0, 0.9999);
                y = y.clamp(0.0, 0.9999);
                (p.slot, x, y)
            })
            .collect()
    }

    fn aspect(&self) -> f32 {
        if self.sh > 0.0 && self.sw > 0.0 {
            self.sw / self.sh
        } else {
            1.0
        }
    }

    fn dist(&self, control: &Control, x: f32, y: f32) -> (f32, f32, f32) {
        let dx = (x - control.x) * self.aspect();
        let dy = y - control.y;
        (dx, dy, (dx * dx + dy * dy).sqrt())
    }

    fn grab(control: &Control) -> f32 {
        match control.kind {
            STICK => STICK_GRAB,
            DPAD => DPAD_GRAB,
            _ => BUTTON_GRAB,
        }
    }

    fn chordable(a: &Control, b: &Control) -> bool {
        if a.kind != BUTTON || b.kind != BUTTON || a.buttons == 0 || b.buttons == 0 {
            return false;
        }
        let union = a.buttons | b.buttons;
        if union & !FACE == 0 {
            return true;
        }
        union & !PAD == 0 && union & UP & DOWN == 0 && union & LEFT & RIGHT == 0
    }

    fn reach(&self, pointer: Option<&Pointer>, x: f32, y: f32) -> Vec<f32> {
        let mut scores = vec![1e9; self.controls.len()];
        for (i, control) in self.controls.iter().enumerate() {
            if control.kind == STICK {
                continue;
            }
            let held = pointer.is_some_and(|p| p.on & (1 << i) != 0);
            let hold = if held {
                if control.kind == DPAD { DPAD_HOLD } else { BUTTON_HOLD }
            } else {
                1.0
            };
            let value = self.dist(control, x, y).2 / control.r / hold;
            if value <= Self::grab(control) {
                scores[i] = value;
            }
        }
        let mut keep = scores.clone();
        for i in 0..self.controls.len() {
            if self.controls[i].kind != BUTTON
                || !(scores[i] > 1.0 && scores[i] < 1e9)
                || pointer.is_some_and(|p| p.on & (1 << i) != 0)
            {
                continue;
            }
            let pair = (0..self.controls.len()).any(|j| {
                j != i && scores[j] < 1e9 && Self::chordable(&self.controls[i], &self.controls[j])
            });
            if !pair {
                keep[i] = 1e9;
            }
        }
        keep
    }

    fn hit(&self, x: f32, y: f32) -> i32 {
        let scores = self.reach(None, x, y);
        let mut best = -1;
        let mut best_score = 0.0;
        for (i, control) in self.controls.iter().enumerate() {
            let score = if control.kind == STICK {
                let value = self.dist(control, x, y).2 / control.r;
                if value > STICK_GRAB {
                    continue;
                }
                value
            } else if scores[i] >= 1e9 {
                continue;
            } else {
                scores[i]
            };
            if best < 0 || score < best_score {
                best = i as i32;
                best_score = score;
            }
        }
        best
    }

    fn slope(pct: i32) -> f32 {
        let f = 2.0 * pct as f32 / (100.0 + pct as f32);
        ((45.0 - 22.5 * f) * 0.017453292).tan()
    }

    fn dpad_dir(dx: f32, dy: f32, r: f32, k: f32) -> u64 {
        if (dx * dx + dy * dy).sqrt() < r * 0.2 {
            return 0;
        }
        let mut bits = 0;
        if dx > dy.abs() * k {
            bits |= RIGHT;
        }
        if -dx > dy.abs() * k {
            bits |= LEFT;
        }
        if dy > dx.abs() * k {
            bits |= DOWN;
        }
        if -dy > dx.abs() * k {
            bits |= UP;
        }
        bits
    }

    fn at_point(&self, pointer: &Pointer, x: f32, y: f32, k: f32, kd: f32) -> (u32, u64) {
        let scores = self.reach(Some(pointer), x, y);
        let mut best = -1;
        let mut next = -1;
        let mut best_score = 0.0;
        let mut next_score = 0.0;
        for (i, score) in scores.iter().copied().enumerate() {
            if score < 1e9 && (best < 0 || score < best_score) {
                best = i as i32;
                best_score = score;
            }
        }
        if best < 0 {
            return (0, 0);
        }
        let control = &self.controls[best as usize];
        if control.kind == DPAD {
            let (dx, dy, _) = self.dist(control, x, y);
            return (1 << best, Self::dpad_dir(dx, dy, control.r, kd));
        }
        for (i, score) in scores.iter().copied().enumerate() {
            if i as i32 != best
                && score < 1e9
                && Self::chordable(control, &self.controls[i])
                && (next < 0 || score < next_score)
            {
                next = i as i32;
                next_score = score;
            }
        }
        let mut on = 1 << best;
        if next >= 0 && k > 0.0 && best_score >= next_score * k {
            on |= 1 << next;
        }
        (on, 0)
    }

    fn feel(&self, pointer: &mut Pointer) {
        if !self.dpad_slide && pointer.dir != 0 {
            return;
        }
        let k = if self.pair > 0 { Self::slope(self.pair) } else { 0.0 };
        let (on, dir) = self.at_point(pointer, pointer.x, pointer.y, k, Self::slope(self.diagonal));
        pointer.on = on;
        pointer.dir = dir;
    }

    fn tilt(&mut self, pointer: &Pointer) {
        let control = self.controls[pointer.ctl as usize];
        let (dx, dy, _) = self.dist(&control, pointer.x, pointer.y);
        let mut sx = dx / (control.r * STICK_FULL);
        let mut sy = -dy / (control.r * STICK_FULL);
        let mag = (sx * sx + sy * sy).sqrt();
        if mag > 1.0 {
            sx /= mag;
            sy /= mag;
        }
        if mag < STICK_DEAD {
            sx = 0.0;
            sy = 0.0;
        }
        let stick = control.stick as usize;
        self.sx[stick] = sx;
        self.sy[stick] = sy;
    }

    fn update(&mut self) {
        self.pressed = vec![0; self.controls.len()];
        self.sx = [0.0; 3];
        self.sy = [0.0; 3];
        let pointers = self.pointers.clone();
        for pointer in pointers {
            if pointer.ctl < 0 {
                continue;
            }
            if self.controls[pointer.ctl as usize].kind == STICK {
                self.tilt(&pointer);
                continue;
            }
            for i in 0..self.controls.len() {
                if pointer.on & (1 << i) != 0 {
                    self.pressed[i] |= if self.controls[i].kind == DPAD {
                        pointer.dir
                    } else {
                        self.controls[i].buttons
                    };
                }
            }
        }
    }

    fn in_picture(&self, x: f32, y: f32) -> bool {
        x >= self.gx && y >= self.gy && x < self.gx + self.gw && y < self.gy + self.gh
    }
}

pub fn key_bits(key: u16) -> u64 {
    match key {
        crate::input::A => A,
        crate::input::B => B,
        crate::input::X => X,
        crate::input::Y => Y,
        crate::input::L1 => L,
        crate::input::R1 => R,
        crate::input::L2 => ZL,
        crate::input::R2 => ZR,
        crate::input::START => PLUS,
        crate::input::SELECT => MINUS,
        crate::input::UP => UP,
        crate::input::DOWN => DOWN,
        crate::input::LEFT => LEFT,
        crate::input::RIGHT => RIGHT,
        crate::input::FN => MENU,
        crate::input::BLOW => BLOW,
        _ => 0,
    }
}

pub fn keys_from_bits(bits: u64) -> Vec<u16> {
    let mut keys = Vec::new();
    let pairs = [
        (A, crate::input::A),
        (B, crate::input::B),
        (X, crate::input::X),
        (Y, crate::input::Y),
        (L, crate::input::L1),
        (R, crate::input::R1),
        (ZL, crate::input::L2),
        (ZR, crate::input::R2),
        (PLUS, crate::input::START),
        (MINUS, crate::input::SELECT),
        (UP, crate::input::UP),
        (DOWN, crate::input::DOWN),
        (LEFT, crate::input::LEFT),
        (RIGHT, crate::input::RIGHT),
        (MENU, crate::input::FN),
        (BLOW, crate::input::BLOW),
    ];
    for (bit, key) in pairs {
        if bits & bit != 0 {
            keys.push(key);
        }
    }
    keys
}

#[cfg(test)]
mod tests {
    use super::*;

    fn layout() -> Map {
        let mut map = Map::default();
        map.set_screen(1600.0, 900.0);
        map.set_picture(0.3, 0.2, 0.4, 0.6);
        map.set_layout(vec![
            Control { kind: BUTTON, buttons: A, stick: 0, x: 0.90, y: 0.50, r: 0.06 },
            Control { kind: BUTTON, buttons: B, stick: 0, x: 0.84, y: 0.62, r: 0.06 },
            Control { kind: STICK, buttons: 0, stick: 0, x: 0.12, y: 0.55, r: 0.12 },
            Control { kind: DPAD, buttons: PAD, stick: 0, x: 0.12, y: 0.80, r: 0.10 },
        ]);
        map
    }

    #[test]
    fn a_finger_on_a_holds_a_and_a_miss_on_the_picture_is_stylus() {
        let mut map = layout();
        map.down(1, 0.90, 0.50);
        assert_eq!(map.buttons() & A, A);
        map.up(1);
        assert_eq!(map.buttons(), 0);
        map.down(2, 0.50, 0.50);
        let stylus = map.stylus();
        assert_eq!(stylus.len(), 1);
        assert!((stylus[0].1 - 0.5).abs() < 0.02);
    }

    #[test]
    fn a_stick_keeps_its_finger_and_full_tilt_is_inside_the_radius() {
        let mut map = layout();
        map.down(1, 0.12, 0.55);
        map.moved(1, 0.12 - 0.20, 0.55);
        assert!(map.sx[0] < -0.9, "{}", map.sx[0]);
        map.up(1);
        assert_eq!(map.sx[0], 0.0);
    }

    #[test]
    fn a_mapped_button_presses_every_key_in_its_chord() {
        let mut map = layout();
        map.controls[0].buttons = A | B;
        map.down(1, 0.90, 0.50);
        assert_eq!(map.buttons() & (A | B), A | B);
    }

    #[test]
    fn a_lone_button_does_not_reach_past_its_radius_and_a_pair_can() {
        let mut map = Map::default();
        map.set_screen(1600.0, 900.0);
        map.set_picture(0.0, 0.0, 1.0, 1.0);
        let r = 0.05;
        let gap = 2.0 * r / (1600.0 / 900.0);
        map.set_layout(vec![
            Control { kind: BUTTON, buttons: A, stick: 0, x: 0.50, y: 0.50, r },
            Control { kind: BUTTON, buttons: B, stick: 0, x: 0.50 + gap, y: 0.50, r },
            Control { kind: BUTTON, buttons: ZL, stick: 0, x: 0.20, y: 0.20, r },
        ]);
        // 1.3 radii above A, alone: nothing
        map.down(1, 0.50, 0.50 - 1.3 * r);
        assert_eq!(map.buttons(), 0);
        map.up(1);
        // midway between A and B presses both at the default pair share
        map.down(2, 0.50 + gap * 0.5, 0.50);
        assert_eq!(map.buttons(), A | B);
    }

    #[test]
    fn the_dpad_slides_and_a_second_finger_on_a_stick_is_dropped() {
        let mut map = layout();
        let dpad = map.controls[3];
        map.down(1, dpad.x + dpad.r * 0.7 / (1600.0 / 900.0), dpad.y + dpad.r * 0.7);
        assert_eq!(map.buttons(), RIGHT | DOWN);
        map.moved(1, dpad.x, dpad.y - dpad.r * 0.8);
        assert_eq!(map.buttons(), UP);
        map.up(1);
        map.down(2, 0.12, 0.55);
        map.down(3, 0.12, 0.55);
        assert!(map.stick_held(0));
        map.moved(3, 0.90, 0.50);
        assert_eq!(map.buttons() & A, 0);
        map.up(3);
        assert!(map.stick_held(0));
    }
}

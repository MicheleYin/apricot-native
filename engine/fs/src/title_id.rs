//! Title-id helpers for base games, updates, and DLC.

/// High word of a cartridge / eShop application title id.
pub const TID_HIGH_APPLICATION: u32 = 0x0004_0000;
/// High word of a title update (patch) title id.
pub const TID_HIGH_UPDATE: u32 = 0x0004_000E;
/// High word of a downloadable-content title id.
pub const TID_HIGH_DLC: u32 = 0x0004_008C;

pub fn high(title_id: u64) -> u32 {
    (title_id >> 32) as u32
}

pub fn low(title_id: u64) -> u32 {
    title_id as u32
}

pub fn is_update(title_id: u64) -> bool {
    high(title_id) == TID_HIGH_UPDATE
}

pub fn is_dlc(title_id: u64) -> bool {
    high(title_id) == TID_HIGH_DLC
}

pub fn is_application(title_id: u64) -> bool {
    high(title_id) == TID_HIGH_APPLICATION
}

/// Update title id for a base application (`00040000…` → `0004000E…`).
pub fn update_id(base_title_id: u64) -> u64 {
    (u64::from(TID_HIGH_UPDATE) << 32) | u64::from(low(base_title_id))
}

/// Base application title id implied by an update (`0004000E…` → `00040000…`).
pub fn base_id(update_title_id: u64) -> u64 {
    (u64::from(TID_HIGH_APPLICATION) << 32) | u64::from(low(update_title_id))
}

/// True when the update’s low word matches the base title.
pub fn update_matches_base(update_title_id: u64, base_title_id: u64) -> bool {
    is_update(update_title_id) && low(update_title_id) == low(base_title_id)
}

/// True when DLC title id belongs to the base title.
pub fn dlc_matches_base(dlc_title_id: u64, base_title_id: u64) -> bool {
    is_dlc(dlc_title_id) && low(dlc_title_id) == low(base_title_id)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn update_and_base_round_trip() {
        let base = 0x0004_0000_0016_4800;
        let update = update_id(base);
        assert_eq!(update, 0x0004_000E_0016_4800);
        assert!(is_update(update));
        assert!(!is_update(base));
        assert_eq!(base_id(update), base);
        assert!(update_matches_base(update, base));
        assert!(!update_matches_base(update, base + 1));
    }
}

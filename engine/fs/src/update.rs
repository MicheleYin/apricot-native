//! Title updates (`0004000E…`), loaded beside a base game and baked into
//! the pack at build time. See `docs/title-updates.md`.

use std::path::{Path, PathBuf};

use crate::cia::Cia;
use crate::exefs::{self, ExeFs};
use crate::lz77;
use crate::ncch::{ExHeader, NcchHeader};
use crate::ncsd::Ncsd;
use crate::romfs::RomFs;
use crate::title_id;
use crate::{FsError, RomImage};

/// A loaded title update NCCH (from a decrypted update CIA or bare CXI).
pub struct TitleUpdate {
    image: RomImage,
    ncch_offset: u64,
    pub ncch: NcchHeader,
    pub exheader: Option<ExHeader>,
    exefs: Option<ExeFs>,
    exefs_offset: u64,
    pub romfs: Option<RomFs>,
}

impl TitleUpdate {
    /// Load an update dump and check it pairs with `base_program_id`.
    pub fn load(path: impl AsRef<Path>, base_program_id: u64) -> Result<TitleUpdate, FsError> {
        let path = path.as_ref();
        let image = RomImage::open(path)?;
        let data = image.data();

        // Bake may store a decrypted update as a CIA, a bare NCCH, or the
        // NCSD shell decrypt::decrypt builds from a CIA.
        let ncch_offset = if Ncsd::detect(data) {
            Ncsd::parse(data)?.executable_partition()?.offset
        } else if Cia::detect(data) {
            let cia = Cia::parse_update(data)?;
            if !title_id::update_matches_base(cia.title_id, base_program_id) {
                return Err(FsError::UpdateMismatch {
                    update: cia.title_id,
                    base: base_program_id,
                });
            }
            cia.executable.ok_or(FsError::NoExecutablePartition)?.0
        } else if NcchHeader::detect(data) {
            0
        } else {
            return Err(FsError::UnknownFormat);
        };

        let ncch_data = &data[ncch_offset as usize..];
        let ncch = NcchHeader::parse(ncch_data)?;
        if !title_id::is_update(ncch.program_id) {
            return Err(FsError::NotAGame("a game NCCH (expected an update)"));
        }
        if !title_id::update_matches_base(ncch.program_id, base_program_id) {
            return Err(FsError::UpdateMismatch {
                update: ncch.program_id,
                base: base_program_id,
            });
        }
        if !ncch.is_decrypted() && ncch.crypto_method() != 0 {
            return Err(FsError::Encrypted(ncch.crypto_method()));
        }

        let has_exefs = ncch.exefs_size != 0;
        let has_romfs = ncch.has_romfs();
        if !has_exefs && !has_romfs {
            return Err(FsError::BadCia("update has neither ExeFS nor RomFS"));
        }

        let need = ncch_offset
            + ncch.content_size.min(if has_romfs {
                ncch.romfs_offset + ncch.romfs_size
            } else {
                ncch.exefs_offset + ncch.exefs_size
            });
        if (data.len() as u64) < need {
            return Err(FsError::CutShort {
                have: data.len() as u64 >> 20,
                need: need.div_ceil(1 << 20),
            });
        }

        let exheader = if ncch.exheader_size > 0 || has_exefs {
            let end = NcchHeader::SIZE + ExHeader::HASHED_SIZE;
            let raw = ncch_data.get(NcchHeader::SIZE..end).ok_or(FsError::CutShort {
                have: data.len() as u64 >> 20,
                need: (ncch_offset + end as u64).div_ceil(1 << 20),
            })?;
            let header = ExHeader::parse(raw)?;
            // ACI usually holds the base application id; some dumps repeat the
            // update id. Accept either, never refuse a matching update.
            if header.program_id != 0
                && header.program_id != base_program_id
                && !title_id::update_matches_base(header.program_id, base_program_id)
            {
                return Err(FsError::UpdateMismatch {
                    update: header.program_id,
                    base: base_program_id,
                });
            }
            Some(header)
        } else {
            None
        };

        let (exefs, exefs_offset) = if has_exefs {
            let exefs_offset = ncch_offset + ncch.exefs_offset;
            let exefs = ExeFs::parse(&data[exefs_offset as usize..])?;
            (Some(exefs), exefs_offset)
        } else {
            (None, 0)
        };

        // Match bake-time Title::load: RomFS parse failure must not drop a
        // usable .code overlay (that left update-built title.so vs base map).
        let romfs = if has_romfs {
            match RomFs::parse(data, ncch_offset + ncch.romfs_offset) {
                Ok(romfs) => Some(romfs),
                Err(error) => {
                    log::warn!(
                        "update RomFS unreadable (keeping code overlay): {error}"
                    );
                    None
                }
            }
        } else {
            None
        };
        if !has_exefs && romfs.is_none() {
            return Err(FsError::BadCia("update has neither ExeFS nor readable RomFS"));
        }

        Ok(TitleUpdate {
            image,
            ncch_offset,
            ncch,
            exheader,
            exefs,
            exefs_offset,
            romfs,
        })
    }

    pub fn path(&self) -> &Path {
        self.image.path()
    }

    pub fn image(&self) -> &RomImage {
        &self.image
    }

    pub fn ncch_offset(&self) -> u64 {
        self.ncch_offset
    }

    pub fn update_title_id(&self) -> u64 {
        self.ncch.program_id
    }

    pub fn version(&self) -> u16 {
        self.ncch.version
    }

    pub fn has_code(&self) -> bool {
        self.exefs_file(".code").is_some()
    }

    pub fn has_romfs(&self) -> bool {
        self.romfs.is_some()
    }

    pub fn exefs_file(&self, name: &str) -> Option<&[u8]> {
        let exefs = self.exefs.as_ref()?;
        let entry = exefs.find(name)?;
        let start = (self.exefs_offset + exefs::HEADER_SIZE + entry.offset) as usize;
        let end = start.checked_add(entry.size as usize)?;
        self.image.data().get(start..end)
    }

    /// Decompressed `.code` when this update replaces the executable.
    pub fn code(&self) -> Result<Vec<u8>, FsError> {
        let raw = self.exefs_file(".code").ok_or(FsError::NoCode)?;
        let compress = self.exheader.as_ref().is_some_and(|h| h.compress_code);
        if compress {
            lz77::decompress(raw)
        } else {
            Ok(raw.to_vec())
        }
    }

    /// Host path of `update.cia` beside a pack’s `game.3ds`, when present.
    pub fn pack_path(game_rom: impl AsRef<Path>) -> PathBuf {
        game_rom
            .as_ref()
            .parent()
            .unwrap_or_else(|| Path::new("."))
            .join("update.cia")
    }

    /// Load `update.cia` next to `game_rom` when that file exists.
    pub fn load_beside_pack(
        game_rom: impl AsRef<Path>,
        base_program_id: u64,
    ) -> Result<Option<TitleUpdate>, FsError> {
        let path = Self::pack_path(game_rom);
        if !path.is_file() {
            return Ok(None);
        }
        Ok(Some(Self::load(&path, base_program_id)?))
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::cia::tests_support;

    #[test]
    fn refuses_game_cia_as_update() {
        let data = tests_support::cia(0x0004_0000_0016_4800, 0, 0xC0);
        let dir = tempfile_dir();
        let path = dir.join("game.cia");
        std::fs::write(&path, &data).unwrap();
        match TitleUpdate::load(&path, 0x0004_0000_0016_4800) {
            Err(FsError::NotAGame(_)) => {}
            Err(error) => panic!("expected NotAGame, got {error:?}"),
            Ok(_) => panic!("expected NotAGame"),
        }
    }

    #[test]
    fn refuses_mismatched_update_id() {
        let data = tests_support::cia(0x0004_000E_0016_4800, 0, 0xC0);
        let dir = tempfile_dir();
        let path = dir.join("update.cia");
        std::fs::write(&path, &data).unwrap();
        match TitleUpdate::load(&path, 0x0004_0000_00AA_BBCC) {
            Err(FsError::UpdateMismatch { .. }) => {}
            Err(error) => panic!("expected UpdateMismatch, got {error:?}"),
            Ok(_) => panic!("expected UpdateMismatch"),
        }
    }

    #[test]
    fn update_id_in_aci_still_matches_base() {
        // Exheader ACI may carry 0004000E…; that must not look like a foreign title.
        assert!(title_id::update_matches_base(
            0x0004_000E_0016_4800,
            0x0004_0000_0016_4800
        ));
        assert!(!title_id::update_matches_base(
            0x0004_000E_0016_4800,
            0x0004_0000_00AA_BBCC
        ));
    }

    #[test]
    fn load_beside_pack_missing_is_none() {
        let dir = tempfile_dir();
        let game = dir.join("game.3ds");
        std::fs::write(&game, b"rom").unwrap();
        assert!(TitleUpdate::load_beside_pack(&game, 0x0004_0000_0016_4800)
            .unwrap()
            .is_none());
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn load_beside_pack_rejects_unreadable_update() {
        // Play must fail closed when update.cia is present but not a real update
        // (avoids mapping base .code under an update-built title.so).
        let dir = tempfile_dir();
        let game = dir.join("game.3ds");
        std::fs::write(&game, b"rom").unwrap();
        std::fs::write(dir.join("update.cia"), b"not-a-cia").unwrap();
        assert!(TitleUpdate::load_beside_pack(&game, 0x0004_0000_0016_4800).is_err());
        let _ = std::fs::remove_dir_all(&dir);
    }

    fn tempfile_dir() -> PathBuf {
        use std::sync::atomic::{AtomicU64, Ordering};
        static NEXT: AtomicU64 = AtomicU64::new(0);
        let dir = std::env::temp_dir().join(format!(
            "zakuro-update-test-{}-{}",
            std::process::id(),
            NEXT.fetch_add(1, Ordering::Relaxed)
        ));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        dir
    }
}

//! Downloadable content (`0004008C…`) carried by one CIA per title.

use std::path::{Path, PathBuf};

use crate::cia::{Cia, CiaContent};
use crate::ncch::NcchHeader;
use crate::romfs::RomFs;
use crate::{FsError, RomImage};

pub struct Dlc {
    image: RomImage,
    pub title_id: u64,
    pub version: u16,
    pub contents: Vec<CiaContent>,
}

impl Dlc {
    pub fn load(path: impl AsRef<Path>) -> Result<Dlc, FsError> {
        let image = RomImage::open(path)?;
        if !Cia::detect(image.data()) {
            return Err(FsError::BadCia("downloadable content must be a CIA"));
        }
        let cia = Cia::parse_dlc(image.data())?;
        for content in &cia.contents {
            if let Some(offset) = content.offset {
                if offset
                    .checked_add(content.size)
                    .is_none_or(|end| end > image.len() as u64)
                {
                    return Err(FsError::CutShort {
                        have: image.len() as u64 >> 20,
                        need: offset.saturating_add(content.size).div_ceil(1 << 20),
                    });
                }
            }
        }
        Ok(Dlc {
            image,
            title_id: cia.title_id,
            version: cia.version,
            contents: cia.contents,
        })
    }

    pub fn image(&self) -> &RomImage {
        &self.image
    }

    /// The RomFS window for a content index, if the CIA includes a readable NCCH.
    pub fn romfs(&self, index: u16) -> Option<(u64, u64)> {
        let content = self
            .contents
            .iter()
            .find(|content| content.index == index)?;
        let offset = content.offset?;
        let data = self.image.data();
        let ncch = NcchHeader::parse(data.get(offset as usize..)?).ok()?;
        if !ncch.has_romfs() || (!ncch.is_decrypted() && ncch.crypto_method() != 0) {
            return None;
        }
        if ncch
            .romfs_offset
            .checked_add(ncch.romfs_size)
            .is_none_or(|end| end > content.size)
        {
            return None;
        }
        let end = offset
            .checked_add(ncch.romfs_offset)?
            .checked_add(ncch.romfs_size)?;
        if end > data.len() as u64 {
            return None;
        }
        let romfs = RomFs::parse(data, offset + ncch.romfs_offset).ok()?;
        Some((romfs.base, end.saturating_sub(romfs.base)))
    }

    /// Loads every baked DLC CIA under `dlc/` beside the pack's `game.3ds`.
    pub fn load_beside_pack(
        game_rom: impl AsRef<Path>,
        base_program_id: u64,
    ) -> Result<Vec<Dlc>, FsError> {
        let directory = game_rom
            .as_ref()
            .parent()
            .unwrap_or_else(|| Path::new("."))
            .join("dlc");
        if !directory.is_dir() {
            return Ok(Vec::new());
        }

        let entries = std::fs::read_dir(&directory)?.collect::<Result<Vec<_>, _>>()?;
        let mut paths: Vec<PathBuf> = entries
            .into_iter()
            .map(|entry| entry.path())
            .filter(|path| {
                path.is_file()
                    && path
                        .extension()
                        .is_some_and(|ext| ext.eq_ignore_ascii_case("cia"))
            })
            .collect();
        paths.sort();

        let mut dlc = Vec::with_capacity(paths.len());
        for path in paths {
            let addon = Dlc::load(&path)?;
            if crate::title_id::low(addon.title_id) != crate::title_id::low(base_program_id) {
                return Err(FsError::DlcMismatch {
                    dlc: addon.title_id,
                    base: base_program_id,
                });
            }
            dlc.push(addon);
        }
        Ok(dlc)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn loads_dlc_metadata_and_checks_pack_title_id() {
        let directory = temp_dir();
        let game = directory.join("game.3ds");
        std::fs::write(&game, b"game").unwrap();
        let dlc_dir = directory.join("dlc");
        std::fs::create_dir(&dlc_dir).unwrap();
        let dlc_id = 0x0004_008C_0016_4800;
        std::fs::write(dlc_dir.join("0004008C00164800.cia"), cia(dlc_id, 7)).unwrap();

        let loaded = Dlc::load_beside_pack(&game, 0x0004_0000_0016_4800).unwrap();
        assert_eq!(loaded.len(), 1);
        assert_eq!(loaded[0].title_id, dlc_id);
        assert_eq!(loaded[0].version, 7);
        assert_eq!(loaded[0].contents[0].index, 0);
        assert!(loaded[0].contents[0].offset.is_some());
        assert!(loaded[0].romfs(0).is_some());

        assert!(matches!(
            Dlc::load_beside_pack(&game, 0x0004_0000_00AA_BBCC),
            Err(FsError::DlcMismatch { .. })
        ));
        std::fs::remove_dir_all(directory).unwrap();
    }

    fn cia(title_id: u64, version: u16) -> Vec<u8> {
        const HEADER_SIZE: usize = 0x2020;
        const CONTENT_RECORDS: usize = 0xC4 + 64 * 0x24;
        const RECORD_SIZE: usize = 0x30;
        let certificates = 0xA00usize;
        let ticket = 0x350usize;
        let content_size = 0x400usize;
        let tmd_size = 0x140 + CONTENT_RECORDS + RECORD_SIZE;
        let tmd_at = 0x2040 + certificates + 0x380;
        let content_at = (tmd_at + tmd_size).next_multiple_of(0x40);
        let mut data = vec![0; content_at + content_size];
        put_u32le(&mut data, 0, HEADER_SIZE as u32);
        put_u32le(&mut data, 0x08, certificates as u32);
        put_u32le(&mut data, 0x0C, ticket as u32);
        put_u32le(&mut data, 0x10, tmd_size as u32);
        data[0x20] = 0x80;
        put_u32be(&mut data, tmd_at, 0x0001_0004);
        let body = tmd_at + 0x140;
        put_u64be(&mut data, body + 0x4C, title_id);
        put_u16be(&mut data, body + 0x9C, version);
        put_u16be(&mut data, body + 0x9E, 1);
        let record = body + CONTENT_RECORDS;
        put_u32be(&mut data, record, 0x1234);
        put_u16be(&mut data, record + 4, 0);
        put_u64be(&mut data, record + 8, content_size as u64);
        data[content_at + 0x100..content_at + 0x104].copy_from_slice(b"NCCH");
        put_u32le(&mut data, content_at + 0x104, 2);
        put_u64le(&mut data, content_at + 0x118, title_id);
        data[content_at + 0x18F] = 4;
        put_u32le(&mut data, content_at + 0x1B0, 1);
        put_u32le(&mut data, content_at + 0x1B4, 1);
        let ivfc = content_at + 0x200;
        data[ivfc..ivfc + 4].copy_from_slice(b"IVFC");
        put_u32le(&mut data, ivfc + 4, 0x0001_0000);
        let level3 = crate::romfs_build::build(&[]);
        data[ivfc + 0x60..ivfc + 0x60 + level3.len()].copy_from_slice(&level3);
        data
    }

    fn put_u16be(data: &mut [u8], at: usize, value: u16) {
        data[at..at + 2].copy_from_slice(&value.to_be_bytes());
    }

    fn put_u32be(data: &mut [u8], at: usize, value: u32) {
        data[at..at + 4].copy_from_slice(&value.to_be_bytes());
    }

    fn put_u32le(data: &mut [u8], at: usize, value: u32) {
        data[at..at + 4].copy_from_slice(&value.to_le_bytes());
    }

    fn put_u64be(data: &mut [u8], at: usize, value: u64) {
        data[at..at + 8].copy_from_slice(&value.to_be_bytes());
    }

    fn put_u64le(data: &mut [u8], at: usize, value: u64) {
        data[at..at + 8].copy_from_slice(&value.to_le_bytes());
    }

    fn temp_dir() -> PathBuf {
        use std::sync::atomic::{AtomicU64, Ordering};
        static NEXT: AtomicU64 = AtomicU64::new(0);
        let directory = std::env::temp_dir().join(format!(
            "apricot-dlc-test-{}-{}",
            std::process::id(),
            NEXT.fetch_add(1, Ordering::Relaxed)
        ));
        std::fs::create_dir_all(&directory).unwrap();
        directory
    }
}

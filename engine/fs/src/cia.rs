//! CIA (.cia) installable archives, the way titles come from the eShop. a
//! header, a certificate chain, a ticket, the title's metadata (TMD) and the
//! contents, each section starting on a 64-byte boundary. the content with
//! index 0 is the executable NCCH, the same as a cartridge's first partition.

use crate::reader::Reader;
use crate::FsError;

/// the header's size, which is also its first field.
const HEADER_SIZE: u32 = 0x2020;
const ALIGN: u64 = 0x40;
/// where the TMD's content records start past its signature, after the
/// header and the 64 content info records.
const CONTENT_RECORDS: usize = 0xC4 + 64 * 0x24;
const CONTENT_RECORD_SIZE: usize = 0x30;
/// a content's type flag for being encrypted with the title key.
const CONTENT_ENCRYPTED: u16 = 0x0001;

#[derive(Debug, Clone)]
pub struct Cia {
    pub title_id: u64,
    pub version: u16,
    pub contents: Vec<CiaContent>,
    /// Byte offset and size of the executable content, absent for DLC.
    pub executable: Option<(u64, u64)>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct CiaContent {
    pub index: u16,
    pub id: u32,
    pub flags: u16,
    pub size: u64,
    /// Byte offset of present content in the CIA.
    pub offset: Option<u64>,
}

impl CiaContent {
    pub fn encrypted(&self) -> bool {
        self.flags & CONTENT_ENCRYPTED != 0
    }
}

impl Cia {
    /// returns true if data starts with a CIA header.
    pub fn detect(data: &[u8]) -> bool {
        data.len() >= HEADER_SIZE as usize && data[..4] == HEADER_SIZE.to_le_bytes()
    }

    /// the title id and version of any CIA, an update's or DLC's too.
    /// reads the TMD only, so a header-sized prefix is enough.
    pub fn title(data: &[u8]) -> Result<(u64, u16), FsError> {
        let r = Reader::new(data);
        let align = |n: u64| {
            n.checked_add(ALIGN - 1)
                .map(|value| value & !(ALIGN - 1))
                .ok_or(FsError::BadCia("content offset overflows"))
        };
        let certificates = r.u32(0x08)? as u64;
        let ticket = r.u32(0x0C)? as u64;
        let tmd_offset = align(align(align(HEADER_SIZE as u64)? + certificates)? + ticket)?;
        let tmd = r.at(tmd_offset as usize)?;
        let signature = match tmd.u32_be(0)? & 0xFFFF {
            0x0000 | 0x0003 => 4 + 0x200 + 0x3C,
            0x0001 | 0x0004 => 4 + 0x100 + 0x3C,
            0x0002 | 0x0005 => 4 + 0x3C + 0x40,
            _ => return Err(FsError::BadCia("unknown TMD signature type")),
        };
        let tmd = tmd.at(signature)?;
        Ok((tmd.u64_be(0x4C)?, tmd.u16_be(0x9C)?))
    }

    /// Parse a base-game CIA. Updates and DLC are refused.
    pub fn parse(data: &[u8]) -> Result<Cia, FsError> {
        Self::parse_filtered(data, CiaKind::Game)
    }

    /// Parse a title-update CIA (`0004000E…`). Base games and DLC are refused.
    pub fn parse_update(data: &[u8]) -> Result<Cia, FsError> {
        Self::parse_filtered(data, CiaKind::Update)
    }

    /// Parse a downloadable-content CIA (`0004008C…`).
    pub fn parse_dlc(data: &[u8]) -> Result<Cia, FsError> {
        Self::parse_filtered(data, CiaKind::Dlc)
    }

    fn parse_filtered(data: &[u8], want: CiaKind) -> Result<Cia, FsError> {
        let r = Reader::new(data);
        let align = |n: u64| {
            n.checked_add(ALIGN - 1)
                .map(|value| value & !(ALIGN - 1))
                .ok_or(FsError::BadCia("content offset overflows"))
        };
        let certificates = r.u32(0x08)? as u64;
        let ticket = r.u32(0x0C)? as u64;
        let tmd_size = r.u32(0x10)? as u64;
        let tmd_offset = align(align(align(HEADER_SIZE as u64)? + certificates)? + ticket)?;
        let contents_offset = align(tmd_offset + tmd_size)?;

        let tmd = r.at(tmd_offset as usize)?;
        // the signature's size goes by its type, padded to 64 bytes
        let signature = match tmd.u32_be(0)? & 0xFFFF {
            0x0000 | 0x0003 => 4 + 0x200 + 0x3C,
            0x0001 | 0x0004 => 4 + 0x100 + 0x3C,
            0x0002 | 0x0005 => 4 + 0x3C + 0x40,
            _ => return Err(FsError::BadCia("unknown TMD signature type")),
        };
        let tmd = tmd.at(signature)?;
        let title_id = tmd.u64_be(0x4C)?;
        let high = crate::title_id::high(title_id);
        match want {
            CiaKind::Game if crate::title_id::is_update(title_id) => {
                return Err(FsError::NotAGame("an update"));
            }
            CiaKind::Game if crate::title_id::is_dlc(title_id) => {
                return Err(FsError::NotAGame("downloadable content"));
            }
            CiaKind::Update if high != crate::title_id::TID_HIGH_UPDATE => {
                return Err(FsError::NotAGame("a game (expected an update)"));
            }
            CiaKind::Dlc if high != crate::title_id::TID_HIGH_DLC => {
                return Err(FsError::NotAGame("a game (expected downloadable content)"));
            }
            _ => {}
        }

        let version = tmd.u16_be(0x9C)?;
        // the contents follow in the order of their records, those the
        // header's index bitmap says are in the file
        let present = |index: u16| {
            let byte = r.u8(0x20 + index as usize / 8).unwrap_or(0);
            byte & (0x80 >> (index % 8)) != 0
        };
        let mut offset = contents_offset;
        let mut contents = Vec::new();
        let mut executable = None;
        for i in 0..tmd.u16_be(0x9E)? as usize {
            let record = tmd.at(CONTENT_RECORDS + i * CONTENT_RECORD_SIZE)?;
            let index = record.u16_be(0x04)?;
            let size = record.u64_be(0x08)?;
            let flags = record.u16_be(0x06)?;
            let here = present(index).then_some(offset);
            if here.is_some() {
                if want == CiaKind::Dlc && flags & CONTENT_ENCRYPTED != 0 {
                    return Err(FsError::EncryptedCia);
                }
                if index == 0 && want != CiaKind::Dlc {
                    if flags & CONTENT_ENCRYPTED != 0 {
                        return Err(FsError::EncryptedCia);
                    }
                    executable = Some((offset, size));
                }
                offset = align(
                    offset
                        .checked_add(size)
                        .ok_or(FsError::BadCia("content size overflows"))?,
                )?;
            }
            contents.push(CiaContent {
                index,
                id: record.u32_be(0x00)?,
                flags,
                size,
                offset: here,
            });
        }
        if want != CiaKind::Dlc && executable.is_none() {
            return Err(FsError::NoExecutablePartition);
        }
        Ok(Cia {
            title_id,
            version,
            contents,
            executable,
        })
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
enum CiaKind {
    Game,
    Update,
    Dlc,
}

#[cfg(test)]
pub mod tests_support {
    /// a CIA of two contents, the executable and a manual, with sections of
    /// sizes that need aligning.
    pub fn cia(title_id: u64, content_type: u16, present: u8) -> Vec<u8> {
        use super::*;
        let (certificates, ticket) = (0xA00u32, 0x350u32);
        let tmd_size = 0x140 + CONTENT_RECORDS + 2 * CONTENT_RECORD_SIZE;
        let mut data = vec![0u8; 0x2020];
        data[..4].copy_from_slice(&HEADER_SIZE.to_le_bytes());
        data[0x08..0x0C].copy_from_slice(&certificates.to_le_bytes());
        data[0x0C..0x10].copy_from_slice(&ticket.to_le_bytes());
        data[0x10..0x14].copy_from_slice(&(tmd_size as u32).to_le_bytes());
        data[0x20] = present;

        let tmd_offset = 0x2040 + 0xA00 + 0x380;
        data.resize(tmd_offset + tmd_size, 0);
        let tmd = &mut data[tmd_offset..];
        tmd[..4].copy_from_slice(&0x0001_0004u32.to_be_bytes());
        let header = &mut tmd[0x140..];
        header[0x4C..0x54].copy_from_slice(&title_id.to_be_bytes());
        header[0x9E..0xA0].copy_from_slice(&2u16.to_be_bytes());
        for (i, (index, size)) in [(0u16, 0x600u64), (1, 0x200)].into_iter().enumerate() {
            let record = &mut header[CONTENT_RECORDS + i * CONTENT_RECORD_SIZE..];
            record[0x04..0x06].copy_from_slice(&index.to_be_bytes());
            record[0x06..0x08].copy_from_slice(&if index == 0 { content_type } else { 0 }.to_be_bytes());
            record[0x08..0x10].copy_from_slice(&size.to_be_bytes());
        }
        data
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use tests_support::cia;

    #[test]
    fn the_executable_is_the_first_content() {
        let data = cia(0x0004_0000_0016_4800, 0, 0xC0);
        assert!(Cia::detect(&data));
        let parsed = Cia::parse(&data).unwrap();
        assert_eq!(parsed.title_id, 0x0004_0000_0016_4800);
        let tmd_end = 0x2040 + 0xA00 + 0x380 + 0x140 + CONTENT_RECORDS + 2 * CONTENT_RECORD_SIZE;
        assert_eq!(parsed.executable, Some(((tmd_end as u64).next_multiple_of(0x40), 0x600)));
    }

    #[test]
    fn encrypted_updates_and_missing_games_are_refused() {
        assert!(matches!(Cia::parse(&cia(0x0004_0000_0016_4800, 1, 0xC0)), Err(FsError::EncryptedCia)));
        assert!(matches!(Cia::parse(&cia(0x0004_000E_0016_4800, 0, 0xC0)), Err(FsError::NotAGame(_))));
        assert!(matches!(Cia::parse(&cia(0x0004_0000_0016_4800, 0, 0x40)), Err(FsError::NoExecutablePartition)));
    }

    #[test]
    fn parse_update_accepts_update_cias_only() {
        let update = Cia::parse_update(&cia(0x0004_000E_0016_4800, 0, 0xC0)).unwrap();
        assert_eq!(update.title_id, 0x0004_000E_0016_4800);
        assert_eq!(update.executable.map(|(_, size)| size), Some(0x600));
        assert!(matches!(
            Cia::parse_update(&cia(0x0004_0000_0016_4800, 0, 0xC0)),
            Err(FsError::NotAGame(_))
        ));
    }

    #[test]
    fn parse_dlc_accepts_add_on_titles_without_an_executable() {
        let dlc = Cia::parse_dlc(&cia(0x0004_008C_0016_4800, 0, 0x80)).unwrap();
        assert_eq!(dlc.title_id, 0x0004_008C_0016_4800);
        assert_eq!(dlc.version, 0);
        assert_eq!(dlc.executable, None);
        assert_eq!(dlc.contents.iter().map(|content| content.index).collect::<Vec<_>>(), [0, 1]);
        let content_offset = (0x2040u64
            + 0xA00
            + 0x380
            + 0x140
            + CONTENT_RECORDS as u64
            + (2 * CONTENT_RECORD_SIZE) as u64)
            .next_multiple_of(0x40);
        assert_eq!(dlc.contents[0].offset, Some(content_offset));
        assert_eq!(dlc.contents[1].offset, None);
    }

    #[test]
    fn parse_dlc_refuses_wrong_title_kind_and_encrypted_contents() {
        assert!(matches!(
            Cia::parse_dlc(&cia(0x0004_000E_0016_4800, 0, 0xC0)),
            Err(FsError::NotAGame(_))
        ));
        assert!(matches!(
            Cia::parse_dlc(&cia(0x0004_008C_0016_4800, 1, 0xC0)),
            Err(FsError::EncryptedCia)
        ));
    }
}

use std::io::{Cursor, Read, Seek, SeekFrom};
use std::path::{Path, PathBuf};

const MAX_BYTES: usize = 32 * 1024 * 1024;
const MAX_TABLE: u32 = 1024 * 1024;
const MAX_FILES: usize = 100;

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct UserFontFace {
    pub path: String,
    pub weight: u32,
    pub variable: bool,
}

#[derive(Debug, Clone, PartialEq, uniffi::Record)]
pub struct UserFont {
    pub name: String,
    pub faces: Vec<UserFontFace>,
}

#[derive(Debug, Clone, PartialEq)]
struct Info {
    name: String,
    weight: u32,
    variable: bool,
    italic: bool,
}

fn u16_at(b: &[u8], at: usize) -> Option<u16> {
    Some(u16::from_be_bytes(b.get(at..at + 2)?.try_into().ok()?))
}

fn u32_at(b: &[u8], at: usize) -> Option<u32> {
    Some(u32::from_be_bytes(b.get(at..at + 4)?.try_into().ok()?))
}

fn family(table: &[u8]) -> Option<String> {
    let count = u16_at(table, 2)? as usize;
    let base = u16_at(table, 4)? as usize;
    let mut best: Option<(u8, String)> = None;
    for i in 0..count {
        let r = 6 + i * 12;
        let Some(length) = u16_at(table, r + 8) else { break };
        let (platform, lang, id) = (u16_at(table, r)?, u16_at(table, r + 4)?, u16_at(table, r + 6)?);
        if id != 1 && id != 16 {
            continue;
        }
        let start = base + u16_at(table, r + 10)? as usize;
        let Some(raw) = table.get(start..start + length as usize) else { continue };
        let text = if platform == 1 {
            if !raw.is_ascii() {
                continue;
            }
            String::from_utf8_lossy(raw).into_owned()
        } else {
            String::from_utf16_lossy(&raw.chunks_exact(2).map(|c| u16::from_be_bytes([c[0], c[1]])).collect::<Vec<_>>())
        };
        let text: String = text.chars().filter(|c| !c.is_control()).take(60).collect::<String>().trim().to_string();
        if text.is_empty() {
            continue;
        }
        let score = if id == 16 { 4 } else { 0 } + if platform == 3 && lang == 0x409 { 2 } else { u8::from(platform != 1) };
        if best.as_ref().is_none_or(|(s, _)| score > *s) {
            best = Some((score, text));
        }
    }
    best.map(|(_, t)| t)
}

fn inspect<R: Read + Seek>(r: &mut R) -> Option<Info> {
    let size = r.seek(SeekFrom::End(0)).ok()?;
    r.seek(SeekFrom::Start(0)).ok()?;
    let mut head = [0u8; 12];
    r.read_exact(&mut head).ok()?;
    if !matches!(&head[..4], [0, 1, 0, 0] | b"OTTO" | b"true") {
        return None;
    }
    let count = u16_at(&head, 4)? as usize;
    let mut dir = vec![0u8; count * 16];
    r.read_exact(&mut dir).ok()?;
    let mut tables = std::collections::HashMap::new();
    for t in dir.chunks_exact(16) {
        let (offset, length) = (u32_at(t, 8)?, u32_at(t, 12)?);
        if offset as u64 + length as u64 > size {
            return None;
        }
        tables.insert([t[0], t[1], t[2], t[3]], (offset, length));
    }
    let outlines = [b"glyf", b"CFF ", b"CFF2", b"CBDT", b"sbix"].iter().any(|t| tables.contains_key(*t));
    if !outlines || [b"cmap", b"head", b"hhea", b"hmtx", b"maxp"].iter().any(|t| !tables.contains_key(*t)) {
        return None;
    }
    let mut read = |tag: &[u8; 4]| -> Option<Vec<u8>> {
        let (offset, length) = *tables.get(tag)?;
        if length > MAX_TABLE {
            return None;
        }
        let mut b = vec![0u8; length as usize];
        r.seek(SeekFrom::Start(offset as u64)).ok()?;
        r.read_exact(&mut b).ok()?;
        Some(b)
    };
    let name = read(b"name").and_then(|t| family(&t)).unwrap_or_else(|| "Font".into());
    let os2 = read(b"OS/2").unwrap_or_default();
    let weight = u16_at(&os2, 4).filter(|w| (1..=1000).contains(w)).unwrap_or(400) as u32;
    let italic = u16_at(&os2, 62).is_some_and(|f| f & 1 == 1);
    let variable = read(b"fvar").is_some_and(|t| {
        let (Some(at), Some(axes), Some(step)) = (u16_at(&t, 4), u16_at(&t, 8), u16_at(&t, 10)) else { return false };
        (0..axes as usize).any(|i| {
            let p = at as usize + i * step as usize;
            t.get(p..p + 4) == Some(b"wght")
        })
    });
    Some(Info { name, weight, variable, italic })
}

fn files(dir: &str) -> Vec<(PathBuf, Info)> {
    let Ok(entries) = std::fs::read_dir(dir) else { return Vec::new() };
    let mut out: Vec<_> = entries
        .flatten()
        .map(|e| e.path())
        .filter(|p| p.extension().is_some_and(|e| e == "ttf"))
        .filter_map(|p| {
            let info = inspect(&mut std::fs::File::open(&p).ok()?)?;
            Some((p, info))
        })
        .collect();
    out.sort_by(|a, b| a.0.cmp(&b.0));
    out
}

#[uniffi::export]
pub fn user_fonts(dir: String) -> Vec<UserFont> {
    let mut groups: Vec<(String, Vec<(PathBuf, Info)>)> = Vec::new();
    for (path, info) in files(&dir) {
        match groups.iter_mut().find(|g| g.0 == info.name) {
            Some(g) => g.1.push((path, info)),
            None => groups.push((info.name.clone(), vec![(path, info)])),
        }
    }
    groups.sort_by_key(|g| g.0.to_lowercase());
    groups
        .into_iter()
        .map(|(name, mut faces)| {
            if faces.iter().any(|f| !f.1.italic) {
                faces.retain(|f| !f.1.italic);
            }
            if faces.iter().any(|f| f.1.variable) {
                faces.retain(|f| f.1.variable);
                faces.truncate(1);
            }
            faces.sort_by_key(|f| f.1.weight);
            let faces = faces
                .into_iter()
                .map(|(p, i)| UserFontFace { path: p.to_string_lossy().into_owned(), weight: i.weight, variable: i.variable })
                .collect();
            UserFont { name, faces }
        })
        .collect()
}

#[uniffi::export]
pub fn user_font_add(dir: String, data: Vec<u8>) -> Option<String> {
    if data.len() > MAX_BYTES {
        return None;
    }
    let info = inspect(&mut Cursor::new(&data))?;
    let existing = files(&dir);
    let old = existing.iter().find(|(_, i)| *i == info).map(|(p, _)| p.clone());
    if old.is_none() && existing.len() >= MAX_FILES {
        return None;
    }
    std::fs::create_dir_all(&dir).ok()?;
    let path = Path::new(&dir).join(format!("{}.ttf", uuid::Uuid::new_v4()));
    let tmp = path.with_extension("part");
    let saved = std::fs::write(&tmp, &data).and_then(|_| std::fs::rename(&tmp, &path));
    if saved.is_err() {
        let _ = std::fs::remove_file(&tmp);
        return None;
    }
    if let Some(old) = old {
        let _ = std::fs::remove_file(old);
    }
    Some(info.name)
}

#[uniffi::export]
pub fn user_font_remove(dir: String, name: String) {
    for (path, info) in files(&dir) {
        if info.name == name {
            let _ = std::fs::remove_file(path);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn font(name: &str, weight: u16, italic: bool, variable: bool) -> Vec<u8> {
        let text: Vec<u8> = name.encode_utf16().flat_map(|c| c.to_be_bytes()).collect();
        let mut names = Vec::new();
        for v in [0u16, 1, 18, 3, 1, 0x409, 16, text.len() as u16, 0] {
            names.extend(v.to_be_bytes());
        }
        names.extend(&text);
        let mut os2 = vec![0u8; 78];
        os2[4..6].copy_from_slice(&weight.to_be_bytes());
        os2[63] = u8::from(italic);
        let mut tables: Vec<(&[u8; 4], Vec<u8>)> =
            vec![(b"OS/2", os2), (b"cmap", vec![0; 4]), (b"glyf", vec![0; 4]), (b"head", vec![0; 4]), (b"hhea", vec![0; 4]), (b"hmtx", vec![0; 4]), (b"maxp", vec![0; 4]), (b"name", names)];
        if variable {
            let mut t = Vec::new();
            for v in [1u16, 0, 16, 2, 1, 20, 0, 0] {
                t.extend(v.to_be_bytes());
            }
            t.extend(b"wght");
            t.extend([0; 16]);
            tables.push((b"fvar", t));
        }
        let mut out = vec![0, 1, 0, 0];
        out.extend((tables.len() as u16).to_be_bytes());
        out.extend([0; 6]);
        let mut at = 12 + tables.len() * 16;
        for (tag, t) in &tables {
            out.extend(*tag);
            out.extend([0; 4]);
            out.extend((at as u32).to_be_bytes());
            out.extend((t.len() as u32).to_be_bytes());
            at += t.len();
        }
        for (_, t) in &tables {
            out.extend(t);
        }
        out
    }

    fn dir() -> String {
        std::env::temp_dir().join(format!("mono-fonts-{}", uuid::Uuid::new_v4())).to_string_lossy().into_owned()
    }

    #[test]
    fn groups_faces_by_family() {
        let d = dir();
        assert_eq!(user_font_add(d.clone(), font("Zed", 700, false, false)).as_deref(), Some("Zed"));
        user_font_add(d.clone(), font("Zed", 400, false, false)).unwrap();
        user_font_add(d.clone(), font("Zed", 400, false, false)).unwrap();
        user_font_add(d.clone(), font("Zed", 400, true, false)).unwrap();
        user_font_add(d.clone(), font("Ärial", 400, false, true)).unwrap();
        let list = user_fonts(d.clone());
        assert_eq!(list.iter().map(|f| f.name.as_str()).collect::<Vec<_>>(), ["Zed", "Ärial"]);
        assert_eq!(list[0].faces.iter().map(|f| f.weight).collect::<Vec<_>>(), [400, 700]);
        assert!(list[1].faces[0].variable && !list[0].faces[0].variable);
        assert_eq!(files(&d).len(), 4);
        user_font_remove(d.clone(), "Zed".into());
        assert_eq!(user_fonts(d.clone()).len(), 1);
        assert_eq!(files(&d).len(), 1);
        let _ = std::fs::remove_dir_all(d);
    }

    #[test]
    fn rejects_broken_files() {
        let d = dir();
        let good = font("Zed", 400, false, false);
        for bad in [b"wOF2aaaaaaaaaaaaaaaa".to_vec(), b"ttcf".to_vec(), Vec::new(), good[..good.len() - 1].to_vec(), good[..40].to_vec()] {
            assert_eq!(user_font_add(d.clone(), bad), None);
        }
        for i in 0..good.len() {
            let mut b = good.clone();
            b[i] = 0xff;
            let _ = inspect(&mut Cursor::new(b));
        }
        assert!(user_fonts(d).is_empty());
    }

    #[test]
    #[ignore]
    fn reads_real_fonts() {
        for p in std::env::var("FONTS").unwrap().split(':') {
            println!("{p} {:?}", std::fs::File::open(p).ok().and_then(|mut f| inspect(&mut f)));
        }
    }
}

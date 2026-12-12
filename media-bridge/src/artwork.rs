//! Copertine: normalizzazione in PNG 256×256, hash e colore dominante.

use image::imageops::FilterType;
use image::{DynamicImage, ImageFormat, RgbaImage};
use std::collections::hash_map::DefaultHasher;
use std::hash::{Hash, Hasher};
use std::io::Cursor;

pub const SIZE: u32 = 256;

pub struct Artwork {
    pub hash: String,
    pub png: Vec<u8>,
    /// Colore dominante "#RRGGBB".
    pub dominant: String,
}

/// Decodifica l'immagine (PNG/JPEG/BMP), la ritaglia al centro in quadrato e la porta a 256×256.
pub fn process(bytes: &[u8]) -> Option<Artwork> {
    let img = image::load_from_memory(bytes).ok()?;
    let square = crop_square(img);
    let resized = square.resize_exact(SIZE, SIZE, FilterType::Triangle).to_rgba8();
    let dominant = dominant_color(&resized);
    let mut png = Vec::new();
    DynamicImage::ImageRgba8(resized).write_to(&mut Cursor::new(&mut png), ImageFormat::Png).ok()?;
    Some(Artwork { hash: hash_bytes(&png), png, dominant })
}

fn crop_square(img: DynamicImage) -> DynamicImage {
    let (w, h) = (img.width(), img.height());
    if w == h {
        return img;
    }
    let side = w.min(h);
    img.crop_imm((w - side) / 2, (h - side) / 2, side, side)
}

/// Hash esadecimale a 64 bit, sufficiente a riconoscere una copertina già inviata.
pub fn hash_bytes(bytes: &[u8]) -> String {
    let mut h = DefaultHasher::new();
    bytes.hash(&mut h);
    format!("{:016x}", h.finish())
}

/// Media dei pixel pesata per saturazione: i colori vivi contano più dei grigi.
/// Se l'immagine è quasi tutta grigia, restituisce la media semplice.
pub fn dominant_color(img: &RgbaImage) -> String {
    let (mut r, mut g, mut b, mut wsum) = (0f64, 0f64, 0f64, 0f64);
    let (mut pr, mut pg, mut pb, mut n) = (0f64, 0f64, 0f64, 0f64);
    for p in img.pixels() {
        if p[3] < 128 {
            continue;
        }
        let (fr, fg, fb) = (p[0] as f64, p[1] as f64, p[2] as f64);
        let max = fr.max(fg).max(fb);
        let min = fr.min(fg).min(fb);
        let sat = if max <= 0.0 { 0.0 } else { (max - min) / max };
        // scarta quasi-nero e quasi-bianco, che non danno colore
        let w = if max < 30.0 || min > 235.0 { 0.0 } else { sat * sat };
        r += fr * w;
        g += fg * w;
        b += fb * w;
        wsum += w;
        pr += fr;
        pg += fg;
        pb += fb;
        n += 1.0;
    }
    let (r, g, b) = if wsum > n * 0.02 && wsum > 0.0 {
        (r / wsum, g / wsum, b / wsum)
    } else if n > 0.0 {
        (pr / n, pg / n, pb / n)
    } else {
        (128.0, 128.0, 128.0)
    };
    format!("#{:02X}{:02X}{:02X}", r.round() as u8, g.round() as u8, b.round() as u8)
}

#[cfg(test)]
mod tests {
    use super::*;
    use image::Rgba;

    #[test]
    fn dominant_prefers_saturated_pixels() {
        let mut img = RgbaImage::from_pixel(10, 10, Rgba([128, 128, 128, 255]));
        for x in 0..10 {
            for y in 0..3 {
                img.put_pixel(x, y, Rgba([220, 40, 40, 255]));
            }
        }
        assert_eq!(dominant_color(&img), "#DC2828");
    }

    #[test]
    fn grey_image_uses_plain_average() {
        let img = RgbaImage::from_pixel(4, 4, Rgba([100, 100, 100, 255]));
        assert_eq!(dominant_color(&img), "#646464");
    }

    #[test]
    fn process_makes_square_256_png() {
        let src = RgbaImage::from_pixel(300, 200, Rgba([10, 200, 90, 255]));
        let mut bytes = Vec::new();
        DynamicImage::ImageRgba8(src).write_to(&mut Cursor::new(&mut bytes), ImageFormat::Png).unwrap();
        let art = process(&bytes).expect("copertina valida");
        let out = image::load_from_memory(&art.png).unwrap();
        assert_eq!((out.width(), out.height()), (SIZE, SIZE));
        assert_eq!(art.hash.len(), 16);
        assert_eq!(art.dominant, "#0AC85A");
        assert!(process(b"non un'immagine").is_none());
    }
}

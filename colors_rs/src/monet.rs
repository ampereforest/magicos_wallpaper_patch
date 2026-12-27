//! Wallpaper seed extraction, 10 wallpaper-derived Monet palettes + Monochrome (#11),
//! and THEME_CUSTOMIZATION_OVERLAY_PACKAGES JSON builder.

use crate::hct::{argb_to_hct, hct_to_argb, hue_distance, sanitize_degrees, TonalPalette};

pub const PALETTE_COUNT: usize = 11;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ThemeStyle {
    TonalSpot,
    Vibrant,
    Expressive,
    Rainbow,
    FruitSalad,
    Monochromatic,
}

impl ThemeStyle {
    pub fn as_str(self) -> &'static str {
        match self {
            ThemeStyle::TonalSpot => "TONAL_SPOT",
            ThemeStyle::Vibrant => "VIBRANT",
            ThemeStyle::Expressive => "EXPRESSIVE",
            ThemeStyle::Rainbow => "RAINBOW",
            ThemeStyle::FruitSalad => "FRUIT_SALAD",
            ThemeStyle::Monochromatic => "MONOCHROMATIC",
        }
    }

    /// Unknown styles fall back to Tonal Spot, as in `ThemeOverlayController`.
    pub fn parse(name: &str) -> Self {
        [
            ThemeStyle::Vibrant,
            ThemeStyle::Expressive,
            ThemeStyle::Rainbow,
            ThemeStyle::FruitSalad,
            ThemeStyle::Monochromatic,
        ]
        .into_iter()
        .find(|style| style.as_str() == name)
        .unwrap_or(ThemeStyle::TonalSpot)
    }
}

/// Fruit Salad puts its primary colour this many degrees below the seed.
const FRUIT_SHIFT: f64 = 50.0;

/// `DynamicScheme.getRotatedHue` of the shipped libmonet.
fn rotate_hue(hue: f64, breakpoints: &[f64], rotations: &[f64]) -> f64 {
    let h = sanitize_degrees(hue);
    breakpoints
        .windows(2)
        .zip(rotations)
        .find(|(range, _)| h >= range[0] && h < range[1])
        .map_or(h, |(_, rotation)| sanitize_degrees(h + rotation))
}

pub struct PaletteSpec {
    pub seed_argb: u32,
    pub style: ThemeStyle,
    pub source: &'static str,
    // 4 swatch colors for AOSP multi-tone swatch rendering:
    // [0]=top_half (primary), [1]=bottom_left (secondary), [2]=bottom_right (tertiary), [3]=ring_accent
    pub swatch: [u32; 4],
    // Preview tokens for Light mode: [primary, primary_container, on_primary_container, secondary_container, tertiary_container, surface, surface_container, outline,
    // then mark and plate of the themed icons on Home]
    pub light: [u32; 10],
    // Preview tokens for Dark mode: same slots.
    pub dark: [u32; 10],
}

struct CorePalettes {
    a1: TonalPalette,
    a2: TonalPalette,
    a3: TonalPalette,
    n1: TonalPalette,
    n2: TonalPalette,
}

impl CorePalettes {
    fn new(tones: [(f64, f64); 5]) -> Self {
        let [a1, a2, a3, n1, n2] = tones.map(|(hue, chroma)| TonalPalette::new(sanitize_degrees(hue), chroma));
        CorePalettes { a1, a2, a3, n1, n2 }
    }
}

/// Same hues and chromas as `ColorScheme` in the shipped SystemUI: SPEC_2026 there inherits the
/// 2025 palettes for Spritz, Tonal Spot, Vibrant and Expressive and the 2021 ones for the rest.
fn core_palettes(seed_argb: u32, style: ThemeStyle, dark: bool) -> CorePalettes {
    let h = argb_to_hct(seed_argb).hue;
    let pick = |night: f64, day: f64| if dark { night } else { day };
    CorePalettes::new(match style {
        ThemeStyle::TonalSpot => {
            let a3 = rotate_hue(h, &[0.0, 20.0, 71.0, 161.0, 333.0, 360.0], &[-40.0, 48.0, -32.0, 40.0, -32.0]);
            [(h, pick(26.0, 32.0)), (h, 16.0), (a3, 28.0), (h, 5.0), (h, 8.5)]
        }
        ThemeStyle::Vibrant => {
            let near = rotate_hue(h, &[0.0, 38.0, 105.0, 140.0, 333.0, 360.0], &[-14.0, 10.0, -14.0, 10.0, -14.0]);
            let a3 = rotate_hue(
                h,
                &[0.0, 38.0, 71.0, 105.0, 140.0, 161.0, 253.0, 333.0, 360.0],
                &[-72.0, 35.0, 24.0, -24.0, 62.0, 50.0, 62.0, -72.0],
            );
            [(h, 74.0), (near, 56.0), (a3, 56.0), (near, 28.0), (near, 36.12)]
        }
        ThemeStyle::Expressive => {
            const RANGES: [f64; 9] = [0.0, 105.0, 140.0, 204.0, 253.0, 278.0, 300.0, 333.0, 360.0];
            let a2 = rotate_hue(h, &RANGES, &[-160.0, 155.0, -100.0, 96.0, -96.0, -156.0, -165.0, -160.0]);
            let a3 = rotate_hue(h, &RANGES, &[-165.0, 160.0, -105.0, 101.0, -101.0, -160.0, -170.0, -165.0]);
            let n = rotate_hue(h, &[0.0, 71.0, 124.0, 253.0, 278.0, 300.0, 360.0], &[10.0, 0.0, 10.0, 0.0, 10.0, 0.0]);
            let yellow = (105.0..125.0).contains(&n);
            let soft = if dark { if yellow { 6.0 } else { 14.0 } } else { 18.0 };
            let variant = soft * if yellow { 1.6 } else { 2.3 };
            [(h, pick(36.0, 48.0)), (a2, pick(16.0, 24.0)), (a3, 48.0), (n, soft), (n, variant)]
        }
        ThemeStyle::Rainbow => [(h, 48.0), (h, 16.0), (h + 60.0, 24.0), (h, 0.0), (h, 0.0)],
        ThemeStyle::FruitSalad => {
            [(h - FRUIT_SHIFT, 48.0), (h - FRUIT_SHIFT, 36.0), (h, 36.0), (h, 10.0), (h, 16.0)]
        }
        ThemeStyle::Monochromatic => [(0.0, 0.0); 5],
    })
}

/// `system_accent1_200` in light mode.
#[cfg(test)]
pub fn accent1_200(seed_argb: u32, style: ThemeStyle) -> u32 {
    core_palettes(seed_argb, style, false).a1.tone(80.0)
}

pub fn make_palette_spec(seed_argb: u32, style: ThemeStyle, source: &'static str) -> PaletteSpec {
    let CorePalettes { a1, a2, a3, n1, n2 } = core_palettes(seed_argb, style, false);
    let night = core_palettes(seed_argb, style, true);
    let is_mono = style == ThemeStyle::Monochromatic;
    let swatch = if is_mono {
        [0xFF2E2E2E, 0xFF9A9A9A, 0xFFDADADA, 0xFF444444]
    } else {
        [a1.tone(60.0), a2.tone(78.0), a3.tone(74.0), a1.tone(45.0)]
    };
    let light = if is_mono {
        [
            0xFF222222, // primary
            0xFFE2E2E2, // primary_container
            0xFF141414, // on_primary_container
            0xFFEAEAEA, // secondary_container
            0xFFD6D6D6, // tertiary_container
            0xFFF9F9F9, // surface
            0xFFF0F0F0, // surface_container
            0xFFC8C8C8, // outline
            0xFF474747, // icon mark
            0xFFE2E2E2, // icon plate
        ]
    } else {
        [
            a1.tone(40.0),
            a1.tone(90.0),
            a1.tone(10.0),
            a2.tone(90.0),
            a3.tone(90.0),
            n1.tone(98.0),
            n1.tone(94.0),
            n2.tone(80.0),
            a1.tone(30.0),
            a1.tone(90.0),
        ]
    };
    let dark = if is_mono {
        [
            0xFFE6E6E6, // primary
            0xFF3A3A3A, // primary_container
            0xFFF2F2F2, // on_primary_container
            0xFF2E2E2E, // secondary_container
            0xFF464646, // tertiary_container
            0xFF121212, // surface
            0xFF1E1E1E, // surface_container
            0xFF545454, // outline
            0xFFC6C6C6, // icon mark
            0xFF303030, // icon plate
        ]
    } else {
        [
            night.a1.tone(80.0),
            night.a1.tone(30.0),
            night.a1.tone(90.0),
            night.a2.tone(30.0),
            night.a3.tone(30.0),
            night.n1.tone(10.0),
            night.n1.tone(17.0),
            night.n2.tone(35.0),
            night.a1.tone(80.0),
            night.a2.tone(20.0),
        ]
    };

    PaletteSpec {
        seed_argb: seed_argb | 0xFF00_0000,
        style,
        source,
        swatch,
        light,
        dark,
    }
}

/// A wallpaper colour and how many pixels have it.
pub type Weighted = (u32, f64);

const DEFAULT_SEED: u32 = 0xFF1B_6EF3;

/// The seed SystemUI itself takes from the wallpaper (`ColorScheme.getSeedColors`, first entry).
pub fn system_seed(colors: &[Weighted]) -> u32 {
    let total: f64 = colors.iter().map(|c| c.1).sum();
    if total <= 0.0 {
        return DEFAULT_SEED;
    }
    let mut share = [0.0_f64; 360];
    for &(argb, count) in colors {
        let hct = argb_to_hct(argb);
        if hct.chroma > 5.0 {
            share[hct.hue.round() as usize % 360] += count / total;
        }
    }
    let score = |argb: u32| {
        let hct = argb_to_hct(argb);
        let hue = hct.hue.round() as usize;
        let near: f64 = (345..=375).map(|offset| share[(hue + offset) % 360]).sum();
        let weight = if hct.chroma < 48.0 { 0.1 } else { 0.3 };
        (hct.chroma >= 5.0 && near > 0.01).then_some(near * 70.0 + (hct.chroma - 48.0) * weight)
    };
    colors
        .iter()
        .filter_map(|&(argb, _)| score(argb).map(|value| (value, argb)))
        .max_by(|a, b| a.0.total_cmp(&b.0))
        .map_or(DEFAULT_SEED, |(_, argb)| argb)
}

/// Extract up to 4 distinct dominant wallpaper seed ARGB colors using Material Color Utilities
/// hue-histogram population + chroma scoring.
pub fn extract_wallpaper_seeds(colors: &[Weighted]) -> [u32; 4] {
    if colors.is_empty() {
        return [0xFF4285F4, 0xFF34A853, 0xFFFBBC04, 0xFFEA4335];
    }

    // 360-bin hue histogram + representative highest-chroma-weighted color per hue bin.
    let mut hue_pop = [0.0_f64; 360];
    let mut bin_sum_c = [0.0_f64; 360];
    let mut bin_sum_t = [0.0_f64; 360];
    let mut bin_weight = [0.0_f64; 360];
    let mut total_chromatic = 0.0_f64;

    for &(px, count) in colors {
        let hct = argb_to_hct(px);
        if hct.chroma < 5.0 || hct.tone < 5.0 || hct.tone > 95.0 {
            continue;
        }
        let bin = (hct.hue.floor() as usize) % 360;
        let w = count * (1.0 + (hct.chroma / 48.0).min(1.5));
        hue_pop[bin] += count;
        bin_sum_c[bin] += hct.chroma * w;
        bin_sum_t[bin] += hct.tone * w;
        bin_weight[bin] += w;
        total_chromatic += count;
    }

    if total_chromatic <= 0.0 {
        // Pure monochrome/grayscale wallpaper fallback: subtle cool-slate / warm-stone harmonics.
        return [0xFF607D8B, 0xFF78909C, 0xFF8D6E63, 0xFF5C6BC0];
    }

    // Smooth excited-hue proportion over +/- 15 degrees (Material Color Utilities Score algorithm).
    let mut scores: Vec<(f64, usize)> = Vec::with_capacity(360);
    for h in 0..360 {
        if bin_weight[h] <= 0.0 {
            continue;
        }
        let mut excited = 0.0;
        for delta in -15_isize..=15 {
            let idx = (h as isize + delta).rem_euclid(360) as usize;
            excited += hue_pop[idx];
        }
        let prop = excited / total_chromatic;
        let avg_c = bin_sum_c[h] / bin_weight[h];
        if avg_c < 10.0 {
            continue;
        }
        let prop_score = prop * 100.0 * 0.70;
        let chroma_weight = if avg_c < 48.0 { 0.1 } else { 0.3 };
        let chroma_score = (avg_c - 48.0) * chroma_weight;
        scores.push((prop_score + chroma_score, h));
    }

    scores.sort_by(|a, b| b.0.total_cmp(&a.0));

    let mut chosen_hues: Vec<f64> = Vec::with_capacity(4);
    let mut chosen_seeds: Vec<u32> = Vec::with_capacity(4);

    for min_sep in [35.0_f64, 22.0, 15.0] {
        for &(_, bin) in &scores {
            if chosen_seeds.len() >= 4 {
                break;
            }
            let h = bin as f64 + 0.5;
            if chosen_hues.iter().all(|&existing| hue_distance(existing, h) >= min_sep) {
                let avg_c = (bin_sum_c[bin] / bin_weight[bin]).clamp(28.0, 72.0);
                let avg_t = (bin_sum_t[bin] / bin_weight[bin]).clamp(42.0, 62.0);
                chosen_hues.push(h);
                chosen_seeds.push(hct_to_argb(h, avg_c, avg_t));
            }
        }
        if chosen_seeds.len() >= 4 {
            break;
        }
    }

    if chosen_seeds.is_empty() {
        return [0xFF4285F4, 0xFF34A853, 0xFFFBBC04, 0xFFEA4335];
    }

    // If the wallpaper has fewer than 4 distinct hues, derive harmonious wallpaper-anchored seeds.
    let base_hct = argb_to_hct(chosen_seeds[0]);
    let offsets = [30.0_f64, -30.0, 60.0, 180.0, 120.0];
    let mut off_idx = 0;
    while chosen_seeds.len() < 4 {
        let h = sanitize_degrees(base_hct.hue + offsets[off_idx % offsets.len()]);
        off_idx += 1;
        if chosen_hues.iter().all(|&existing| hue_distance(existing, h) >= 18.0) {
            chosen_hues.push(h);
            chosen_seeds.push(hct_to_argb(h, base_hct.chroma.clamp(32.0, 60.0), 50.0));
        }
    }

    [chosen_seeds[0], chosen_seeds[1], chosen_seeds[2], chosen_seeds[3]]
}

/// Smallest hue distance between two of the ten coloured palettes, so that each tap is a visible change.
pub const MIN_HUE_STEP: f64 = 26.0;

/// Generate all 11 Material You palettes: 10 wallpaper-derived (#1..#10) + Monochrome (#11).
///
/// #1 is Android's own wallpaper colour and keeps following the wallpaper. SystemUI drops any other
/// `home_wallpaper` seed at the next wallpaper colour event, so the rest are stored as `preset`.
pub fn generate_11_palettes(colors: &[Weighted]) -> [PaletteSpec; PALETTE_COUNT] {
    const STYLES: [ThemeStyle; 9] = [
        ThemeStyle::Vibrant,
        ThemeStyle::Expressive,
        ThemeStyle::Rainbow,
        ThemeStyle::TonalSpot,
        ThemeStyle::Vibrant,
        ThemeStyle::Expressive,
        ThemeStyle::FruitSalad,
        ThemeStyle::Rainbow,
        ThemeStyle::Vibrant,
    ];
    let first = system_seed(colors);
    let base = argb_to_hct(first);
    let mut hues = vec![base.hue];
    // The wallpaper's other colours come first, then neighbours of its main colour, near to far.
    let wallpaper = extract_wallpaper_seeds(colors).map(|seed| argb_to_hct(seed).hue);
    let neighbours = (1..=180).flat_map(|step| [base.hue + step as f64, base.hue - step as f64]);
    for hue in wallpaper.into_iter().chain(neighbours).map(sanitize_degrees) {
        let room = hues.iter().all(|&used| hue_distance(used, hue) >= MIN_HUE_STEP);
        if room && gaps_fit(&hues, hue, STYLES.len() - hues.len()) {
            hues.push(hue);
        }
        if hues.len() > STYLES.len() {
            break;
        }
    }
    let mut out = vec![make_palette_spec(first, ThemeStyle::TonalSpot, "home_wallpaper")];
    for (&hue, style) in hues[1..].iter().zip(STYLES) {
        let shift = if style == ThemeStyle::FruitSalad { FRUIT_SHIFT } else { 0.0 };
        let seed = hct_to_argb(sanitize_degrees(hue + shift), base.chroma.clamp(40.0, 60.0), 50.0);
        out.push(make_palette_spec(seed, style, "preset"));
    }
    out.push(make_palette_spec(0xFF80_8080, ThemeStyle::Monochromatic, "preset"));
    out.try_into().ok().expect("11 palettes")
}

/// Whether `needed` more hues still fit on the circle once `hue` joins `hues`.
fn gaps_fit(hues: &[f64], hue: f64, needed: usize) -> bool {
    let mut all: Vec<f64> = hues.iter().copied().chain([hue]).collect();
    all.sort_by(f64::total_cmp);
    let room: usize = (0..all.len())
        .map(|i| {
            let next = all.get(i + 1).copied().unwrap_or(all[0] + 360.0);
            (((next - all[i]) / MIN_HUE_STEP).floor() as usize).saturating_sub(1)
        })
        .sum();
    room >= needed
}

/// Build Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES JSON payload.
/// Preserves unrelated top-level string keys from `existing_json` (such as icon/font keys).
pub fn build_overlay_json(
    existing_json: &str,
    seed_argb: u32,
    style: &str,
    source: &str,
    timestamp_ms: i64,
) -> String {
    let hex = format!("{:06X}", seed_argb & 0x00FF_FFFF);
    let mut kept: Vec<(String, String)> = Vec::new();
    let trimmed = existing_json.trim();
    if trimmed.starts_with('{') && trimmed.ends_with('}') {
        for (k, v) in parse_flat_json_object(&trimmed[1..trimmed.len() - 1]) {
            if matches!(
                k.as_str(),
                "android.theme.customization.system_palette"
                    | "android.theme.customization.accent_color"
                    | "android.theme.customization.theme_style"
                    | "android.theme.customization.color_source"
                    | "android.theme.customization.color_both"
                    | "_applied_timestamp"
            ) {
                continue;
            }
            kept.push((k, v));
        }
    }

    let mut out = String::with_capacity(320);
    out.push('{');
    let mut first = true;
    for (k, v) in kept {
        if !first {
            out.push(',');
        }
        first = false;
        push_json_string(&mut out, &k);
        out.push(':');
        out.push_str(&v);
    }
    let entries = [
        ("android.theme.customization.system_palette", format!("\"{}\"", hex)),
        ("android.theme.customization.accent_color", format!("\"{}\"", hex)),
        ("android.theme.customization.theme_style", format!("\"{}\"", style)),
        ("android.theme.customization.color_source", format!("\"{}\"", source)),
        ("android.theme.customization.color_both", "\"1\"".to_string()),
        ("_applied_timestamp", timestamp_ms.to_string()),
    ];
    for (k, v) in entries {
        if !first {
            out.push(',');
        }
        first = false;
        push_json_string(&mut out, k);
        out.push(':');
        out.push_str(&v);
    }
    out.push('}');
    out
}

fn push_json_string(out: &mut String, s: &str) {
    out.push('"');
    for ch in s.chars() {
        match ch {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c => out.push(c),
        }
    }
    out.push('"');
}

/// Minimal flat JSON object parser that preserves raw value slices for unrelated keys.
fn parse_flat_json_object(body: &str) -> Vec<(String, String)> {
    let bytes = body.as_bytes();
    let len = bytes.len();
    let mut idx = 0;
    let mut pairs = Vec::new();
    while idx < len {
        while idx < len && (bytes[idx].is_ascii_whitespace() || bytes[idx] == b',') {
            idx += 1;
        }
        if idx >= len || bytes[idx] != b'"' {
            break;
        }
        let (key, next_idx) = match parse_json_str(body, idx) {
            Some(v) => v,
            None => break,
        };
        idx = next_idx;
        while idx < len && bytes[idx].is_ascii_whitespace() {
            idx += 1;
        }
        if idx >= len || bytes[idx] != b':' {
            break;
        }
        idx += 1;
        while idx < len && bytes[idx].is_ascii_whitespace() {
            idx += 1;
        }
        let val_start = idx;
        if idx >= len {
            break;
        }
        if bytes[idx] == b'"' {
            let (_, end_idx) = match parse_json_str(body, idx) {
                Some(v) => v,
                None => break,
            };
            idx = end_idx;
        } else if bytes[idx] == b'{' || bytes[idx] == b'[' {
            let mut depth = 0i32;
            let mut in_str = false;
            let mut esc = false;
            while idx < len {
                let c = bytes[idx];
                if in_str {
                    if esc {
                        esc = false;
                    } else if c == b'\\' {
                        esc = true;
                    } else if c == b'"' {
                        in_str = false;
                    }
                } else if c == b'"' {
                    in_str = true;
                } else if c == b'{' || c == b'[' {
                    depth += 1;
                } else if c == b'}' || c == b']' {
                    depth -= 1;
                    if depth == 0 {
                        idx += 1;
                        break;
                    }
                }
                idx += 1;
            }
        } else {
            while idx < len && bytes[idx] != b',' && !bytes[idx].is_ascii_whitespace() {
                idx += 1;
            }
        }
        let raw_val = body[val_start..idx].trim().to_string();
        if !raw_val.is_empty() {
            pairs.push((key, raw_val));
        }
    }
    pairs
}

fn parse_json_str(s: &str, start: usize) -> Option<(String, usize)> {
    let bytes = s.as_bytes();
    if bytes.get(start) != Some(&b'"') {
        return None;
    }
    let mut i = start + 1;
    let mut out = String::new();
    while i < bytes.len() {
        let b = bytes[i];
        if b == b'\\' && i + 1 < bytes.len() {
            let next = bytes[i + 1];
            match next {
                b'"' => out.push('"'),
                b'\\' => out.push('\\'),
                b'n' => out.push('\n'),
                b'r' => out.push('\r'),
                b't' => out.push('\t'),
                other => out.push(other as char),
            }
            i += 2;
        } else if b == b'"' {
            return Some((out, i + 1));
        } else {
            // Copy UTF-8 char safely.
            let ch = s[i..].chars().next()?;
            out.push(ch);
            i += ch.len_utf8();
        }
    }
    None
}

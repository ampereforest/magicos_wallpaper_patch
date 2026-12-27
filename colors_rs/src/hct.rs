//! Material Color Utilities HCT (Hue, Chroma, Tone) & CAM16 color engine.
//!
//! Pure-Rust implementation matching Google's Material Color Utilities (D65 whitepoint,
//! sRGB gamut, CAM16 perceptual model + CIE L* tone), with zero external dependencies.

const WHITE_POINT_D65: [f64; 3] = [95.047, 100.0, 108.883];

// Viewing conditions: sRGB standard (L_A = 200 / pi * yFromLstar(50) / 100, Y_b = yFromLstar(50)).
const VC_AW: f64 = 29.980997194447333;
const VC_NBB: f64 = 1.0169191804458755;
const VC_NCB: f64 = 1.0169191804458755;
const VC_C: f64 = 0.69;
const VC_NC: f64 = 1.0;
const VC_FL: f64 = 0.3884814537800353;
const VC_Z: f64 = 1.909169568483652;
const VC_N: f64 = 0.18418651851244416;
const VC_RGB_D: [f64; 3] = [1.02117770275752, 0.9863077294280124, 0.9339605082802299];

#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Hct {
    pub hue: f64,
    pub chroma: f64,
    pub tone: f64,
}

#[inline]
pub fn sanitize_degrees(deg: f64) -> f64 {
    let mut d = deg % 360.0;
    if d < 0.0 {
        d += 360.0;
    }
    d
}

#[inline]
pub fn hue_distance(a: f64, b: f64) -> f64 {
    180.0 - ((a - b).abs() - 180.0).abs()
}

#[inline]
fn linearized(channel: u8) -> f64 {
    let n = (channel as f64) / 255.0;
    if n <= 0.040449936 {
        (n / 12.92) * 100.0
    } else {
        (((n + 0.055) / 1.055).powf(2.4)) * 100.0
    }
}

#[inline]
fn delinearized(rgb_component: f64) -> u8 {
    let n = rgb_component / 100.0;
    let d = if n <= 0.0031308 {
        n * 12.92
    } else {
        1.055 * n.powf(1.0 / 2.4) - 0.055
    };
    (d * 255.0).round().clamp(0.0, 255.0) as u8
}

#[inline]
pub fn y_from_lstar(lstar: f64) -> f64 {
    let f = (lstar + 16.0) / 116.0;
    let kappa = 24389.0 / 27.0;
    let e = 216.0 / 24389.0;
    let f3 = f * f * f;
    let y = if f3 > e {
        f3
    } else {
        (116.0 * f - 16.0) / kappa
    };
    y * 100.0
}

#[inline]
pub fn lstar_from_y(y: f64) -> f64 {
    let y_n = y / 100.0;
    let e = 216.0 / 24389.0;
    let f = if y_n <= e {
        (24389.0 / 27.0) * y_n / 116.0 + 16.0 / 116.0
    } else {
        y_n.cbrt()
    };
    116.0 * f - 16.0
}

#[inline]
fn argb_to_xyz(argb: u32) -> [f64; 3] {
    let r = linearized(((argb >> 16) & 0xFF) as u8);
    let g = linearized(((argb >> 8) & 0xFF) as u8);
    let b = linearized((argb & 0xFF) as u8);
    [
        0.41233895 * r + 0.35762064 * g + 0.18051042 * b,
        0.2126 * r + 0.7152 * g + 0.0722 * b,
        0.01932141 * r + 0.11916382 * g + 0.95034478 * b,
    ]
}

#[inline]
fn xyz_to_linrgb(xyz: [f64; 3]) -> [f64; 3] {
    let [x, y, z] = xyz;
    [
        3.2413774792388685 * x - 1.5376652402851851 * y - 0.49885366846268053 * z,
        -0.9691452513005321 * x + 1.8758853451067872 * y + 0.04156585616912061 * z,
        0.05562093689691305 * x - 0.20395524564742123 * y + 1.0571799111220335 * z,
    ]
}

#[inline]
fn linrgb_in_gamut(rgb: [f64; 3]) -> bool {
    const EPS: f64 = 1e-4;
    rgb[0] >= -EPS
        && rgb[0] <= 100.0 + EPS
        && rgb[1] >= -EPS
        && rgb[1] <= 100.0 + EPS
        && rgb[2] >= -EPS
        && rgb[2] <= 100.0 + EPS
}

#[inline]
fn linrgb_to_argb(rgb: [f64; 3]) -> u32 {
    let r = delinearized(rgb[0].clamp(0.0, 100.0)) as u32;
    let g = delinearized(rgb[1].clamp(0.0, 100.0)) as u32;
    let b = delinearized(rgb[2].clamp(0.0, 100.0)) as u32;
    0xFF00_0000 | (r << 16) | (g << 8) | b
}

/// Convert ARGB to CAM16 (hue, chroma) + CIE L* tone.
pub fn argb_to_hct(argb: u32) -> Hct {
    let [x, y, z] = argb_to_xyz(argb);
    let tone = lstar_from_y(y);

    let r_t = 0.401288 * x + 0.650173 * y - 0.051461 * z;
    let g_t = -0.250268 * x + 1.204414 * y + 0.045854 * z;
    let b_t = -0.002079 * x + 0.048952 * y + 0.953127 * z;

    let r_d = VC_RGB_D[0] * r_t;
    let g_d = VC_RGB_D[1] * g_t;
    let b_d = VC_RGB_D[2] * b_t;

    let adapt = |v: f64| -> f64 {
        let af = (VC_FL * v.abs() / 100.0).powf(0.42);
        400.0 * v.signum() * af / (af + 27.13)
    };
    let r_a = adapt(r_d);
    let g_a = adapt(g_d);
    let b_a = adapt(b_d);

    let a = (11.0 * r_a - 12.0 * g_a + b_a) / 11.0;
    let b = (r_a + g_a - 2.0 * b_a) / 9.0;
    let u = (20.0 * r_a + 20.0 * g_a + 21.0 * b_a) / 20.0;
    let p2 = (40.0 * r_a + 20.0 * g_a + b_a) / 20.0;

    let hue = sanitize_degrees(b.atan2(a).to_degrees());
    let ac = p2 * VC_NBB;
    let j = 100.0 * (ac / VC_AW).max(0.0).powf(VC_C * VC_Z);

    let hue_prime = if hue < 20.14 { hue + 360.0 } else { hue };
    let e_hue = 0.25 * ((hue_prime.to_radians() + 2.0).cos() + 3.8);
    let p1 = (50000.0 / 13.0) * e_hue * VC_NC * VC_NCB;
    let t = (p1 * a.hypot(b)) / (u + 0.305);
    let alpha = t.powf(0.9) * (1.64 - 0.29_f64.powf(VC_N)).powf(0.73);
    let chroma = alpha * (j / 100.0).sqrt();

    Hct { hue, chroma, tone }
}

/// Exact inverse CAM16 (J, C, h) -> linear sRGB.
fn jch_to_linrgb(j: f64, chroma: f64, hue: f64) -> [f64; 3] {
    let alpha = if chroma == 0.0 || j == 0.0 {
        0.0
    } else {
        chroma / (j / 100.0).sqrt()
    };
    let t = (alpha / (1.64 - 0.29_f64.powf(VC_N)).powf(0.73)).powf(1.0 / 0.9);
    let h_rad = hue.to_radians();
    let e_hue = 0.25 * ((h_rad + 2.0).cos() + 3.8);
    let ac = VC_AW * (j / 100.0).powf(1.0 / (VC_C * VC_Z));
    let p1 = e_hue * (50000.0 / 13.0) * VC_NC * VC_NCB;
    let p2 = ac / VC_NBB;

    let h_sin = h_rad.sin();
    let h_cos = h_rad.cos();
    let gamma = (23.0 * (p2 + 0.305) * t) / (23.0 * p1 + 11.0 * t * h_cos + 108.0 * t * h_sin);
    let a = gamma * h_cos;
    let b = gamma * h_sin;

    let r_a = (460.0 * p2 + 451.0 * a + 288.0 * b) / 1403.0;
    let g_a = (460.0 * p2 - 891.0 * a - 261.0 * b) / 1403.0;
    let b_a = (460.0 * p2 - 220.0 * a - 6300.0 * b) / 1403.0;

    let unadapt = |v: f64| -> f64 {
        let base = (27.13 * v.abs()) / (400.0 - v.abs()).max(1e-9);
        v.signum() * (100.0 / VC_FL) * base.powf(1.0 / 0.42)
    };
    let r_c = unadapt(r_a) / VC_RGB_D[0];
    let g_c = unadapt(g_a) / VC_RGB_D[1];
    let b_c = unadapt(b_a) / VC_RGB_D[2];

    let x = 1.86206786 * r_c - 1.01125463 * g_c + 0.14918677 * b_c;
    let y = 0.38752654 * r_c + 0.62144744 * g_c - 0.00897398 * b_c;
    let z = -0.01584150 * r_c - 0.03412294 * g_c + 1.04996444 * b_c;
    xyz_to_linrgb([x, y, z])
}

/// Find linear sRGB for (hue, chroma, target_y) if inside sRGB gamut.
fn solve_linrgb_for_y(hue: f64, chroma: f64, target_y: f64) -> Option<[f64; 3]> {
    // Binary search J in [0, 100] so Y(J, chroma, hue) == target_y.
    let mut lo = 0.0_f64;
    let mut hi = 100.0_f64;
    let mut best_rgb = [0.0; 3];
    for _ in 0..24 {
        let mid = 0.5 * (lo + hi);
        let rgb = jch_to_linrgb(mid, chroma, hue);
        let y = 0.2126 * rgb[0] + 0.7152 * rgb[1] + 0.0722 * rgb[2];
        best_rgb = rgb;
        if (y - target_y).abs() < 1e-4 {
            break;
        }
        if y < target_y {
            lo = mid;
        } else {
            hi = mid;
        }
    }
    if linrgb_in_gamut(best_rgb) {
        Some(best_rgb)
    } else {
        None
    }
}

/// Convert HCT (hue 0..360, chroma >= 0, tone 0..100) to ARGB, clamping chroma to sRGB gamut.
pub fn hct_to_argb(hue: f64, chroma: f64, tone: f64) -> u32 {
    let t = tone.clamp(0.0, 100.0);
    if t <= 0.0001 {
        return 0xFF00_0000;
    }
    if t >= 99.9999 {
        return 0xFFFF_FFFF;
    }
    let y = y_from_lstar(t);
    if chroma < 0.05 {
        let gray = delinearized(y) as u32;
        return 0xFF00_0000 | (gray << 16) | (gray << 8) | gray;
    }
    let h = sanitize_degrees(hue);
    let c_target = chroma.min(150.0);
    if let Some(rgb) = solve_linrgb_for_y(h, c_target, y) {
        return linrgb_to_argb(rgb);
    }
    // Binary search maximum in-gamut chroma at exact (hue, tone).
    let mut lo = 0.0_f64;
    let mut hi = c_target;
    let mut best = [y, y, y];
    for _ in 0..20 {
        let mid = 0.5 * (lo + hi);
        if let Some(rgb) = solve_linrgb_for_y(h, mid, y) {
            best = rgb;
            lo = mid;
        } else {
            hi = mid;
        }
    }
    linrgb_to_argb(best)
}

#[derive(Clone, Copy, Debug)]
pub struct TonalPalette {
    pub hue: f64,
    pub chroma: f64,
}

impl TonalPalette {
    pub const fn new(hue: f64, chroma: f64) -> Self {
        Self { hue, chroma }
    }

    pub fn tone(&self, t: f64) -> u32 {
        hct_to_argb(self.hue, self.chroma, t)
    }
}

/// Reference D65 check helper (kept for test invariants).
pub fn white_point_y() -> f64 {
    WHITE_POINT_D65[1]
}

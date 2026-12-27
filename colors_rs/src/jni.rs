//! Raw JNI entry points for `com.android.settings.dada.ColorsEngine`.

use std::ffi::{c_char, c_void, CStr, CString};

use crate::monet::{build_overlay_json, generate_11_palettes, make_palette_spec, ThemeStyle, PALETTE_COUNT};

type Env = *mut *const [*const c_void; 233];

const NEW_STRING_UTF: usize = 167;
const GET_STRING_UTF_CHARS: usize = 169;
const RELEASE_STRING_UTF_CHARS: usize = 170;
const GET_ARRAY_LENGTH: usize = 171;
const GET_INT_ARRAY_REGION: usize = 203;

/// # Safety
/// `env` and `jstr` must come from a live JNI call.
unsafe fn read_str(env: Env, jstr: *mut c_void) -> String {
    if jstr.is_null() {
        return String::new();
    }
    let table = &**env;
    let get: extern "system" fn(Env, *mut c_void, *mut u8) -> *const c_char =
        std::mem::transmute(table[GET_STRING_UTF_CHARS]);
    let release: extern "system" fn(Env, *mut c_void, *const c_char) =
        std::mem::transmute(table[RELEASE_STRING_UTF_CHARS]);
    let ptr = get(env, jstr, std::ptr::null_mut());
    if ptr.is_null() {
        return String::new();
    }
    let s = CStr::from_ptr(ptr).to_string_lossy().into_owned();
    release(env, jstr, ptr);
    s
}

/// # Safety
/// `env` must come from a live JNI call.
unsafe fn new_str(env: Env, text: &str) -> *mut c_void {
    let new: extern "system" fn(Env, *const c_char) -> *mut c_void =
        std::mem::transmute((**env)[NEW_STRING_UTF]);
    CString::new(text).map_or(std::ptr::null_mut(), |c| new(env, c.as_ptr()))
}

/// # Safety
/// `env` and `arr` must come from a live JNI call.
unsafe fn read_int_array(env: Env, arr: *mut c_void) -> Vec<u32> {
    if arr.is_null() {
        return Vec::new();
    }
    let table = &**env;
    let len_fn: extern "system" fn(Env, *mut c_void) -> i32 =
        std::mem::transmute(table[GET_ARRAY_LENGTH]);
    let len = len_fn(env, arr);
    if len <= 0 {
        return Vec::new();
    }
    let mut buf = vec![0i32; len as usize];
    let region_fn: extern "system" fn(Env, *mut c_void, i32, i32, *mut i32) =
        std::mem::transmute(table[GET_INT_ARRAY_REGION]);
    region_fn(env, arr, 0, len, buf.as_mut_ptr());
    buf.into_iter().map(|v| v as u32).collect()
}

/// Extract 11 palettes (10 wallpaper-derived + #11 Monochrome) from wallpaper colours and their
/// pixel counts, followed by the palette that is stored now (`current_seed` in `current_style`).
///
/// Format: 12 newline-separated lines, each pipe-separated:
/// `seedHex|style|source|sw0,sw1,sw2,sw3|l0..l7|d0..d7` (colors as 8-char hex).
///
/// # Safety
/// Called by the Java virtual machine via JNI.
#[no_mangle]
pub unsafe extern "system" fn Java_com_android_settings_dada_ColorsEngine_nativeExtractPalettes(
    env: Env,
    _: *mut c_void,
    colors: *mut c_void,
    counts: *mut c_void,
    current_seed: i32,
    current_style: *mut c_void,
) -> *mut c_void {
    let counts = read_int_array(env, counts);
    let weighted: Vec<_> =
        read_int_array(env, colors).into_iter().zip(counts.into_iter().map(f64::from)).collect();
    let current = ThemeStyle::parse(&read_str(env, current_style));
    let mut specs = Vec::from(generate_11_palettes(&weighted));
    specs.push(make_palette_spec(current_seed as u32, current, "current"));
    let mut out = String::with_capacity((PALETTE_COUNT + 1) * 220);
    for (idx, p) in specs.iter().enumerate() {
        if idx > 0 {
            out.push('\n');
        }
        out.push_str(&format!(
            "{:06X}|{}|{}|{:08X},{:08X},{:08X},{:08X}|",
            p.seed_argb & 0x00FF_FFFF,
            p.style.as_str(),
            p.source,
            p.swatch[0],
            p.swatch[1],
            p.swatch[2],
            p.swatch[3],
        ));
        for (i, c) in p.light.iter().enumerate() {
            if i > 0 {
                out.push(',');
            }
            out.push_str(&format!("{:08X}", c));
        }
        out.push('|');
        for (i, c) in p.dark.iter().enumerate() {
            if i > 0 {
                out.push(',');
            }
            out.push_str(&format!("{:08X}", c));
        }
    }
    new_str(env, &out)
}

/// Build Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES JSON payload.
///
/// # Safety
/// Called by the Java virtual machine via JNI.
#[no_mangle]
pub unsafe extern "system" fn Java_com_android_settings_dada_ColorsEngine_nativeBuildOverlayJson(
    env: Env,
    _: *mut c_void,
    existing: *mut c_void,
    seed_argb: i32,
    style: *mut c_void,
    source: *mut c_void,
    timestamp_ms: i64,
) -> *mut c_void {
    let ex = read_str(env, existing);
    let st = read_str(env, style);
    let src = read_str(env, source);
    let json = build_overlay_json(&ex, seed_argb as u32, &st, &src, timestamp_ms);
    new_str(env, &json)
}

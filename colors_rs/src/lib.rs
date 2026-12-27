//! Rootless Material You coloring core for MagicOS 11 (`libdada_colors.so`).
//!
//! Stateless pure-Rust HCT/CAM16 + Monet tonal palette generator:
//! extracts 10 wallpaper-derived palettes plus Monochrome (#11) and builds
//! `THEME_CUSTOMIZATION_OVERLAY_PACKAGES` JSON payloads without background threads.

pub mod hct;
pub mod monet;

mod jni;

#[cfg(test)]
mod tests {
    use crate::hct::{argb_to_hct, hct_to_argb, hue_distance, white_point_y, TonalPalette};
    use crate::monet::{
        build_overlay_json, extract_wallpaper_seeds, generate_11_palettes, make_palette_spec, accent1_200, ThemeStyle, MIN_HUE_STEP,
        PALETTE_COUNT,
    };

    #[test]
    fn hct_roundtrip_primary_colors() {
        assert!((white_point_y() - 100.0).abs() < 1e-6);
        for &c in &[0xFF4285F4_u32, 0xFFEC407A, 0xFF34A853, 0xFFFF8A33, 0xFF8E24AA] {
            let hct = argb_to_hct(c);
            let back = hct_to_argb(hct.hue, hct.chroma, hct.tone);
            let h2 = argb_to_hct(back);
            assert!(
                hue_distance(hct.hue, h2.hue) < 2.0,
                "hue drift for #{:08X}: {} vs {}",
                c,
                hct.hue,
                h2.hue
            );
            assert!(
                (hct.tone - h2.tone).abs() < 1.5,
                "tone drift for #{:08X}: {} vs {}",
                c,
                hct.tone,
                h2.tone
            );
        }
    }

    #[test]
    fn monochrome_is_pure_grayscale() {
        let p = TonalPalette::new(0.0, 0.0);
        for &tone in &[10.0, 30.0, 50.0, 80.0, 95.0] {
            let argb = p.tone(tone);
            let r = (argb >> 16) & 0xFF;
            let g = (argb >> 8) & 0xFF;
            let b = argb & 0xFF;
            assert_eq!(r, g);
            assert_eq!(g, b);
        }
    }

    #[test]
    fn wallpaper_change_changes_10_palettes_keeps_monochrome() {
        let orange_wp = [(0xFFE67E22_u32, 4096.0)];
        let green_wp = [(0xFF2ECC71_u32, 4096.0)];
        let p_orange = generate_11_palettes(&orange_wp);
        let p_green = generate_11_palettes(&green_wp);
        assert_eq!(p_orange.len(), PALETTE_COUNT);
        assert_eq!(p_green.len(), PALETTE_COUNT);
        // Palettes #1..#10 must differ when wallpaper changes from orange to green.
        for i in 0..10 {
            assert_ne!(p_orange[i].seed_argb, p_green[i].seed_argb);
            assert_ne!(p_orange[i].swatch, p_green[i].swatch);
        }
        let gray = generate_11_palettes(&[(0xFF808080, 64.0)]);
        let mixed = generate_11_palettes(&[(0xFFE67E22, 50.0), (0xFFF0A050, 40.0), (0xFF3949AB, 30.0), (0xFFB03060, 9.0)]);
        for palettes in [&p_orange, &p_green, &gray, &mixed] {
            // The colour an app really gets is the primary one: all ten must look different.
            let hues: Vec<f64> = palettes[..10].iter().map(|p| argb_to_hct(p.light[0]).hue).collect();
            for i in 0..10 {
                for j in 0..i {
                    let gap = hue_distance(hues[i], hues[j]);
                    assert!(gap >= MIN_HUE_STEP - 6.0, "#{} and #{} are {gap:.1} degrees apart", j + 1, i + 1);
                }
            }
            // SystemUI removes a home_wallpaper seed that is not its own.
            assert_eq!(palettes[0].source, "home_wallpaper");
            assert!(palettes[1..].iter().all(|p| p.source == "preset"));
        }
        // Palette #11 must stay Monochrome in both cases.
        assert_eq!(p_orange[10].style, ThemeStyle::Monochromatic);
        assert_eq!(p_green[10].style, ThemeStyle::Monochromatic);
        assert_eq!(p_orange[10].swatch, p_green[10].swatch);
    }

    #[test]
    fn multi_color_wallpaper_yields_distinct_seeds() {
        let seeds = extract_wallpaper_seeds(&[
            (0xFFFF6D00, 1500.0),
            (0xFF00897B, 1200.0),
            (0xFF3949AB, 800.0),
            (0xFFD81B60, 596.0),
        ]);
        for i in 0..4 {
            for j in (i + 1)..4 {
                let h1 = argb_to_hct(seeds[i]).hue;
                let h2 = argb_to_hct(seeds[j]).hue;
                assert!(
                    hue_distance(h1, h2) >= 15.0,
                    "seeds {} and {} too close: {:.1} vs {:.1}",
                    i,
                    j,
                    h1,
                    h2
                );
            }
        }
    }

    #[test]
    fn swatch_matches_what_systemui_applies() {
        // system_accent1_600 / 200 read on the phone (light mode) after a real tap.
        for (seed, style, light, dark_tone) in [
            (0xFF9B9A46_u32, ThemeStyle::Expressive, 0xFF626200_u32, 0xFFCDCC56_u32),
            (0xFF7F9F60, ThemeStyle::Expressive, 0xFF406918, 0xFFA4D577),
        ] {
            let spec = make_palette_spec(seed, style, "preset");
            for (got, want) in [(spec.light[0], light), (accent1_200(seed, style), dark_tone)] {
                let close = (0..3).all(|c| ((got >> (8 * c)) as u8).abs_diff((want >> (8 * c)) as u8) <= 3);
                assert!(close, "{} {seed:08X}: drew {got:08X}, system has {want:08X}", style.as_str());
            }
            assert!(hue_distance(argb_to_hct(spec.swatch[0]).hue, argb_to_hct(light).hue) < 8.0);
        }
    }

    #[test]
    fn overlay_json_preserves_unrelated_keys() {
        let existing = r#"{"android.theme.customization.icon_pack":"honor","android.theme.customization.system_palette":"112233","_applied_timestamp":1}"#;
        let built = build_overlay_json(existing, 0xFFEC407A, "VIBRANT", "home_wallpaper", 99999);
        assert!(built.contains(r#""android.theme.customization.icon_pack":"honor""#));
        assert!(built.contains(r#""android.theme.customization.system_palette":"EC407A""#));
        assert!(built.contains(r#""android.theme.customization.accent_color":"EC407A""#));
        assert!(built.contains(r#""android.theme.customization.theme_style":"VIBRANT""#));
        assert!(built.contains(r#""android.theme.customization.color_source":"home_wallpaper""#));
        assert!(built.contains(r#""_applied_timestamp":99999"#));
        assert!(!built.contains("112233"));
    }
}

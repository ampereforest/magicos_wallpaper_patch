//! Prints the 11 palettes for `RRGGBB:count` arguments, to compare them with a phone:
//! index, seed, style, source, accent1_600 in light mode, accent1_200 in dark mode.
use dada_colors::monet::generate_11_palettes;

fn main() {
    let colors: Vec<(u32, f64)> = std::env::args()
        .skip(1)
        .filter_map(|arg| {
            let (hex, count) = arg.split_once(':')?;
            Some((0xFF00_0000 | u32::from_str_radix(hex, 16).ok()?, count.parse().ok()?))
        })
        .collect();
    for (i, p) in generate_11_palettes(&colors).iter().enumerate() {
        println!("{} {:06X} {} {} {:08x} {:08x}", i + 1, p.seed_argb & 0xFF_FFFF, p.style.as_str(), p.source, p.light[0], p.dark[0]);
    }
}

//! Crate palette: Windows 11 Fluent surfaces + SwiftUI-like softness
//! (rounded corners, gentle fills, calm secondary text).

use gpui_kit::*;
use gpui_kit::prelude::FluentBuilder as _;

#[derive(Clone, Copy)]
#[allow(dead_code)]
pub struct Palette {
    pub dark: bool,
    /// Window background drawn over Mica (semi-transparent so the backdrop shows through).
    pub window_bg: Hsla,
    pub titlebar_bg: Hsla,
    pub sidebar_bg: Hsla,
    pub content_bg: Hsla,
    pub address_bg: Hsla,
    pub toolbar_bg: Hsla,
    /// Opaque surface for menus, dialogs and inputs that float over other content.
    pub card_bg: Hsla,
    /// A bar of our own with controls and text in it that no other layer backs (the Open / Save window's name row). Clear on every
    /// backdrop but glass, where it is a wash of its own: the text must not sit straight on the live screen.
    pub bar_bg: Hsla,
    /// Cards that sit on the content layer (Home tiles, preview boxes): Fluent's translucent
    /// CardBackgroundFillColorDefault, so the backdrop tint shows through like in Explorer.
    pub tile_bg: Hsla,
    pub tile_hover: Hsla,
    pub border: Hsla,
    pub divider: Hsla,
    pub text: Hsla,
    pub text_secondary: Hsla,
    pub text_tertiary: Hsla,
    pub accent: Hsla,
    pub accent_text: Hsla,
    pub hover: Hsla,
    pub pressed: Hsla,
    pub selection: Hsla,
    pub selection_border: Hsla,
    pub tab_active: Hsla,
    pub danger: Hsla,
    /// The controls of this window are drawn the liquid way (the window shows glass, or it is a popup opened from one): see `liquid`.
    /// Set by `for_window`; `light()` and `dark()` are the classic look.
    pub liquid: bool,
}

fn hex(c: u32) -> Hsla {
    rgb(c).into()
}

fn hexa(c: u32, a: f32) -> Hsla {
    let mut h: Hsla = rgb(c).into();
    h.a = a;
    h
}

/// Windows' accent palette as last read (`None`: not read yet). Read again when Windows says it changed ([`follow_system_accent`]).
static WINDOWS_ACCENT: std::sync::Mutex<Option<Option<rf_win::accent::AccentPalette>>> = std::sync::Mutex::new(None);

/// The accent palette the app wears: the colour the user chose for Crate (Settings > Appearance), else the user's Windows
/// accent palette.
fn system_accent() -> Option<rf_win::accent::AccentPalette> {
    match rf_win::accent::override_color() {
        Some(c) => Some(rf_win::accent::from_color(c)),
        None => *WINDOWS_ACCENT.lock().unwrap_or_else(|e| e.into_inner()).get_or_insert_with(rf_win::accent::system_palette),
    }
}

/// Reads Windows' accent palette again; true when it is not the one the app wore.
fn reread_system_accent() -> bool {
    let now = rf_win::accent::system_palette();
    let mut seen = WINDOWS_ACCENT.lock().unwrap_or_else(|e| e.into_inner());
    let changed = *seen != Some(now);
    *seen = Some(now);
    changed
}

/// Follows Windows' accent colour while the app runs: a new colour chosen in Windows' Settings shows in every window at once.
///
/// WHY (the user, 2026-12-10: "the app is not updated live with Windows' colour theme"). The palette was read once at start, so a new
/// accent needed a restart; and GPUI tells the windows about `ImmersiveColorSet` only when light and dark switch, not when the colour
/// alone changes. Windows writes the palette to `Explorer\Accent`: one registry notification (no polling) reads it again.
pub fn follow_system_accent(cx: &mut App) {
    use futures::StreamExt as _;
    let (tx, mut rx) = futures::channel::mpsc::unbounded::<()>();
    let watch = rf_win::desktop::regnotify::watch_keys_with(
        &[r"Software\Microsoft\Windows\CurrentVersion\Explorer\Accent"],
        false,
        std::sync::Arc::new(move |_| {
            let _ = tx.unbounded_send(());
        }),
    );
    cx.spawn(async move |cx| {
        let _watch = watch;
        while rx.next().await.is_some() {
            // (Windows writes several values in a row: one look after they settle)
            cx.background_executor().timer(std::time::Duration::from_millis(150)).await;
            while rx.try_recv().is_ok() {}
            if reread_system_accent() {
                log::info!("theme: Windows' accent colour changed");
                let _ = cx.update(|cx| cx.refresh_windows());
            }
        }
    })
    .detach();
}

impl Palette {
    // Slate Light: porcelain surfaces and muted blue-gray controls.
    pub fn light() -> Self {
        let accent = rf_win::accent::override_color().map(|c| rf_win::accent::from_color(c).dark1()).unwrap_or(0x4C6479);
        Self {
            dark: false,
            window_bg: hex(0xECEDEF),
            titlebar_bg: hex(0xECEDEF),
            sidebar_bg: hex(0xF6F6F7),
            content_bg: hex(0xFFFFFF),
            address_bg: hex(0xFFFFFF),
            toolbar_bg: hex(0xF6F6F7),
            card_bg: hex(0xFFFFFF),
            bar_bg: hex(0xF6F6F7),
            tile_bg: hex(0xF4F5F6),
            tile_hover: hex(0xE8EBEE),
            border: hex(0xC9CDD2),
            divider: hex(0xE1E3E6),
            text: hex(0x202328),
            text_secondary: hex(0x505861),
            text_tertiary: hex(0x656D75),
            accent: hex(accent),
            accent_text: hex(0xFFFFFF),
            hover: hexa(0x202328, 13. / 255.),
            pressed: hexa(0x202328, 24. / 255.),
            selection: hexa(accent, 24. / 255.),
            selection_border: hexa(accent, 100. / 255.),
            tab_active: hex(0xDCE4EB),
            danger: hex(0xA0444A),
            liquid: false,
        }
    }

    /// Pure black for OLED screens (issue 45): the dark palette with every surface black and opaque, the text white, and the lines
    /// and fills just bright enough to be seen on black.
    pub fn black() -> Self {
        Self {
            window_bg: hex(0x000000),
            titlebar_bg: hexa(0x000000, 0.0),
            sidebar_bg: hexa(0x000000, 0.0),
            content_bg: hex(0x000000),
            address_bg: hexa(0x000000, 0.0),
            toolbar_bg: hexa(0x000000, 0.0),
            card_bg: hex(0x151618),
            bar_bg: hexa(0x000000, 0.0),
            tile_bg: hexa(0xFFFFFF, 0.04),
            tile_hover: hexa(0xFFFFFF, 0.08),
            border: hexa(0xFFFFFF, 0.14),
            divider: hexa(0xFFFFFF, 0.12),
            text: hex(0xFFFFFF),
            text_secondary: hexa(0xFFFFFF, 0.72),
            text_tertiary: hexa(0xFFFFFF, 0.50),
            hover: hexa(0xFFFFFF, 0.08),
            pressed: hexa(0xFFFFFF, 0.12),
            selection: hexa(0xA1B4C3, 0.16),
            tab_active: hexa(0xFFFFFF, 0.08),
            ..Self::dark()
        }
    }

    pub fn dark() -> Self {
        let accent = rf_win::accent::override_color().unwrap_or(0xA1B4C3);
        Self {
            dark: true,
            window_bg: hex(0x161719),
            titlebar_bg: hex(0x161719),
            sidebar_bg: hex(0x1C1E21),
            content_bg: hex(0x202225),
            address_bg: hex(0x282B2F),
            toolbar_bg: hex(0x1C1E21),
            card_bg: hex(0x282B2F),
            bar_bg: hex(0x1C1E21),
            tile_bg: hex(0x282B2F),
            tile_hover: hex(0x30343A),
            border: hex(0x3A3E44),
            divider: hex(0x303339),
            text: hex(0xECEDEF),
            text_secondary: hex(0xB0B4BA),
            text_tertiary: hex(0x9399A1),
            accent: hex(accent),
            accent_text: hex(0x1D252C),
            hover: hexa(0xECEDEF, 16. / 255.),
            pressed: hexa(0xECEDEF, 28. / 255.),
            selection: hexa(accent, 35. / 255.),
            selection_border: hexa(accent, 112. / 255.),
            tab_active: hex(0x343E48),
            danger: hex(0xD5A0A0),
            liquid: false,
        }
    }

    /// The shade of every other row with Settings → "Alternating row colors": a faint wash of the text color, so it shows on any
    /// theme, light, dark or the user's own.
    pub fn stripe(&self) -> Hsla {
        Hsla { a: if self.dark { 0.035 } else { 0.03 }, ..self.text }
    }

    /// `hover` over a striped row: the same step darker (or lighter) than the stripe as `hover` is over a plain row.
    pub fn stripe_hover(&self) -> Hsla {
        Hsla { a: self.hover.a + self.stripe().a, ..self.hover }
    }

    pub fn dialog_button_hover(&self) -> Hsla {
        Hsla { a: 0.18, ..self.text }
    }

    pub fn dialog_button_pressed(&self) -> Hsla {
        Hsla { a: 0.28, ..self.text }
    }

    pub fn dialog_colored_border(&self) -> Hsla {
        Hsla { a: 0.6, ..self.accent_text }
    }

    pub fn dialog_primary_hover(&self, style: StyleRefinement) -> StyleRefinement {
        style.bg(self.dialog_colored_button(self.accent, false))
    }

    pub fn dialog_colored_button(&self, background: Hsla, pressed: bool) -> Hsla {
        let tint = Hsla { h: 0., s: 0., l: if self.accent_text.l > 0.5 { 0. } else { 1. }, a: if pressed { 0.42 } else { 0.28 } };
        let base: Rgba = background.into();
        base.blend(tint.into()).into()
    }

    pub fn for_window(window: &Window) -> Self {
        let mut p = match crate::settings::theme_override() {
            crate::settings::ThemePref::Light => Self::light(),
            crate::settings::ThemePref::Dark => Self::dark(),
            crate::settings::ThemePref::Black => Self::black(),
            crate::settings::ThemePref::System => match window.appearance() {
                WindowAppearance::Dark | WindowAppearance::VibrantDark => Self::dark(),
                _ => Self::light(),
            },
        };
        let explorer_look = crate::settings::windows_file_explorer_theme();
        // with Explorer's measures, its black text (the classic File Explorer draws names in black, not 1A1A1A)
        if explorer_look && !p.dark && crate::settings::explorer_metrics() {
            p.text = hex(0x000000);
        }
        if explorer_look && !p.dark {
            let material = light_explorer_uses_material();
            apply_explorer_light(&mut p, window.is_window_active(), material);
        }
        if crate::settings::solid_backdrop() {
            // "Solid" material: Windows 11's plain window color instead of Mica. The Black theme stays pure black:
            // its bars and rail are clear, so a grey window ground showed through them as a tinted band (issue 2768)
            p.window_bg = solid_window_bg(&p, crate::settings::theme_override() == crate::settings::ThemePref::Black);
        }
        // Keep OLED black even when the built-in Crate theme is selected.
        if crate::settings::theme_override() == crate::settings::ThemePref::Black {
            // (opaque black whatever the material: no glass, no washes)
            return p;
        }
        crate::themes::apply(&mut p);
        let hwnd = crate::look::window::hwnd_of(window);
        // one place decides the look of the controls: every control asks the palette
        p.liquid = crate::glass::liquid(hwnd);
        if crate::glass::shown(hwnd) {
            // Over the glass the two washes are the veil: Mica is already a quiet, nearly opaque tone, the glass is the live screen.
            // At the strength made for Mica they hid two thirds of it in the dark theme (too black), so the default is half
            // of that; the HyperGlass "surface wash" setting moves it either way.
            (p.window_bg.a, p.content_bg.a) = glass_washes(p.dark, crate::settings::hg_surface());
            p.sidebar_bg.a = 0.0;
            if explorer_look {
                p.titlebar_bg.a = 0.0;
                p.address_bg = Hsla { a: glass_bar_wash(crate::settings::hg_surface()), ..p.card_bg };
                p.toolbar_bg = Hsla { a: glass_bar_wash(crate::settings::hg_surface()), ..p.card_bg };
            }
            p.bar_bg = Hsla { a: glass_bar_wash(crate::settings::hg_surface()), ..p.card_bg };
        }
        p
    }
}

impl Palette {
    /// The palette of a window that is MATTE whatever material the user chose: its own plain colour as the window's surface, the
    /// one the "Solid" material has. For the Open / Save window: it opens over another program's window, and a see-through material showed that program
    /// and the desktop through the file list.
    pub fn matte(mut self) -> Self {
        self.window_bg = solid_window_bg(&self, black_popups());
        self
    }
}

/// The plain window ground of the "Solid" material: Crate Slate shell surface, or pure black on Black theme.
fn solid_window_bg(p: &Palette, black_theme: bool) -> Hsla {
    if black_theme {
        hex(0x000000)
    } else if p.dark {
        hex(0x161719)
    } else {
        hex(0xECEDEF)
    }
}

/// Whether the light Windows File Explorer look lets a backdrop material (Mica, Mica Alt, Acrylic) show through.
pub fn light_explorer_uses_material() -> bool {
    !crate::settings::solid_backdrop()
}

/// Applies the light Windows File Explorer look palette overrides.
///
/// With a backdrop material (`material`), the titlebar, address bar, toolbar, sidebar, content pane and active tab keep the light
/// palette's translucent fills so the chosen material shows continuously across the window just as in the dark theme (issue 390).
/// Without materials, or when "Solid" is chosen, Explorer's opaque light colours stay.
fn apply_explorer_light(p: &mut Palette, window_active: bool, material: bool) {
    if p.dark {
        return;
    }
    if material {
        p.titlebar_bg = hexa(0xEBEBEB, 0.0);
        p.sidebar_bg = hexa(0xFFFFFF, 0.0);
        p.content_bg = hexa(0xFFFFFF, 0.50);
        p.address_bg = hexa(0x000000, 0.0);
        p.toolbar_bg = hexa(0x000000, 0.0);
        p.tab_active = hexa(0xFFFFFF, 0.70);
        return;
    }
    p.titlebar_bg = if window_active { hex(0xCCDEEC) } else { hex(0xE8E8E8) };
    p.sidebar_bg = hex(0xFFFFFF);
    p.content_bg = hex(0xFFFFFF);
    p.address_bg = hex(0xF0F5F9);
    p.toolbar_bg = hex(0xFCFDFF);
    p.tab_active = if window_active { hex(0xF0F5F9) } else { hex(0xF8F8F8) };
}

/// The material a window asks Windows for: the wanted one where Windows has materials, none where it has not (`rf_win::osver`,
/// issue 24). There the palette paints the window itself (`settings::solid_backdrop`), and asking for "none" also switches off a
/// blur-behind that an earlier choice may have left on the window. A see-through window (glass, an overlay) stays what it is.
pub fn window_material(wanted: WindowBackgroundAppearance) -> WindowBackgroundAppearance {
    match wanted {
        WindowBackgroundAppearance::Transparent | WindowBackgroundAppearance::Opaque => wanted,
        _ if crate::settings::materials_available() => wanted,
        _ => WindowBackgroundAppearance::Opaque,
    }
}

/// [`window_material`] for a window other than the main one (Properties, Downloads, DirectLook): an opaque one with "ClearType text"
/// while the material is Solid, so that GPUI draws its text with ClearType. These windows paint their own ground in Solid anyway.
pub fn cleartype_material(wanted: WindowBackgroundAppearance) -> WindowBackgroundAppearance {
    if cleartype_solid() { WindowBackgroundAppearance::Opaque } else { window_material(wanted) }
}

/// Whether [`cleartype_material`] makes windows opaque now.
pub fn cleartype_solid() -> bool {
    crate::settings::solid_cleartype() && crate::settings::solid_backdrop()
}

/// Whether the Black (OLED) theme is chosen: its non-glass popups are opaque and pure black instead of Acrylic or grey.
pub fn black_popups() -> bool {
    crate::settings::theme_override() == crate::settings::ThemePref::Black
}

/// What an opaque popup paints behind its content: the colour Windows 11 uses for a flyout without transparency.
#[allow(dead_code)]
pub fn cleartype_popup_fill(p: &Palette) -> Option<Hsla> {
    if black_popups() {
        return Some(p.window_bg);
    }
    cleartype_solid().then(|| if p.dark { hex(0x2C2C2C) } else { hex(0xF9F9F9) })
}

/// [`window_material`] for a MAIN window: on a Windows without materials it may still have Acrylic, the old blur behind it, when that
/// is the chosen material (`settings::main_window_only`, issue 78). Popups never ask this.
pub fn main_window_material(wanted: WindowBackgroundAppearance) -> WindowBackgroundAppearance {
    match wanted {
        WindowBackgroundAppearance::Blurred if !crate::settings::materials_available() => WindowBackgroundAppearance::Blurred,
        _ => window_material(wanted),
    }
}

/// The material of a popup (a menu, a flyout, a drop-down list): real glass when it was opened from a window that shows glass,
/// else Windows' Acrylic, else none (and then [`popup_fill`] is its surface).
pub fn popup_material(liquid: bool) -> WindowBackgroundAppearance {
    if !liquid && black_popups() {
        return WindowBackgroundAppearance::Opaque;
    }
    if liquid { WindowBackgroundAppearance::Transparent } else { window_material(WindowBackgroundAppearance::Blurred) }
}

/// What a popup paints behind its content: on a Windows that gives it no Acrylic, the plain colour Windows 11 itself uses for a
/// flyout without transparency; over the Acrylic, that colour a little see-through.
pub fn popup_fill(p: &Palette) -> Option<Hsla> {
    if black_popups() {
        return Some(p.window_bg);
    }
    if !crate::settings::materials_available() {
        return Some(if p.dark { hex(0x202025) } else { hex(0xFFFFFF) });
    }
    let mut c = if p.dark { hex(0x202025) } else { hex(0xFFFFFF) };
    c.a = if crate::settings::solid_backdrop() { 0.98 } else { 0.88 };
    Some(c)
}

/// The alpha of `window_bg` and `content_bg` over a window that shows glass, for the surface value (0..=100) of the HyperGlass
/// settings. 50 is the veil the app shipped with (dark 0.18 / 0.22, light 0.20 / 0.35), 0 is no veil at all and 100 is the strength made
/// for Mica (dark 0.40 / 0.45, light 0.30 / 0.50: the values in `Palette::dark` and `light`); each side of 50 is a straight line. A
/// value above 100 counts as 100.
pub fn glass_washes(dark: bool, surface: u8) -> (f32, f32) {
    let ((w50, c50), (w100, c100)) = if dark { ((0.18, 0.22), (0.40, 0.45)) } else { ((0.20, 0.35), (0.30, 0.50)) };
    let v = f32::from(surface.min(100));
    let lerp = |a: f32, b: f32, t: f32| a * (1.0 - t) + b * t;
    if v <= 50.0 {
        let t = v / 50.0;
        (lerp(0.0, w50, t), lerp(0.0, c50, t))
    } else {
        let t = (v - 50.0) / 50.0;
        (lerp(w50, w100, t), lerp(c50, c100, t))
    }
}

/// The alpha of `Palette::bar_bg` over glass. It follows the surface value too, but never gets thin: 0.40 at 0, 0.55 at the default 50
/// and 0.70 at 100, so a bar's text is readable whatever the picture behind the glass is.
pub fn glass_bar_wash(surface: u8) -> f32 {
    0.40 + 0.30 * f32::from(surface.min(100)) / 100.0
}

/// Icon tint per file category (industrial Crate Slate palette).
pub fn kind_color(cat: crate::icons::Category, dark: bool) -> Hsla {
    use crate::icons::Category::*;
    let c = match cat {
        Folder => if dark { 0xC6AC79 } else { 0x967B4D },
        Image => if dark { 0xB3A5C9 } else { 0x796789 },
        Video => if dark { 0xBD8294 } else { 0x956074 },
        Audio => if dark { 0xBEA16F } else { 0x8F744E },
        Archive => if dark { 0xCAB38D } else { 0x8A6944 },
        Code => if dark { 0x91B1AD } else { 0x557D78 },
        Document => if dark { 0xA7B8CD } else { 0x506B88 },
        Spreadsheet => if dark { 0x93B59A } else { 0x637E68 },
        Pdf => if dark { 0xC58C8C } else { 0xA76161 },
        Executable => 0x64748B,
        Text => 0x94A3B8,
        Other => 0x71717A,
    };
    let mut h = hex(c);
    if !dark && matches!(cat, Code | Spreadsheet) {
        h.l *= 0.85;
    }
    h
}

/// The selection marker shared by every list (sidebar, details, columns, menus): a short
/// rounded accent bar on the left edge of a selected row. The row must be `relative()`.
pub fn selection_pill(p: &Palette) -> Div {
    selection_pill_joined(p, false, false)
}

/// The pill of a selected row whose neighbour above or below is selected too: it reaches nearly to that edge with a square end, so
/// that a run of selected rows reads as ONE line cut between its rows, each row still counted by its own piece. The gaps should
/// look cut, not like separate lines (they were rounded pills 4 px apart).
pub fn selection_pill_joined(p: &Palette, above: bool, below: bool) -> Div {
    let (top, bottom) = pill_insets(above, below);
    let r = px(1.);
    div()
        .absolute()
        .left(px(0.))
        .top(px(top))
        .bottom(px(bottom))
        .w(px(2.))
        .when(!above, |d| d.rounded_tl(r).rounded_tr(r))
        .when(!below, |d| d.rounded_bl(r).rounded_br(r))
        .bg(p.accent)
}

/// How far the pill stays from the row's top and bottom: 8 px on a side with no selected neighbour, 1 px towards one (a 2 px cut).
pub fn pill_insets(above: bool, below: bool) -> (f32, f32) {
    (if above { 1. } else { 8. }, if below { 1. } else { 8. })
}

pub const RADIUS: Pixels = px(12.);
pub const RADIUS_SM: Pixels = px(7.);
pub const ROW_H: Pixels = px(28.);
pub const TITLEBAR_H: Pixels = px(42.);

/// The file manager window's tab row: [`TITLEBAR_H`], or 32 with "Compact window" (the tabs are 28 high and stand at its bottom).
/// `top` laid over `base` at `amount` (0..=1) of its opacity, as one layer is painted over another: the accent washes of the window's
/// top (`Settings::accent_active_tab` and its neighbours). A clear `base` (a bar over Mica) gets the wash alone, so the backdrop still
/// shows through it.
pub fn wash(base: Hsla, top: Hsla, amount: f32) -> Hsla {
    let (b, t) = (base.to_rgb(), top.to_rgb());
    let a = amount.clamp(0., 1.) * t.a;
    let out = a + b.a * (1. - a);
    if out <= 0. {
        return base;
    }
    let ch = |tc: f32, bc: f32| (tc * a + bc * b.a * (1. - a)) / out;
    Rgba { r: ch(t.r, b.r), g: ch(t.g, b.g), b: ch(t.b, b.b), a: out }.into()
}

/// How strong the accent wash of the window's top is: light, so it tints rather than paints (a stronger one was found too much), and a
/// little stronger in the dark theme, where a pale wash disappears.
pub fn accent_wash_amount(p: &Palette) -> f32 {
    if p.dark { 0.12 } else { 0.08 }
}

pub fn titlebar_h() -> Pixels {
    if crate::settings::compact_window() { px(32.) } else { TITLEBAR_H }
}

/// The address bar's row (`explorer`: the Windows File Explorer look, which keeps its own).
pub fn address_row_h(explorer: bool) -> f32 {
    if explorer {
        60.
    } else if crate::settings::compact_window() {
        36.
    } else {
        48.
    }
}

/// The height of the command bar's buttons: 28 in compact bars, or 32 otherwise.
pub fn command_button_px() -> f32 {
    if matches!(crate::settings::command_bar_height(), 1..=36) || crate::settings::compact_window() { 28. } else { 32. }
}

/// The command bar's row (`explorer`: as in [`address_row_h`]), unless Settings › "Command bar height" sets it.
pub fn command_bar_h(explorer: bool) -> f32 {
    // Settings › "Command bar height" (issue 693)
    if let h @ 1.. = crate::settings::command_bar_height() {
        return f32::from(h);
    }
    if explorer {
        48.
    } else if crate::settings::compact_window() {
        34.
    } else {
        44.
    }
}

#[cfg(test)]
mod tests {
    use super::{Palette, apply_explorer_light, glass_bar_wash, glass_washes, hex, solid_window_bg};

    #[test]
    fn slate_text_remains_readable_across_surfaces() {
        use gpui_kit::Rgba;
        let luminance = |color: gpui_kit::Hsla| {
            let c: Rgba = color.into();
            let channel = |v: f32| if v <= 0.04045 { v / 12.92 } else { ((v + 0.055) / 1.055).powf(2.4) };
            channel(c.r) * 0.2126 + channel(c.g) * 0.7152 + channel(c.b) * 0.0722
        };
        for p in [Palette::dark(), Palette::light(), Palette::black()] {
            for (fg, bg) in [(p.text, p.content_bg), (p.accent_text, p.accent), (p.accent_text, p.danger), (p.accent, p.card_bg)] {
                let (a, b) = (luminance(fg), luminance(bg));
                assert!((a.max(b) + 0.05) / (a.min(b) + 0.05) >= 4.5);
            }
        }
    }

    #[test]
    fn primary_dialog_hover_does_not_cover_the_fill_or_focus_ring() {
        use gpui_kit::{StyleRefinement, Styled};
        for p in [Palette::light(), Palette::dark(), Palette::black()] {
            let hover = p.dialog_primary_hover(StyleRefinement::default());
            assert!(hover.background.is_some());
            assert!(hover.border_color.is_none());
            let focused = p.dialog_primary_hover(StyleRefinement::default().border_color(p.text));
            assert_eq!(focused.border_color, Some(p.text));
        }
    }

    #[test]
    fn dialog_button_hover_is_visible_on_dialog_surfaces() {
        use gpui_kit::{Rgba, rgb};
        let mut custom = Palette::light();
        custom.card_bg = rgb(0xe7d8c6).into();
        custom.text = rgb(0x303f70).into();
        for p in [Palette::light(), Palette::dark(), Palette::black(), custom] {
            let surface: Rgba = p.card_bg.into();
            for base in [surface, surface.blend(p.hover.into())] {
                let normal = base.blend(p.hover.into());
                let hover = base.blend(p.dialog_button_hover().into());
                let pressed = base.blend(p.dialog_button_pressed().into());
                let difference = |a: Rgba, b: Rgba| (a.r - b.r).abs().max((a.g - b.g).abs()).max((a.b - b.b).abs());
                assert!(difference(normal, hover) >= 0.06, "{normal:?} -> {hover:?}");
                assert!(difference(hover, pressed) >= 0.04, "{hover:?} -> {pressed:?}");
            }
        }
    }

    #[test]
    fn colored_dialog_buttons_show_hover_and_keep_text_contrast() {
        use gpui_kit::Rgba;
        let luminance = |c: Rgba| {
            let linear = |v: f32| if v <= 0.04045 { v / 12.92 } else { ((v + 0.055) / 1.055).powf(2.4) };
            0.2126 * linear(c.r) + 0.7152 * linear(c.g) + 0.0722 * linear(c.b)
        };
        let contrast = |a: Rgba, b: Rgba| {
            let (a, b) = (luminance(a), luminance(b));
            (a.max(b) + 0.05) / (a.min(b) + 0.05)
        };
        for p in [Palette::light(), Palette::dark(), Palette::black()] {
            let text: Rgba = p.accent_text.into();
            for color in [p.accent, p.danger] {
                let base: Rgba = color.into();
                let hover: Rgba = p.dialog_colored_button(color, false).into();
                let pressed: Rgba = p.dialog_colored_button(color, true).into();
                let hover_border = hover.blend(p.dialog_colored_border().into());
                let keyboard_border = hover.blend(p.text.into());
                let difference = |a: Rgba, b: Rgba| (a.r - b.r).abs().max((a.g - b.g).abs()).max((a.b - b.b).abs());
                assert!(difference(base, hover) >= 0.06, "{base:?} -> {hover:?}");
                assert!(difference(hover, pressed) >= 0.03, "{hover:?} -> {pressed:?}");
                assert!(difference(hover, hover_border) >= 0.10, "{hover:?} -> {hover_border:?}");
                assert!(difference(hover_border, keyboard_border) >= 0.10, "{hover_border:?} vs {keyboard_border:?}");
                assert!(contrast(hover, text) >= contrast(base, text) - 0.01);
            }
        }
    }

    #[test]
    fn light_explorer_look_keeps_bars_and_tabs_translucent_over_materials() {
        for active in [false, true] {
            let mut p = Palette::light();
            apply_explorer_light(&mut p, active, true);
            assert_eq!(p.titlebar_bg.a, 0.0, "active={active}");
            assert_eq!(p.sidebar_bg.a, 0.0, "active={active}");
            assert_eq!(p.address_bg.a, 0.0, "active={active}");
            assert_eq!(p.toolbar_bg.a, 0.0, "active={active}");
            assert!(p.content_bg.a < 1.0, "active={active}");
            assert!(p.tab_active.a < 1.0, "active={active}");
        }
        // Solid / no materials: Explorer's opaque light colours stay
        let mut solid_inactive = Palette::light();
        apply_explorer_light(&mut solid_inactive, false, false);
        assert_eq!(solid_inactive.titlebar_bg.a, 1.0);
        assert_eq!(solid_inactive.address_bg.a, 1.0);
        assert_eq!(solid_inactive.toolbar_bg.a, 1.0);
        assert_eq!(solid_inactive.tab_active.a, 1.0);
        assert_eq!(solid_inactive.sidebar_bg.a, 1.0);
        assert_eq!(solid_inactive.content_bg.a, 1.0);

        let mut solid_active = Palette::light();
        apply_explorer_light(&mut solid_active, true, false);
        assert_ne!(solid_active.titlebar_bg, solid_inactive.titlebar_bg);
        assert_ne!(solid_active.tab_active, solid_inactive.tab_active);
        assert_eq!(solid_active.address_bg.a, 1.0);
    }

    #[test]
    fn solid_material_keeps_the_black_theme_pure_black() {
        assert_eq!(solid_window_bg(&Palette::black(), true), hex(0x000000));
        assert_eq!(solid_window_bg(&Palette::dark(), false), hex(0x161719));
        assert_eq!(solid_window_bg(&Palette::light(), false), hex(0xECEDEF));
    }

    #[test]
    fn a_run_of_selected_rows_has_long_pills_with_small_gaps_and_a_lone_row_its_short_one() {
        assert_eq!(super::pill_insets(false, false), (8., 8.));
        assert_eq!(super::pill_insets(true, true), (1., 1.));
        // the gap between two pills in a run: one row's bottom and the next one's top
        let gap = super::pill_insets(false, true).1 + super::pill_insets(true, false).0;
        assert_eq!(gap, 2.);
    }

    #[test]
    fn a_bar_over_glass_always_keeps_a_wash_of_its_own() {
        assert!((glass_bar_wash(0) - 0.40).abs() < 1e-6);
        assert!((glass_bar_wash(50) - 0.55).abs() < 1e-6);
        assert!((glass_bar_wash(100) - 0.70).abs() < 1e-6);
        assert_eq!(glass_bar_wash(200), glass_bar_wash(100));
        assert!((0..=100u8).all(|v| glass_bar_wash(v) >= 0.40), "readable at every setting");
    }

    #[test]
    fn the_default_surface_is_the_shipped_veil_exactly() {
        assert_eq!(glass_washes(true, 50), (0.18, 0.22));
        assert_eq!(glass_washes(false, 50), (0.20, 0.35));
        assert_eq!(glass_washes(true, crate::settings::HG_DEFAULT[4]), (0.18, 0.22), "and 50 is what the settings default to");
    }

    #[test]
    fn the_ends_are_no_veil_and_the_mica_strength() {
        assert_eq!(glass_washes(true, 0), (0.0, 0.0));
        assert_eq!(glass_washes(false, 0), (0.0, 0.0));
        assert_eq!(glass_washes(true, 100), (0.40, 0.45));
        assert_eq!(glass_washes(false, 100), (0.30, 0.50));
        assert_eq!(glass_washes(true, 255), glass_washes(true, 100), "a value out of range counts as the end");
    }

    #[test]
    fn the_veil_only_grows_with_the_value_and_stays_a_valid_alpha() {
        for dark in [true, false] {
            let mut last = (-1.0f32, -1.0f32);
            for v in 0..=100u8 {
                let (w, c) = glass_washes(dark, v);
                assert!(w >= last.0 && c >= last.1, "dark={dark} v={v}: {w} {c} after {last:?}");
                assert!((0.0..=1.0).contains(&w) && (0.0..=1.0).contains(&c));
                last = (w, c);
            }
        }
        // a quarter of the way is half of the shipped veil, three quarters is halfway to the Mica strength
        let (w, c) = glass_washes(true, 25);
        assert!((w - 0.09).abs() < 1e-6 && (c - 0.11).abs() < 1e-6, "{w} {c}");
        let (w, c) = glass_washes(false, 75);
        assert!((w - 0.25).abs() < 1e-6 && (c - 0.425).abs() < 1e-6, "{w} {c}");
    }
}

/// The display a popup of `owner` (a menu level, a flyout, a dropdown) is opened on: the owner's own.
///
/// WHY IT IS NAMED (issue 47, a 1920x1080 monitor at 100% beside a 3440x1440 one at 125%): positions are logical pixels, and on
/// Windows a monitor's logical pixels are its device pixels divided by its own scale, so the two monitors' logical ranges overlap. A
/// popup that names no display is put on the first display whose scale makes its position land on it, and a submenu meant for the
/// 100% monitor landed on the 125% one, a screen away and a quarter larger ("the menu breaks and shifts down"). The owner's
/// coordinates are its display's, so that display is the one that reads them right.
/// Preferred typography families from the Crate design system, resolved against installed Windows fonts.
pub fn ui_font(cx: &App) -> SharedString {
    static UI: std::sync::OnceLock<SharedString> = std::sync::OnceLock::new();
    UI.get_or_init(|| pick_installed_font(cx, &["Inter", "Segoe UI Variable Text", "Segoe UI"])).clone()
}

pub fn heading_font(cx: &App) -> SharedString {
    static HEADING: std::sync::OnceLock<SharedString> = std::sync::OnceLock::new();
    HEADING.get_or_init(|| pick_installed_font(cx, &["Space Grotesk", "Inter", "Segoe UI Variable Display", "Segoe UI"])).clone()
}

pub fn mono_font(cx: &App) -> SharedString {
    static MONO: std::sync::OnceLock<SharedString> = std::sync::OnceLock::new();
    MONO.get_or_init(|| pick_installed_font(cx, &["JetBrains Mono", "Cascadia Mono", "Consolas"])).clone()
}

fn pick_installed_font(cx: &App, candidates: &[&str]) -> SharedString {
    let installed = cx.text_system().all_font_names();
    for want in candidates {
        if installed.iter().any(|name| name.eq_ignore_ascii_case(want)) {
            return (*want).to_string().into();
        }
    }
    (*candidates.last().unwrap_or(&"Segoe UI")).to_string().into()
}

pub fn popup_display(owner: &Window, cx: &App) -> Option<DisplayId> {
    owner.display(cx).map(|d| d.id())
}

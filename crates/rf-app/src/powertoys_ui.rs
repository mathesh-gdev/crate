//! Inbuilt PowerToys & Developer Suite modals for Crate Windows:
//! - File Locksmith (`who_holds` + End Process & Retry)
//! - Image Resizer & Batch Converter (presets + custom W x H + aspect lock + WebP/PNG/JPEG/AVIF/JXL)
//! - Build Cache Scanner (target, node_modules, .venv, __pycache__)
//! - Saved Workspaces Manager (`%LocalAppData%\Crate\workspaces.json`)

use std::path::PathBuf;
use std::rc::Rc;
use std::sync::Arc;
use std::sync::atomic::{AtomicBool, Ordering};

use gpui_kit::assets::IconName as L;
use gpui_kit::component::input::{InputEvent, InputState};
use gpui_kit::component::{Icon, h_flex, v_flex};
use gpui_kit::prelude::FluentBuilder as _;
use gpui_kit::*;
use rf_convert::{Metadata, PictureFormat, PictureOptions};
use rf_win::build_cache::BuildCacheEntry;

use crate::theme::{self, Palette};
use crate::workspaces_store::{SavedPaneTab, WorkspacePreset};

struct Host(Option<(AnyWindowHandle, Entity<PowerToysModal>, Option<FocusHandle>)>);
impl Global for Host {}

pub fn close(window: &mut Window, cx: &mut App) {
    let Some(Some((_, _, restore))) = cx.try_global::<Host>().map(|h| h.0.clone()) else { return };
    cx.set_global(Host(None));
    if let Some(f) = restore {
        window.focus(&f, cx);
    }
    window.refresh();
}

pub fn overlay(window: &Window, cx: &App) -> Option<AnyElement> {
    let (handle, view, _) = cx.try_global::<Host>()?.0.as_ref()?;
    (*handle == window.window_handle()).then(|| view.clone().into_any_element())
}

pub fn is_open(window: &Window, cx: &App) -> bool {
    cx.try_global::<Host>().and_then(|h| h.0.as_ref()).is_some_and(|(h, _, _)| *h == window.window_handle())
}

pub fn open_locksmith(paths: Vec<PathBuf>, allow_retry_delete: bool, window: &mut Window, cx: &mut App) {
    if paths.is_empty() {
        return;
    }
    open_modal(window, cx, |window, cx| PowerToysModal::new_locksmith(paths, allow_retry_delete, window, cx));
}

pub fn open_resize_convert(paths: Vec<PathBuf>, window: &mut Window, cx: &mut App) {
    let images: Vec<PathBuf> = paths.into_iter().filter(|p| rf_convert::is_picture(&rf_convert::ext_of(p))).collect();
    if images.is_empty() {
        return;
    }
    open_modal(window, cx, |window, cx| PowerToysModal::new_resizer(images, window, cx));
}

pub fn open_build_cache(root: PathBuf, window: &mut Window, cx: &mut App) {
    open_modal(window, cx, |window, cx| PowerToysModal::new_build_cache(root, window, cx));
}

pub fn open_workspaces(
    current_tabs: Vec<SavedPaneTab>,
    active_tab: usize,
    on_restore: Rc<dyn Fn(WorkspacePreset, &mut Window, &mut App)>,
    window: &mut Window,
    cx: &mut App,
) {
    open_modal(window, cx, |window, cx| {
        PowerToysModal::new_workspaces(current_tabs, active_tab, on_restore, window, cx)
    });
}

fn open_modal(window: &mut Window, cx: &mut App, build: impl FnOnce(&mut Window, &mut Context<PowerToysModal>) -> PowerToysModal) {
    crate::hover_tip::dismiss(cx);
    let restore = window.focused(cx);
    let view = cx.new(|cx| build(window, cx));
    let focus = view.read(cx).focus.clone();
    window.focus(&focus, cx);
    cx.set_global(Host(Some((window.window_handle(), view, restore))));
    window.refresh();
}

#[derive(Clone)]
struct LockRow {
    locker: rf_win::lockers::Locker,
    exe_path: Option<String>,
    closable: bool,
}

#[derive(Clone, Copy, PartialEq, Eq)]
enum ResizePreset {
    Original,
    Small800,
    Medium1280,
    Large1920,
    Custom,
}

struct LocksmithState {
    paths: Vec<PathBuf>,
    allow_retry_delete: bool,
    loading: bool,
    rows: Vec<LockRow>,
    status: Option<String>,
}

struct ResizerState {
    paths: Vec<PathBuf>,
    source_dims: Option<(u32, u32)>,
    preset: ResizePreset,
    format: PictureFormat,
    quality: u8,
    aspect_lock: bool,
    width_input: Entity<InputState>,
    height_input: Entity<InputState>,
    _subs: Vec<Subscription>,
}

struct BuildCacheState {
    root: PathBuf,
    scanning: bool,
    cancel: Arc<AtomicBool>,
    entries: Vec<BuildCacheEntry>,
    selected: Vec<bool>,
    status: Option<String>,
}

struct WorkspacesState {
    name_input: Entity<InputState>,
    presets: Vec<WorkspacePreset>,
    current_tabs: Vec<SavedPaneTab>,
    active_tab: usize,
    on_restore: Rc<dyn Fn(WorkspacePreset, &mut Window, &mut App)>,
    status: Option<String>,
}

enum ModalKind {
    Locksmith(LocksmithState),
    Resizer(ResizerState),
    BuildCache(BuildCacheState),
    Workspaces(WorkspacesState),
}

pub struct PowerToysModal {
    kind: ModalKind,
    focus: FocusHandle,
}

impl PowerToysModal {
    fn new_locksmith(paths: Vec<PathBuf>, allow_retry_delete: bool, _window: &mut Window, cx: &mut Context<Self>) -> Self {
        let mut this = Self {
            kind: ModalKind::Locksmith(LocksmithState { paths, allow_retry_delete, loading: true, rows: Vec::new(), status: None }),
            focus: cx.focus_handle(),
        };
        this.scan_locks(cx);
        this
    }

    fn scan_locks(&mut self, cx: &mut Context<Self>) {
        let ModalKind::Locksmith(st) = &mut self.kind else { return };
        st.loading = true;
        st.status = None;
        let paths = st.paths.clone();
        cx.spawn(async move |this, cx| {
            let result = cx
                .background_spawn(async move {
                    let found = rf_win::lockers::who_holds(&paths)?;
                    let rows: Vec<LockRow> = found
                        .into_iter()
                        .map(|locker| {
                            let exe_path = rf_win::lockers::exe_path(locker.pid);
                            let closable = rf_win::lockers::can_close(&locker);
                            LockRow { locker, exe_path, closable }
                        })
                        .collect();
                    Ok::<_, anyhow::Error>(rows)
                })
                .await;
            let _ = this.update(cx, |m, cx| {
                if let ModalKind::Locksmith(st) = &mut m.kind {
                    st.loading = false;
                    match result {
                        Ok(rows) => st.rows = rows,
                        Err(e) => st.status = Some(format!("Unable to query locks: {e:#}")),
                    }
                    cx.notify();
                }
            });
        })
        .detach();
    }

    fn kill_pid(&mut self, pid: u32, retry_delete: bool, window: &mut Window, cx: &mut Context<Self>) {
        let ModalKind::Locksmith(st) = &mut self.kind else { return };
        let paths = st.paths.clone();
        st.loading = true;
        st.status = Some(format!("Ending PID {pid}..."));
        cx.notify();
        cx.spawn_in(window, async move |this, cx| {
            let res = cx
                .background_spawn(async move {
                    rf_win::lockers::end(pid)?;
                    std::thread::sleep(std::time::Duration::from_millis(300));
                    Ok::<_, anyhow::Error>(())
                })
                .await;
            let _ = cx.update(|window, cx| {
                match res {
                    Ok(()) if retry_delete => {
                        close(window, cx);
                        crate::status_center::delete(cx, paths, false);
                    }
                    Ok(()) => {
                        let _ = this.update(cx, |m, cx| m.scan_locks(cx));
                    }
                    Err(e) => {
                        let _ = this.update(cx, |m, cx| {
                            if let ModalKind::Locksmith(st) = &mut m.kind {
                                st.loading = false;
                                st.status = Some(format!("Could not end PID {pid}: {e:#}"));
                                cx.notify();
                            }
                        });
                    }
                }
            });
        })
        .detach();
    }

    fn new_resizer(paths: Vec<PathBuf>, window: &mut Window, cx: &mut Context<Self>) -> Self {
        let first = paths.first().cloned();
        let source_dims = first.as_deref().and_then(rf_win::look::decode::dimensions);
        let (def_w, def_h) = source_dims.unwrap_or((1280, 720));
        let width_input = cx.new(|cx| InputState::new(window, cx).placeholder("Width").default_value(def_w.to_string()));
        let height_input = cx.new(|cx| InputState::new(window, cx).placeholder("Height").default_value(def_h.to_string()));
        let w_sub = cx.subscribe_in(&width_input, window, |this, _, ev: &InputEvent, window, cx| {
            if let InputEvent::Change = ev {
                this.sync_height_for_aspect(window, cx);
            }
        });
        Self {
            kind: ModalKind::Resizer(ResizerState {
                paths,
                source_dims,
                preset: ResizePreset::Original,
                format: PictureFormat::Webp,
                quality: 90,
                aspect_lock: true,
                width_input,
                height_input,
                _subs: vec![w_sub],
            }),
            focus: cx.focus_handle(),
        }
    }

    fn sync_height_for_aspect(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let ModalKind::Resizer(st) = &mut self.kind else { return };
        if !st.aspect_lock || st.preset != ResizePreset::Custom {
            return;
        }
        let Some((sw, sh)) = st.source_dims else { return };
        if sw == 0 || sh == 0 {
            return;
        }
        let Ok(w) = st.width_input.read(cx).value().trim().parse::<u32>() else { return };
        if w == 0 {
            return;
        }
        let h = ((w as u64 * sh as u64 + sw as u64 / 2) / sw as u64).max(1);
        st.height_input.update(cx, |s, cx| s.set_value(h.to_string(), window, cx));
    }

    fn run_resize_convert(&mut self, window: &mut Window, cx: &mut Context<Self>) {
        let ModalKind::Resizer(st) = &self.kind else { return };
        let (max_side, exact_dims) = match st.preset {
            ResizePreset::Original => (None, None),
            ResizePreset::Small800 => (Some(800), None),
            ResizePreset::Medium1280 => (Some(1280), None),
            ResizePreset::Large1920 => (Some(1920), None),
            ResizePreset::Custom => {
                let w = st.width_input.read(cx).value().trim().parse::<u32>().unwrap_or(0);
                let h = st.height_input.read(cx).value().trim().parse::<u32>().unwrap_or(0);
                if w > 0 && h > 0 {
                    (None, Some((w, h)))
                } else if w > 0 || h > 0 {
                    (Some(w.max(h)), None)
                } else {
                    (None, None)
                }
            }
        };
        let opts = PictureOptions { quality: st.quality, max_side, metadata: Metadata::Remove, ..PictureOptions::default() };
        let paths = st.paths.clone();
        let fmt = st.format;
        close(window, cx);
        crate::status_center::convert_pictures_resized(cx, paths, fmt, opts, exact_dims);
    }

    fn new_build_cache(root: PathBuf, _window: &mut Window, cx: &mut Context<Self>) -> Self {
        let cancel = Arc::new(AtomicBool::new(false));
        let mut this = Self {
            kind: ModalKind::BuildCache(BuildCacheState {
                root,
                scanning: true,
                cancel,
                entries: Vec::new(),
                selected: Vec::new(),
                status: None,
            }),
            focus: cx.focus_handle(),
        };
        this.start_cache_scan(cx);
        this
    }

    fn start_cache_scan(&mut self, cx: &mut Context<Self>) {
        let ModalKind::BuildCache(st) = &mut self.kind else { return };
        st.scanning = true;
        st.status = None;
        let root = st.root.clone();
        let cancel = st.cancel.clone();
        cx.spawn(async move |this, cx| {
            let entries = cx.background_spawn(async move { rf_win::build_cache::scan(&root, &cancel) }).await;
            let _ = this.update(cx, |m, cx| {
                if let ModalKind::BuildCache(st) = &mut m.kind {
                    st.scanning = false;
                    st.selected = vec![true; entries.len()];
                    st.entries = entries;
                    cx.notify();
                }
            });
        })
        .detach();
    }

    fn clean_selected_caches(&mut self, cx: &mut Context<Self>) {
        let ModalKind::BuildCache(st) = &mut self.kind else { return };
        let chosen: Vec<BuildCacheEntry> = st
            .entries
            .iter()
            .zip(st.selected.iter())
            .filter_map(|(e, &on)| on.then(|| e.clone()))
            .collect();
        if chosen.is_empty() {
            return;
        }
        st.scanning = true;
        st.status = Some(format!("Cleaning {} cache folder(s)...", chosen.len()));
        cx.notify();
        cx.spawn(async move |this, cx| {
            let summary = cx.background_spawn(async move { rf_win::build_cache::clean(&chosen) }).await;
            let _ = this.update(cx, |m, cx| {
                if let ModalKind::BuildCache(st) = &mut m.kind {
                    st.status = Some(format!(
                        "Removed {} cache(s), reclaimed {}",
                        summary.deleted,
                        rf_core::format::size(summary.reclaimed_bytes)
                    ));
                    m.start_cache_scan(cx);
                }
            });
        })
        .detach();
    }

    fn new_workspaces(
        current_tabs: Vec<SavedPaneTab>,
        active_tab: usize,
        on_restore: Rc<dyn Fn(WorkspacePreset, &mut Window, &mut App)>,
        window: &mut Window,
        cx: &mut Context<Self>,
    ) -> Self {
        let name_input = cx.new(|cx| InputState::new(window, cx).placeholder("Workspace preset name (e.g. Rust Dev)"));
        let presets = crate::workspaces_store::load_all();
        Self {
            kind: ModalKind::Workspaces(WorkspacesState {
                name_input,
                presets,
                current_tabs,
                active_tab,
                on_restore,
                status: None,
            }),
            focus: cx.focus_handle(),
        }
    }

    fn save_current_workspace(&mut self, cx: &mut Context<Self>) {
        let ModalKind::Workspaces(st) = &mut self.kind else { return };
        let name = st.name_input.read(cx).value().trim().to_string();
        if name.is_empty() {
            st.status = Some("Enter a preset name first.".into());
            cx.notify();
            return;
        }
        let preset = WorkspacePreset {
            name: name.clone(),
            tabs: st.current_tabs.clone(),
            active: st.active_tab,
            updated_unix_ms: chrono::Utc::now().timestamp_millis(),
        };
        match crate::workspaces_store::upsert(preset) {
            Ok(list) => {
                st.presets = list;
                st.status = Some(format!("Saved workspace \"{name}\"."));
            }
            Err(e) => st.status = Some(format!("Could not save workspace: {e:#}")),
        }
        cx.notify();
    }
}

fn pill_btn(id: impl Into<ElementId>, label: impl Into<SharedString>, active: bool, p: &Palette) -> Stateful<Div> {
    div()
        .id(id)
        .h(px(32.))
        .px_3()
        .flex()
        .items_center()
        .justify_center()
        .rounded(theme::RADIUS_SM)
        .text_xs()
        .font_weight(FontWeight::MEDIUM)
        .cursor_pointer()
        .border_1()
        .when(active, |d| d.bg(p.accent).border_color(p.accent).text_color(p.accent_text))
        .when(!active, |d| d.bg(p.hover).border_color(p.border).text_color(p.text).hover(|s| s.bg(p.pressed)))
        .child(label.into())
}

impl Render for PowerToysModal {
    fn render(&mut self, window: &mut Window, cx: &mut Context<Self>) -> impl IntoElement {
        let p = Palette::for_window(window);
        let mono = theme::mono_font(cx);
        let heading = theme::heading_font(cx);

        let body: AnyElement = match &self.kind {
            ModalKind::Locksmith(st) => {
                let target_label = match st.paths.as_slice() {
                    [one] => one.file_name().map(|n| n.to_string_lossy().into_owned()).unwrap_or_else(|| one.display().to_string()),
                    many => format!("{} selected items", many.len()),
                };
                v_flex()
                    .w(px(580.))
                    .max_h(px(520.))
                    .gap_3()
                    .p_4()
                    .child(
                        h_flex()
                            .justify_between()
                            .items_center()
                            .child(
                                h_flex()
                                    .gap_2()
                                    .items_center()
                                    .child(Icon::new(L::Lock).size(px(18.)).text_color(p.accent))
                                    .child(div().text_lg().font_family(heading).font_weight(FontWeight::SEMIBOLD).child("File Locksmith")),
                            )
                            .child(div().text_xs().text_color(p.text_secondary).child(target_label)),
                    )
                    .child(
                        v_flex()
                            .id("pt-lock-scroll")
                            .flex_1()
                            .min_h(px(200.))
                            .max_h(px(320.))
                            .overflow_y_scroll()
                            .gap_1p5()
                            .when(st.loading, |d| {
                                d.child(div().p_4().text_sm().text_color(p.text_secondary).child("Checking Windows Restart Manager locks…"))
                            })
                            .when(!st.loading && st.rows.is_empty(), |d| {
                                d.child(div().p_4().text_sm().text_color(p.text_secondary).child("No locking processes found."))
                            })
                            .children(st.rows.iter().enumerate().map(|(i, row)| {
                                let pid = row.locker.pid;
                                let path_text = row.exe_path.clone().unwrap_or_else(|| "System / background service".into());
                                h_flex()
                                    .id(("lock-row", i))
                                    .p_2p5()
                                    .gap_3()
                                    .items_center()
                                    .rounded(theme::RADIUS_SM)
                                    .bg(p.content_bg)
                                    .border_1()
                                    .border_color(p.border)
                                    .child(
                                        v_flex()
                                            .flex_1()
                                            .min_w_0()
                                            .gap_0p5()
                                            .child(
                                                h_flex()
                                                    .gap_2()
                                                    .items_center()
                                                    .child(div().text_sm().font_weight(FontWeight::MEDIUM).child(row.locker.name.clone()))
                                                    .child(div().text_xs().font_family(mono.clone()).text_color(p.text_tertiary).child(format!("PID {pid}"))),
                                            )
                                            .child(div().text_xs().font_family(mono.clone()).text_color(p.text_secondary).truncate().child(path_text)),
                                    )
                                    .when(row.closable, |d| {
                                        d.child(
                                            pill_btn(("end-pid", i), "End Process", false, &p)
                                                .on_click(cx.listener(move |this, _, window, cx| this.kill_pid(pid, false, window, cx))),
                                        )
                                        .when(st.allow_retry_delete, |d| {
                                            d.child(
                                                pill_btn(("retry-pid", i), "End & Retry", true, &p)
                                                    .on_click(cx.listener(move |this, _, window, cx| this.kill_pid(pid, true, window, cx))),
                                            )
                                        })
                                    })
                            })),
                    )
                    .children(st.status.as_ref().map(|s| div().text_xs().text_color(p.text_secondary).child(s.clone())))
                    .child(
                        h_flex()
                            .justify_end()
                            .gap_2()
                            .child(pill_btn("lock-refresh", "Refresh", false, &p).on_click(cx.listener(|this, _, _, cx| this.scan_locks(cx))))
                            .child(pill_btn("lock-close", "Close", false, &p).on_click(|_, window, cx| close(window, cx))),
                    )
                    .into_any_element()
            }
            ModalKind::Resizer(st) => {
                let formats = [
                    PictureFormat::Webp,
                    PictureFormat::Png,
                    PictureFormat::Jpeg,
                    PictureFormat::Avif,
                    PictureFormat::Jxl,
                ];
                let qualities = [60u8, 75, 85, 90, 95, 100];
                v_flex()
                    .w(px(540.))
                    .gap_3p5()
                    .p_4()
                    .child(
                        h_flex()
                            .justify_between()
                            .items_center()
                            .child(
                                h_flex()
                                    .gap_2()
                                    .items_center()
                                    .child(Icon::new(L::Image).size(px(18.)).text_color(p.accent))
                                    .child(div().text_lg().font_family(heading).font_weight(FontWeight::SEMIBOLD).child("Image Resizer & Batch Converter")),
                            )
                            .child(div().text_xs().text_color(p.text_secondary).child(format!("{} image(s)", st.paths.len()))),
                    )
                    .child(
                        v_flex()
                            .gap_1p5()
                            .child(div().text_xs().text_color(p.text_secondary).child("Dimensions"))
                            .child(
                                h_flex()
                                    .flex_wrap()
                                    .gap_1p5()
                                    .child(pill_btn("rs-orig", "Original", st.preset == ResizePreset::Original, &p).on_click(cx.listener(|this, _, _, cx| {
                                        if let ModalKind::Resizer(st) = &mut this.kind { st.preset = ResizePreset::Original; cx.notify(); }
                                    })))
                                    .child(pill_btn("rs-800", "Small 800px", st.preset == ResizePreset::Small800, &p).on_click(cx.listener(|this, _, _, cx| {
                                        if let ModalKind::Resizer(st) = &mut this.kind { st.preset = ResizePreset::Small800; cx.notify(); }
                                    })))
                                    .child(pill_btn("rs-1280", "Medium 1280px", st.preset == ResizePreset::Medium1280, &p).on_click(cx.listener(|this, _, _, cx| {
                                        if let ModalKind::Resizer(st) = &mut this.kind { st.preset = ResizePreset::Medium1280; cx.notify(); }
                                    })))
                                    .child(pill_btn("rs-1920", "Large 1920px", st.preset == ResizePreset::Large1920, &p).on_click(cx.listener(|this, _, _, cx| {
                                        if let ModalKind::Resizer(st) = &mut this.kind { st.preset = ResizePreset::Large1920; cx.notify(); }
                                    })))
                                    .child(pill_btn("rs-custom", "Custom", st.preset == ResizePreset::Custom, &p).on_click(cx.listener(|this, _, _, cx| {
                                        if let ModalKind::Resizer(st) = &mut this.kind { st.preset = ResizePreset::Custom; cx.notify(); }
                                    }))),
                            ),
                    )
                    .when(st.preset == ResizePreset::Custom, |d| {
                        d.child(
                            h_flex()
                                .gap_2()
                                .items_center()
                                .child(div().w(px(110.)).child(crate::text_menu::input(&st.width_input)))
                                .child(div().text_xs().text_color(p.text_secondary).child("×"))
                                .child(div().w(px(110.)).child(crate::text_menu::input(&st.height_input)))
                                .child(pill_btn("rs-lock", if st.aspect_lock { "Aspect: Locked" } else { "Aspect: Free" }, st.aspect_lock, &p).on_click(cx.listener(|this, _, window, cx| {
                                    if let ModalKind::Resizer(st) = &mut this.kind {
                                        st.aspect_lock = !st.aspect_lock;
                                        if st.aspect_lock { this.sync_height_for_aspect(window, cx); }
                                        cx.notify();
                                    }
                                }))),
                        )
                    })
                    .child(
                        v_flex()
                            .gap_1p5()
                            .child(div().text_xs().text_color(p.text_secondary).child("Output Format"))
                            .child(h_flex().gap_1p5().children(formats.into_iter().enumerate().map(|(i, fmt)| {
                                pill_btn(("fmt", i), fmt.label(), st.format == fmt, &p).on_click(cx.listener(move |this, _, _, cx| {
                                    if let ModalKind::Resizer(st) = &mut this.kind { st.format = fmt; cx.notify(); }
                                }))
                            }))),
                    )
                    .when(st.format.lossy(), |d| {
                        d.child(
                            v_flex()
                                .gap_1p5()
                                .child(div().text_xs().text_color(p.text_secondary).child("Quality"))
                                .child(h_flex().gap_1p5().children(qualities.into_iter().map(|q| {
                                    pill_btn(("q", q as usize), format!("{q}%"), st.quality == q, &p).on_click(cx.listener(move |this, _, _, cx| {
                                        if let ModalKind::Resizer(st) = &mut this.kind { st.quality = q; cx.notify(); }
                                    }))
                                }))),
                        )
                    })
                    .child(
                        h_flex()
                            .justify_end()
                            .gap_2()
                            .pt_1()
                            .child(pill_btn("rs-cancel", "Cancel", false, &p).on_click(|_, window, cx| close(window, cx)))
                            .child(pill_btn("rs-go", "Convert & Resize", true, &p).on_click(cx.listener(|this, _, window, cx| this.run_resize_convert(window, cx)))),
                    )
                    .into_any_element()
            }
            ModalKind::BuildCache(st) => {
                let total_selected: u64 = st
                    .entries
                    .iter()
                    .zip(st.selected.iter())
                    .filter(|(_, on)| **on)
                    .map(|(e, _)| e.bytes)
                    .sum();
                v_flex()
                    .w(px(640.))
                    .max_h(px(540.))
                    .gap_3()
                    .p_4()
                    .child(
                        h_flex()
                            .justify_between()
                            .items_center()
                            .child(
                                h_flex()
                                    .gap_2()
                                    .items_center()
                                    .child(Icon::new(L::HardDrive).size(px(18.)).text_color(p.accent))
                                    .child(div().text_lg().font_family(heading).font_weight(FontWeight::SEMIBOLD).child("Build Cache Scanner")),
                            )
                            .child(div().text_xs().font_family(mono.clone()).text_color(p.text_secondary).truncate().child(st.root.display().to_string())),
                    )
                    .child(
                        v_flex()
                            .id("pt-cache-scroll")
                            .flex_1()
                            .min_h(px(220.))
                            .max_h(px(340.))
                            .overflow_y_scroll()
                            .gap_1()
                            .when(st.scanning, |d| {
                                d.child(div().p_4().text_sm().text_color(p.text_secondary).child("Scanning target, node_modules, .venv, and __pycache__ folders…"))
                            })
                            .when(!st.scanning && st.entries.is_empty(), |d| {
                                d.child(div().p_4().text_sm().text_color(p.text_secondary).child("No regenerable developer caches found here."))
                            })
                            .children(st.entries.iter().enumerate().map(|(i, e)| {
                                let checked = st.selected.get(i).copied().unwrap_or(false);
                                h_flex()
                                    .id(("cache-row", i))
                                    .px_2p5()
                                    .py_2()
                                    .gap_2p5()
                                    .items_center()
                                    .rounded(theme::RADIUS_SM)
                                    .bg(p.content_bg)
                                    .border_1()
                                    .border_color(if checked { p.accent.opacity(0.6) } else { p.border })
                                    .cursor_pointer()
                                    .on_click(cx.listener(move |this, _, _, cx| {
                                        if let ModalKind::BuildCache(st) = &mut this.kind
                                            && let Some(slot) = st.selected.get_mut(i)
                                        {
                                            *slot = !*slot;
                                            cx.notify();
                                        }
                                    }))
                                    .child(Icon::new(if checked { L::SquareCheck } else { L::Square }).size(px(15.)).text_color(if checked { p.accent } else { p.text_tertiary }))
                                    .child(div().text_xs().px_1p5().py_0p5().rounded(px(4.)).bg(p.hover).text_color(p.text).child(e.kind.label()))
                                    .child(div().flex_1().min_w_0().text_xs().font_family(mono.clone()).truncate().child(e.path.display().to_string()))
                                    .child(div().text_xs().font_family(mono.clone()).text_color(p.text_secondary).child(rf_core::format::size(e.bytes)))
                            })),
                    )
                    .children(st.status.as_ref().map(|s| div().text_xs().text_color(p.accent).child(s.clone())))
                    .child(
                        h_flex()
                            .justify_between()
                            .items_center()
                            .child(div().text_xs().font_family(mono).text_color(p.text_secondary).child(format!("Reclaimable: {}", rf_core::format::size(total_selected))))
                            .child(
                                h_flex()
                                    .gap_2()
                                    .child(pill_btn("bc-rescan", "Rescan", false, &p).on_click(cx.listener(|this, _, _, cx| this.start_cache_scan(cx))))
                                    .when(!st.scanning && total_selected > 0, |d| {
                                        d.child(pill_btn("bc-clean", "Clean Cache", true, &p).on_click(cx.listener(|this, _, _, cx| this.clean_selected_caches(cx))))
                                    })
                                    .child(pill_btn("bc-close", "Close", false, &p).on_click(|_, window, cx| close(window, cx))),
                            ),
                    )
                    .into_any_element()
            }
            ModalKind::Workspaces(st) => {
                v_flex()
                    .w(px(560.))
                    .max_h(px(520.))
                    .gap_3()
                    .p_4()
                    .child(
                        h_flex()
                            .gap_2()
                            .items_center()
                            .child(Icon::new(L::Layers).size(px(18.)).text_color(p.accent))
                            .child(div().text_lg().font_family(heading).font_weight(FontWeight::SEMIBOLD).child("Saved Workspaces")),
                    )
                    .child(
                        h_flex()
                            .gap_2()
                            .items_center()
                            .child(div().flex_1().child(crate::text_menu::input(&st.name_input)))
                            .child(pill_btn("ws-save", "Save Current", true, &p).on_click(cx.listener(|this, _, _, cx| this.save_current_workspace(cx)))),
                    )
                    .child(
                        v_flex()
                            .id("pt-ws-scroll")
                            .flex_1()
                            .min_h(px(180.))
                            .max_h(px(300.))
                            .overflow_y_scroll()
                            .gap_1p5()
                            .when(st.presets.is_empty(), |d| {
                                d.child(div().p_4().text_sm().text_color(p.text_secondary).child("No saved workspace presets yet."))
                            })
                            .children(st.presets.iter().enumerate().map(|(i, preset)| {
                                let p_clone = preset.clone();
                                let p_del = preset.name.clone();
                                let cb = st.on_restore.clone();
                                h_flex()
                                    .id(("ws-row", i))
                                    .px_3()
                                    .py_2()
                                    .gap_2()
                                    .items_center()
                                    .rounded(theme::RADIUS_SM)
                                    .bg(p.content_bg)
                                    .border_1()
                                    .border_color(p.border)
                                    .child(
                                        v_flex()
                                            .flex_1()
                                            .min_w_0()
                                            .child(div().text_sm().font_weight(FontWeight::MEDIUM).child(preset.name.clone()))
                                            .child(div().text_xs().text_color(p.text_secondary).child(format!("{} tab(s)", preset.tabs.len()))),
                                    )
                                    .child(pill_btn(("ws-open", i), "Restore", true, &p).on_click(move |_, window, cx| {
                                        let preset = p_clone.clone();
                                        let cb = cb.clone();
                                        close(window, cx);
                                        cb(preset, window, cx);
                                    }))
                                    .child(pill_btn(("ws-del", i), "Delete", false, &p).on_click(cx.listener(move |this, _, _, cx| {
                                        if let ModalKind::Workspaces(st) = &mut this.kind {
                                            if let Ok(list) = crate::workspaces_store::delete(&p_del) {
                                                st.presets = list;
                                                cx.notify();
                                            }
                                        }
                                    })))
                            })),
                    )
                    .children(st.status.as_ref().map(|s| div().text_xs().text_color(p.text_secondary).child(s.clone())))
                    .child(h_flex().justify_end().child(pill_btn("ws-close", "Close", false, &p).on_click(|_, window, cx| close(window, cx))))
                    .into_any_element()
            }
        };

        div()
            .id("powertoys-modal-layer")
            .absolute()
            .inset_0()
            .flex()
            .items_center()
            .justify_center()
            .bg(hsla(0., 0., 0., 0.35))
            .occlude()
            .track_focus(&self.focus)
            .on_mouse_down(MouseButton::Left, cx.listener(|_, _, window, cx| close(window, cx)))
            .capture_key_down(cx.listener(|this, ev: &KeyDownEvent, window, cx| {
                if ev.keystroke.key == "escape" {
                    if let ModalKind::BuildCache(st) = &this.kind {
                        st.cancel.store(true, Ordering::Relaxed);
                    }
                    cx.stop_propagation();
                    close(window, cx);
                }
            }))
            .child(
                v_flex()
                    .id("powertoys-modal-card")
                    .rounded(theme::RADIUS)
                    .bg(p.card_bg)
                    .border_1()
                    .border_color(p.border)
                    .shadow_lg()
                    .text_color(p.text)
                    .on_mouse_down(MouseButton::Left, |_, _, cx| cx.stop_propagation())
                    .child(body),
            )
    }
}

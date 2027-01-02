#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

mod nearby;

use tauri::{
    menu::{Menu, MenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    AppHandle, Manager, WindowEvent,
};

fn restore(app: &AppHandle) {
    if let Some(window) = app.get_webview_window("main") {
        let _ = window.unminimize();
        let _ = window.show();
        let _ = window.set_focus();
    }
}

fn main() {
    tauri::Builder::default()
        .manage(nearby::State::default())
        .invoke_handler(tauri::generate_handler![
            nearby::nearby_list,
            nearby::nearby_stop,
            nearby::nearby_check
        ])
        .setup(|app| {
            let open = MenuItem::with_id(app, "open", "Open Fling", true, None::<&str>)?;
            let quit = MenuItem::with_id(app, "quit", "Quit Fling", true, None::<&str>)?;
            let menu = Menu::with_items(app, &[&open, &quit])?;
            let icon = app
                .default_window_icon()
                .ok_or("Missing Fling icon")?
                .clone();

            TrayIconBuilder::new()
                .icon(icon)
                .tooltip("Fling")
                .menu(&menu)
                .show_menu_on_left_click(false)
                .on_menu_event(|app, event| match event.id.as_ref() {
                    "open" => restore(app),
                    "quit" => app.exit(0),
                    _ => {}
                })
                .on_tray_icon_event(|tray, event| {
                    if let TrayIconEvent::Click {
                        button: MouseButton::Left,
                        button_state: MouseButtonState::Up,
                        ..
                    } = event
                    {
                        restore(tray.app_handle());
                    }
                })
                .build(app)?;
            Ok(())
        })
        .on_window_event(|window, event| {
            if let WindowEvent::CloseRequested { api, .. } = event {
                if window.hide().is_ok() {
                    nearby::nearby_stop(window.state());
                    api.prevent_close();
                }
            }
        })
        .run(tauri::generate_context!())
        .expect("Fling failed to start");
}

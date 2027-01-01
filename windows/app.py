"""Enco Pod for Windows. Launch normally, or with --tray for sign-in."""

import ctypes
import os
import queue
import subprocess
import sys
import threading
import time
import winreg
from ctypes import wintypes as w
from pathlib import Path

import comtypes
from PySide6.QtCore import QAbstractNativeEventFilter, QSettings, Qt, QTimer
from PySide6.QtWidgets import (
    QApplication,
    QFrame,
    QLayout,
    QMenu,
    QMessageBox,
    QScrollArea,
    QSlider,
    QStackedWidget,
    QSystemTrayIcon,
    QWidget,
)

import audio
import winlink
from design import (
    Hero,
    active,
    animation,
    app_icon,
    box,
    button,
    card,
    combo,
    icon,
    label,
    theme,
)
from equalizer import PresetDialog, curve_label
from link import Monitor, Status
from protocol import (
    ACTIONS,
    AVAILABLE,
    FUNCTIONS,
    MODEL_ID,
    NOISE,
    PRESETS,
    Report,
)

REGISTRY = r"Software\Microsoft\Windows\CurrentVersion\Run"
HOTKEYS = {10: "E", 11: "N", 12: "G"}
CAPTIONS = {10: "Enco Pod", 11: "Noise control", 12: "Game mode"}
user = ctypes.windll.user32
kernel = ctypes.WinDLL("kernel32", use_last_error=True)
kernel.CreateEventW.restype = w.HANDLE
kernel.SetEvent.argtypes = (w.HANDLE,)
kernel.WaitForSingleObject.argtypes = (w.HANDLE, w.DWORD)
kernel.CloseHandle.argtypes = (w.HANDLE,)


class Shortcuts(QAbstractNativeEventFilter):
    def __init__(self, callback):
        super().__init__()
        self.callback = callback
        self.keys = set()

    def enable(self, enabled):
        for code in self.keys:
            user.UnregisterHotKey(None, code)
        self.keys.clear()
        if enabled:
            for code, key in HOTKEYS.items():
                if user.RegisterHotKey(None, code, 0x4003, ord(key)):
                    self.keys.add(code)
        return [
            key for code, key in HOTKEYS.items() if enabled and code not in self.keys
        ]

    def nativeEventFilter(self, event_type, message):
        if event_type == b"windows_dispatcher_MSG":
            msg = w.MSG.from_address(int(message))
            if msg.message == 0x312 and msg.wParam in self.keys:
                self.callback(msg.wParam)
                return True, 0
        return False, 0


def startup(enabled=None):
    with winreg.OpenKey(
        winreg.HKEY_CURRENT_USER,
        REGISTRY,
        0,
        winreg.KEY_READ if enabled is None else winreg.KEY_SET_VALUE,
    ) as key:
        if enabled is None:
            try:
                return bool(winreg.QueryValueEx(key, "EncoPod")[0])
            except FileNotFoundError:
                return False
        if enabled:
            cmd = (
                [sys.executable]
                if getattr(sys, "frozen", False)
                else [
                    str(Path(sys.executable).with_name("pythonw.exe")),
                    str(Path(__file__).resolve()),
                ]
            )
            winreg.SetValueEx(
                key,
                "EncoPod",
                0,
                winreg.REG_SZ,
                subprocess.list2cmdline([*cmd, "--tray"]),
            )
        else:
            winreg.DeleteValue(key, "EncoPod")


def pill(items, callback):
    panel = QFrame()
    panel.setObjectName("tray")
    buttons = {}
    row = box(panel, horizontal=True, gap=1, margin=4)
    for code, title in items.items():
        b = button(title, lambda c=code: callback(c), kind="mode")
        row.addWidget(b, 1 if len(title) < 9 else 2)
        buttons[code] = b
    return panel, buttons


def position(window, offset=0):
    g = window.screen().availableGeometry()
    window.move(
        max(g.left(), g.right() - window.width() - 14),
        max(g.top(), g.bottom() - window.height() - 14 - offset),
    )


class Glass(QFrame):
    def __init__(self):
        super().__init__(
            None, Qt.FramelessWindowHint | Qt.Tool | Qt.WindowStaysOnTopHint
        )
        self.setAttribute(Qt.WA_TranslucentBackground)
        self.shell = QFrame()
        self.shell.setObjectName("shell")
        box(self).addWidget(self.shell)


class Arrival(Glass):
    def __init__(self, open_window, cycle):
        super().__init__()
        self.setWindowTitle("Enco Pod · Connected")
        self.setAttribute(Qt.WA_ShowWithoutActivating)
        self.setWindowFlag(Qt.WindowDoesNotAcceptFocus)
        self.setFixedWidth(358)
        self.hero = Hero(True)
        body = box(self.shell, margin=10)
        body.addWidget(self.hero)
        row = box(horizontal=True)
        self.cycle = button("Next mode", cycle, "sound")
        row.addWidget(self.cycle)
        open_button = button("Open Enco Pod", open_window, "arrow")
        active(open_button, True)
        row.addWidget(open_button)
        row.addWidget(button("", self.hide, "close", "tool", "Dismiss"))
        body.addLayout(row)
        self.timer = QTimer(self, singleShot=True)
        self.timer.timeout.connect(self.hide)

    def present(self):
        self.adjustSize()
        position(self)
        self.show()
        animation(self)
        self.timer.start(6500)


class Flyout(Glass):
    def __init__(self, monitor, offline_test=False):
        super().__init__()
        self.monitor = monitor
        self.test = offline_test
        self.setWindowTitle("Enco Pod · 0.1.6 beta")
        self.setAccessibleName("Enco Pod earbud controls")
        self.prefs = QSettings("EncoPod", "Windows")
        if not self.test:
            self.monitor.selected = self.prefs.value("device", "", type=str)
        self.state = Status()
        self.info = Report()
        self.link = ""
        self.ringing = self.busy = False
        self.previous = {}
        self.using_buds = False
        self.touches = None
        self.touch_fields = {}
        self.editor = None
        self.tray = None
        self.shortcuts = Shortcuts(self.hotkey)
        self.popup = Arrival(self.reveal, self.cycle)
        self.setFixedSize(
            min(396, self.screen().availableGeometry().width() - 16),
            min(708, self.screen().availableGeometry().height() - 32),
        )
        main = box(self.shell, margin=14, gap=10)
        title = box(horizontal=True, gap=2)
        mark = label("")
        mark.setPixmap(app_icon().pixmap(30, 30))
        title.addWidget(mark)
        title.addSpacing(6)
        title.addWidget(label("Enco Pod", "title"), 1)
        self.devices = button(
            "Devices", self.pick_device, "link", "style", "Choose headphones"
        )
        title.addWidget(self.devices)
        title.addWidget(button("", self.refresh, "refresh", "tool", "Refresh readings"))
        title.addWidget(button("", self.hide_flyout, "close", "tool", "Hide in tray"))
        main.addLayout(title)
        self.stack = QStackedWidget()
        main.addWidget(self.stack, 1)
        self.home()
        self.audio_page()
        self.settings()
        nav = QFrame()
        nav.setObjectName("tray")
        row = box(nav, horizontal=True, gap=2, margin=4)
        self.tabs = []
        for i, (name, glyph) in enumerate(
            (("My buds", "sound"), ("Audio", "windows"), ("Setup", "slider"))
        ):
            b = button(name, lambda i=i: self.tab(i), glyph, "nav")
            row.addWidget(b, 1)
            self.tabs.append(b)
        main.addWidget(nav)
        self.toast = label("", "toast", wrap=True)
        self.toast.setParent(self.shell)
        self.toast.hide()
        self.toast_timer = QTimer(self, singleShot=True)
        self.toast_timer.timeout.connect(self.toast.hide)
        self.tab(0)
        self.update_status(Status())
        if not self.test:
            self.install_tray()
            QApplication.instance().installNativeEventFilter(self.shortcuts)
            self.register_keys()
            self.timer = QTimer(self)
            self.timer.timeout.connect(self.pump)
            self.timer.start(160)
            self.volume_timer = QTimer(self)
            self.volume_timer.timeout.connect(self.volume_read)
            self.volume_timer.start(1400)
            self.route_timer = QTimer(self)
            self.route_timer.timeout.connect(self.remember_route)
            self.route_timer.start(2200)

    def pref(self, key):
        return self.prefs.value(key, key == "popup", type=bool)

    def page(self):
        scroll = QScrollArea()
        scroll.setWidgetResizable(True)
        scroll.setHorizontalScrollBarPolicy(Qt.ScrollBarAlwaysOff)
        scroll.setFrameShape(QFrame.NoFrame)
        content = QWidget()
        scroll.setWidget(content)
        self.stack.addWidget(scroll)
        layout = box(content, gap=10)
        layout.setAlignment(Qt.AlignTop)
        layout.setSizeConstraint(QLayout.SetMinAndMaxSize)
        layout.setContentsMargins(0, 0, 2, 0)
        return layout

    def tab(self, index):
        self.stack.setCurrentIndex(index)
        for i, b in enumerate(self.tabs):
            active(b, index == i)
        if index == 1:
            self.update_audio()
        else:
            self.monitor.audio_watch = None

    def home(self):
        page = self.page()
        self.hero = Hero()
        page.addWidget(self.hero)
        self.intro, detail = card()
        self.connection_title = label("", "heading")
        self.connection_hint = label("", "small", True)
        detail.addWidget(self.connection_title)
        detail.addWidget(self.connection_hint)
        self.connection_action = button(
            "Open Bluetooth settings", self.connection_clicked, "link"
        )
        active(self.connection_action, True)
        detail.addWidget(self.connection_action)
        page.addWidget(self.intro)
        self.sound, layout = card()
        layout.addWidget(label("Noise control", "heading"))
        self.noise_panel, self.noise = pill(
            NOISE, lambda value: self.change("noise", value)
        )
        layout.addWidget(self.noise_panel)
        self.hardware = {}
        for key, title, glyph in (
            ("game", "Game mode", "game"),
            ("dual", "Dual connection", "dual"),
        ):
            row = box(horizontal=True, gap=9)
            symbol = label("")
            symbol.setPixmap(icon(glyph).pixmap(20, 20))
            row.addWidget(symbol)
            row.addWidget(label(title), 1)
            control = button("", lambda name=key: self.toggle(name), title=title)
            control.setMinimumWidth(73)
            self.hardware[key] = control
            row.addWidget(control)
            layout.addLayout(row)
        self.peers = label("", "small", True)
        layout.addWidget(self.peers)
        row = box(horizontal=True)
        row.addWidget(label("Enco Master EQ"))
        self.presets = combo(PRESETS, lambda v: self.change("eq", v))
        self.presets.setAccessibleName("Enco Master EQ")
        row.addWidget(self.presets, 1)
        layout.addLayout(row)
        self.custom = button("Custom equalizer", self.edit_preset, "slider")
        page.addWidget(self.sound)
        page.addWidget(self.custom)
        self.found = button("Ring both earbuds", self.ring, "radar")
        page.addWidget(self.found)
        self.touch_card, self.mapping = card()
        self.mapping.addWidget(label("Touch controls", "heading"))
        self.hold = combo(
            {
                5: "ANC + Transparency",
                3: "ANC + Off",
                6: "Off + Transparency",
                7: "ANC + Off + Transparency",
                1: "ANC only",
                2: "Off only",
                4: "Transparency only",
            },
            lambda v: self.change("hold", v),
        )
        self.hold.setAccessibleName("Hold to cycle")
        self.hold_caption = label("Hold to cycle", "small")
        self.mapping.addWidget(self.hold_caption)
        self.mapping.addWidget(self.hold)
        self.assignments = QWidget()
        self.assignment_rows = box(self.assignments)
        self.mapping.addWidget(self.assignments)
        page.addWidget(self.touch_card)
        self.details = label("", "small", True)
        page.addWidget(self.details)

    def audio_page(self):
        page = self.page()
        panel, layout = card()
        layout.addWidget(label("Windows audio", "title"))
        self.current_route = label("", "small", True)
        self.current_route.setTextFormat(Qt.PlainText)
        layout.addWidget(self.current_route)
        self.level = label("")
        layout.addWidget(self.level)
        self.volume = QSlider(Qt.Horizontal)
        self.volume.setRange(0, 100)
        self.volume.setAccessibleName("Earbuds volume")
        self.volume.valueChanged.connect(self.volume_change)
        layout.addWidget(self.volume)
        page.addWidget(panel)
        self.sleep_timer = QTimer(self, singleShot=True)
        self.sleep_timer.setTimerType(Qt.PreciseTimer)
        self.sleep_timer.timeout.connect(self.sleep_expired)
        self.sleep_cancel = threading.Event()
        panel, layout = card()
        layout.addWidget(label("Media sleep timer", "heading"))
        self.sleep_hint = label(
            "Pause supported players on this output.", "small", True
        )
        layout.addWidget(self.sleep_hint)
        row = box(horizontal=True, gap=6)
        self.sleep_length = combo(
            {n: f"{n} min" for n in (5, 10, 15, 30, 45, 60, 90, 120, 180)},
            lambda _: None,
        )
        self.sleep_length.setCurrentIndex(self.sleep_length.findData(30))
        self.sleep_length.setAccessibleName("Minutes until pause")
        self.sleep_toggle = button("Start timer", self.toggle_sleep)
        self.sleep_more = button(
            "+10 min", lambda: self.schedule_sleep(self.sleep_end + 600)
        )
        self.sleep_more.hide()
        row.addWidget(self.sleep_length, 1)
        row.addWidget(self.sleep_more, 1)
        row.addWidget(self.sleep_toggle, 1)
        layout.addLayout(row)
        page.addWidget(panel)
        panel, layout = card()
        layout.addWidget(label("Audio profiles", "heading"))
        layout.addWidget(
            label(
                "Change Windows playback and microphone defaults for music and calls. Apps with their own device selection can override these defaults.",
                "small",
                True,
            )
        )
        layout.addWidget(label("Music microphone", "caption"))
        self.mic = combo({}, lambda _: None)
        self.mic.setAccessibleName("Microphone preference for music")
        layout.addWidget(self.mic)
        self.music = button(
            "Music  ·  Selected microphone", lambda: self.route(False), "sound"
        )
        self.mic.currentIndexChanged.connect(self.update_music_label)
        self.calls = button(
            "Calls  ·  Device microphone", lambda: self.route(True), "link"
        )
        self.undo = button("Restore previous defaults", self.restore)
        for wgt in (self.music, self.calls, self.undo):
            layout.addWidget(wgt)
        layout.addWidget(
            label(
                "For stereo, use the PC mic and close any app still using the earbud mic. Windows chooses the Bluetooth profile.",
                "small",
                True,
            )
        )
        page.addWidget(panel)
        page.addWidget(
            button(
                "Windows Sound settings", lambda: self.open_settings("sound"), "arrow"
            )
        )

    def settings(self):
        page = self.page()
        panel, layout = card()
        layout.addWidget(label("Tray preferences", "title"))
        self.options = {}
        for key, name in (
            ("popup", "Connection card"),
            ("pause", "Pause on disconnect"),
            ("keys", "Global shortcuts"),
            ("startup", "Start with Windows"),
        ):
            row = box(horizontal=True)
            row.addWidget(label(name), 1)
            control = button("", lambda key=key: self.preference(key), title=name)
            self.options[key] = control
            control.setMinimumWidth(65)
            row.addWidget(control)
            layout.addLayout(row)
            try:
                enabled = startup() if key == "startup" else self.pref(key)
            except OSError:
                enabled = False
            self.update_button(control, enabled)
        layout.addWidget(
            label(
                "Auto-pause asks the current player to pause when your selected default output disconnects.",
                "small",
                True,
            )
        )
        page.addWidget(panel)
        panel, layout = card()
        layout.addWidget(label("Keyboard", "heading"))
        for code, key in HOTKEYS.items():
            row = box(horizontal=True)
            row.addWidget(label(CAPTIONS[code]), 1)
            row.addWidget(label(f"Ctrl + Alt + {key}", "small"))
            layout.addLayout(row)
        self.key_status = label("", "small", True)
        layout.addWidget(self.key_status)
        page.addWidget(panel)
        page.addWidget(label("Enco Pod  ·  1.4     /     Windows", "caption"))
        page.addWidget(
            label(
                "Open Devices to choose a pair or a Windows output. Noise and Game shortcuts require Enco Buds3 Pro+. Choices stay on this PC.",
                "small",
                True,
            )
        )
        page.addWidget(button("Quit Enco Pod", QApplication.quit))

    def message(self, text):
        if not self.isVisible() and self.tray:
            self.tray.showMessage("Enco Pod", text, QSystemTrayIcon.NoIcon, 2800)
            return
        self.toast.setText(text)
        width = self.shell.width() - 36
        height = self.toast.heightForWidth(width) + 4
        self.toast.setGeometry(18, self.shell.height() - 74 - height, width, height)
        self.toast.raise_()
        self.toast.show()
        self.toast_timer.start(3200)

    def open_settings(self, name):
        try:
            os.startfile("ms-settings:" + name)
        except OSError:
            self.message("Open Windows Settings manually.")

    def bluetooth(self):
        self.open_settings("bluetooth")

    def connection_clicked(self):
        if self.state.connected:
            self.tab(1)
        else:
            self.pick_device()

    def device_menu(self):
        menu = QMenu(self)

        def choice(title, key):
            # An ampersand in a Bluetooth name is literal, not a keyboard shortcut.
            title = "".join(c if c.isprintable() else " " for c in title)
            title = menu.fontMetrics().elidedText(title, Qt.ElideMiddle, 290)
            item = menu.addAction(title.replace("&", "&&"))
            item.setData(key)
            item.setCheckable(True)
            item.setChecked(key == self.monitor.selected)
            item.triggered.connect(lambda: self.choose_device(key))

        choice("Automatic", "")
        menu.addSeparator()
        menu.addAction("Paired Bluetooth audio").setEnabled(False)
        try:
            pairs = winlink.paired_audio()
        except OSError:
            pairs = []
        for device in pairs:
            name = device.name
            if sum(d.name.casefold() == name.casefold() for d in pairs) > 1:
                name += f" · {device.address & 0xFFFF:04X}"
            choice(name + ("  ·  Connected" if device.connected else ""), device.key)
        menu.addAction("Pair in Bluetooth settings", self.bluetooth)
        menu.addSeparator()
        menu.addAction("Windows outputs  ·  Audio only").setEnabled(False)
        try:
            outputs = [p for p in audio.routes() if not p.capture]
            for i, port in enumerate(outputs):
                name = port.name
                if sum(p.name == name for p in outputs) > 1:
                    name += f" · {i + 1}"
                choice(name, "out:" + port.id)
        except audio.ERRORS:
            pass
        menu.addAction("Windows Sound settings", lambda: self.open_settings("sound"))
        return menu

    def pick_device(self):
        menu = self.device_menu()
        menu.exec(self.devices.mapToGlobal(self.devices.rect().bottomLeft()))
        menu.deleteLater()

    def choose_device(self, key):
        if self.busy or self.ringing:
            self.message("Finish the current change or stop the chime first.")
        elif self.monitor.selected != key:
            self.prefs.setValue("device", key)
            self.monitor.choose(key)
            self.update_status(Status(choice=key))

    def refresh(self):
        self.monitor.request("refresh")
        if self.stack.currentIndex() == 1:
            self.update_audio()
        self.message(
            "Checking the connection…"
            if self.state.connected
            else "Waiting for a Bluetooth connection."
        )

    def register_keys(self):
        conflicts = self.shortcuts.enable(self.pref("keys"))
        self.key_status.setText(
            "Already in use: Ctrl + Alt + " + ", ".join(conflicts) if conflicts else ""
        )
        self.key_status.setVisible(bool(conflicts))

    def preference(self, key):
        try:
            if key == "startup":
                value = not startup()
                startup(value)
            else:
                value = not self.pref(key)
                self.prefs.setValue(key, value)
                if key == "keys":
                    self.register_keys()
            self.update_button(self.options[key], value)
        except OSError:
            self.message("Couldn't change the Windows sign-in setting.")

    @staticmethod
    def update_button(btn, value):
        btn.setText("—" if value is None else "On" if value else "Off")
        btn.setAccessibleDescription(btn.text())
        active(btn, bool(value))

    def install_tray(self):
        if not QSystemTrayIcon.isSystemTrayAvailable():
            return
        self.tray = QSystemTrayIcon(app_icon(), self)
        self.tray.setToolTip("Enco Pod")
        self.menu = QMenu()
        self.menu.addAction("Open Enco Pod", self.reveal)
        self.menu.addAction("Custom equalizer", self.edit_preset)
        self.menu.addAction("Windows Bluetooth", self.bluetooth)
        self.menu.addAction("Windows Sound", lambda: self.open_settings("sound"))
        self.menu.addSeparator()
        self.noise_action = self.menu.addAction("Cycle noise control", self.cycle)
        self.game_action = self.menu.addAction(
            "Toggle game mode", lambda: self.toggle("game")
        )
        self.noise_action.setEnabled(False)
        self.game_action.setEnabled(False)
        self.menu.addSeparator()
        self.menu.addAction("Quit", QApplication.quit)
        self.tray.setContextMenu(self.menu)
        self.tray.activated.connect(
            lambda reason: (
                self.hotkey(10) if reason == QSystemTrayIcon.Trigger else None
            )
        )
        self.tray.show()

    def reveal(self):
        self.popup.hide()
        position(self)
        if not self.isVisible():
            animation(self)
        self.show()
        if self.stack.currentIndex() == 1:
            self.update_audio()
        self.raise_()
        self.activateWindow()

    def hide_flyout(self):
        if self.ringing:
            self.monitor.request("ring", 0)
        if self.tray or self.test:
            self.hide()
        else:
            QApplication.quit()

    def hideEvent(self, event):
        self.monitor.audio_watch = None
        super().hideEvent(event)

    def closeEvent(self, event):
        event.ignore()
        self.hide_flyout()

    def keyPressEvent(self, event):
        if event.key() == Qt.Key_Escape:
            self.hide_flyout()
        else:
            super().keyPressEvent(event)

    def mousePressEvent(self, event):
        if event.button() == Qt.LeftButton and event.position().y() < 54:
            self.windowHandle().startSystemMove()
        else:
            super().mousePressEvent(event)

    def hotkey(self, code):
        if code == 10:
            self.hide_flyout() if self.isVisible() else self.reveal()
        elif code == 11:
            self.cycle()
        elif code == 12:
            self.toggle("game")

    def cycle(self):
        self.change("noise", {1: 2, 2: 4, 4: 1}.get(self.info.noise))

    def change(self, name, value):
        if not self.can_control or not self.info.can(name) or self.busy:
            self.message("Wait for a confirmed reading from your earbuds.")
            return
        self.monitor.request(name, value)
        self.render()

    def toggle(self, name):
        value = int(not getattr(self.info, name))
        if (
            name == "dual"
            and not value
            and self.info.can(name)
            and QMessageBox.question(
                self,
                "Turn off dual connection?",
                "Another connected device may lose its link to the earbuds.",
                QMessageBox.Yes | QMessageBox.Cancel,
                QMessageBox.Cancel,
            )
            != QMessageBox.Yes
        ):
            return
        self.change(name, value)

    def ring(self):
        if self.ringing:
            self.monitor.request("ring", 0)
        elif (
            QMessageBox.warning(
                self,
                "Remove both earbuds first",
                "The chime can be loud. Confirm that nobody is wearing either earbud. Enco Pod will request a stop after 5 seconds. If the connection drops, put the buds in the case.",
                QMessageBox.Ok | QMessageBox.Cancel,
                QMessageBox.Cancel,
            )
            == QMessageBox.Ok
        ):
            self.change("ring", 1)

    def toggle_sleep(self):
        if self.sleep_timer.isActive():
            self.stop_sleep("Timer canceled.")
            return
        endpoint = self.state.connected and audio.default_output(self.state.device)
        if not endpoint or not self.state.connected:
            self.sleep_hint.setText("Choose this device as your Windows output first.")
            return
        self.sleep_cancel.set()
        self.sleep_cancel = threading.Event()
        self.sleep_output = endpoint
        self.sleep_start = time.monotonic()
        self.schedule_sleep(self.sleep_start + 60 * self.sleep_length.currentData())

    def schedule_sleep(self, deadline):
        self.sleep_end = min(deadline, self.sleep_start + 180 * 60)
        seconds = max(0, self.sleep_end - time.monotonic())
        self.sleep_timer.start(round(seconds * 1000))
        when = time.strftime("%H:%M", time.localtime(time.time() + seconds))
        self.sleep_length.hide()
        self.sleep_more.show()
        self.sleep_more.setEnabled(self.sleep_end - self.sleep_start <= 170 * 60)
        self.sleep_toggle.setText("Cancel")
        self.sleep_toggle.setAccessibleName("Cancel sleep timer")
        self.sleep_hint.setText(f"Pause at {when} if media is playing on this output.")

    def stop_sleep(self, message):
        self.sleep_timer.stop()
        self.sleep_cancel.set()
        self.sleep_length.show()
        self.sleep_more.hide()
        self.sleep_toggle.setText("Start timer")
        self.sleep_toggle.setAccessibleName("Start sleep timer")
        self.sleep_hint.setText(message)

    def sleep_expired(self):
        if not self.state.connected or time.monotonic() - self.sleep_end > 60:
            self.stop_sleep("Timer expired while unavailable. Nothing paused.")
            return
        self.stop_sleep("Pause supported players on this output.")
        self.sleep_cancel = threading.Event()
        threading.Thread(
            target=self.pause_for_sleep,
            args=(self.sleep_output, self.sleep_cancel, self.state.device),
            daemon=True,
        ).start()

    def pause_for_sleep(self, endpoint, canceled, device):
        def available(source):
            return (
                not canceled.is_set()
                and audio.source_on_output(endpoint, source, device)
                and not canceled.is_set()
            )

        try:
            comtypes.CoInitializeEx(comtypes.COINIT_MULTITHREADED)
            try:
                paused = winlink.pause(available)
            finally:
                comtypes.CoUninitialize()
        except (*audio.ERRORS, RuntimeError, ImportError):
            paused = False
        if not canceled.is_set():
            self.monitor.events.put(
                (
                    "message",
                    "Timer ended. Pause requested."
                    if paused
                    else "Timer ended. No confirmed player could be paused.",
                )
            )

    def remember_route(self):
        self.using_buds = False
        if self.state.connected and self.pref("pause"):
            try:
                self.using_buds = audio.output_volume(self.state.device) is not None
            except audio.ERRORS:
                pass

    def pause_media(self):
        try:
            winlink.pause()
        except (OSError, RuntimeError, ValueError, ImportError):
            self.monitor.events.put(
                ("message", "Windows couldn't pause this media app.")
            )

    def update_status(self, status):
        old = self.state
        changed = old.choice != status.choice or (
            old.device
            and status.device
            and (old.device.key != status.device.key or old.enco != status.enco)
        )
        was_connected = old.connected and not changed
        self.state = status
        self.monitor.visible_address = status.device.address if status.enco else None
        if changed:
            self.stop_sleep("Choose an output to start a timer.")
            self.popup.hide()
            self.using_buds = False
        self.sleep_toggle.setEnabled(status.connected)
        if not status.connected:
            self.stop_sleep(
                "Timer canceled on disconnect."
                if self.sleep_timer.isActive()
                else "Connect headphones to start a timer."
            )
        elif not was_connected:
            self.sleep_hint.setText("Pause supported players on this output.")
        if (
            was_connected
            and not status.connected
            and self.using_buds
            and not status.error
            and self.pref("pause")
        ):
            threading.Thread(target=self.pause_media, daemon=True).start()
        if status.connected != was_connected:
            self.remember_route()
        if not status.connected or not was_connected:
            self.info = Report()
            self.ringing = self.busy = False
            self.link = ""
        self.render()
        if not status.connected:
            self.popup.hide()
        elif (
            not was_connected
            and self.pref("popup")
            and not self.isVisible()
            and not self.test
        ):
            self.popup.present()
        if self.stack.currentIndex() == 1:
            self.update_audio()

    def edit_preset(self):
        if self.editor is None:
            self.editor = PresetDialog(self, self.info.custom)
        self.editor.sync()
        self.editor.open()

    def update_touch(self):
        r = self.info
        rows = [
            entry
            for entry in r.touch
            if entry[0] in (1, 2)
            and entry[1] == 1
            and entry[3] in AVAILABLE.get(entry[2], ())
        ]
        self.touch_card.setVisible(
            self.can_control and (r.can("hold") or bool(rows) and r.can("touch"))
        )
        self.touch_card.setEnabled(not self.busy and not self.ringing)
        self.hold_caption.setVisible(r.can("hold"))
        self.hold.setVisible(r.can("hold"))
        self.hold.setCurrentIndex(self.hold.findData(r.hold))
        if self.touches == r.touch:
            for entry, field in self.touch_fields.items():
                field.setCurrentIndex(field.findData(entry[3]))
            return
        self.touches = r.touch
        self.touch_fields.clear()
        while self.assignment_rows.count():
            self.assignment_rows.takeAt(0).widget().deleteLater()
        self.assignments.setVisible(bool(rows) and r.can("touch"))
        for entry in sorted(rows):
            side, _, act, fn = entry
            group = QWidget()
            line = box(group, horizontal=True)
            description = ("Left" if side == 1 else "Right") + " · " + ACTIONS[act]
            line.addWidget(label(description, "small"))
            actions = {key: FUNCTIONS[key] for key in AVAILABLE[act]}
            field = combo(
                actions, lambda key, entry=entry: self.change("touch", (entry, key))
            )
            self.touch_fields[entry] = field
            field.setAccessibleName(description)
            field.setPlaceholderText("Other")
            field.setCurrentIndex(field.findData(fn))
            line.addWidget(field, 1)
            self.assignment_rows.addWidget(group)

    @property
    def can_control(self):
        return self.state.connected and self.state.enco and self.info.model == MODEL_ID

    def render(self):
        r, state = self.info, self.state
        ready = self.can_control and r.capabilities is not None
        device = state.device
        name = device.name if device else "My headphones"
        if state.error:
            caption, title = "Bluetooth unavailable", "Check your Bluetooth adapter"
            hint = "Turn Bluetooth on in Windows and connect the buds."
        elif not device:
            caption, title = "No device selected", "Choose an audio device"
            hint = "Pair in Windows, then choose a Bluetooth device or a playback output. Any brand can use Windows audio controls."
        elif not state.connected:
            caption, title = "Disconnected", "Ready when you are"
            hint = "Connect your headphones or speaker in Windows or choose another device."
        elif not state.enco:
            caption = (
                "Windows output available" if device.endpoint else "Bluetooth connected"
            )
            title = "Windows audio"
            hint = (
                "Two connected devices share this name. Choose a specific Windows output in Devices."
                if device.ambiguous
                else "Manage volume, the microphone and sleep timer. ANC, touch settings and onboard EQ need a supported earbud profile."
            )
        elif ready:
            caption, title, hint = "Connected", "", ""
        elif r.model is not None and r.model != MODEL_ID:
            caption, title = "Connected  ·  Read only", "Different earbud profile"
            hint = "The product ID differs from Enco Buds3 Pro+. You can still use Windows audio settings."
        else:
            caption, title = "Bluetooth connected", "Earbud controls"
            hint = (
                self.link
                or "Waiting for a reply. You can still use Windows audio settings."
            )
        for hero in (self.hero, self.popup.hero):
            hero.show_status(caption, r.battery, state.cache, name)
        self.intro.setVisible(not ready)
        self.connection_title.setText(title)
        self.connection_hint.setText(hint)
        self.connection_action.setText(
            "Open audio controls" if state.connected else "Choose device"
        )
        self.connection_action.setAccessibleName(self.connection_action.text())
        self.custom.setText("Custom equalizer" if ready else "EQ drafts")
        self.custom.setAccessibleName(self.custom.text())
        self.sound.setVisible(ready)
        self.sound.setEnabled(not self.busy and not self.ringing)
        self.noise_panel.setEnabled(r.can("noise"))
        for code, btn in self.noise.items():
            active(btn, r.noise == code)
        for key, btn in self.hardware.items():
            btn.setEnabled(r.can(key))
            self.update_button(btn, getattr(r, key))
        self.peers.setVisible(bool(r.dual and r.devices))
        self.peers.setText("  ·  ".join(r.devices))
        self.presets.setEnabled(r.can("eq"))
        if self.editor:
            self.editor.sync()
        current = next(
            (
                f"{curve_label(c)} · #{c.id}"
                for c in r.custom or ()
                if c.id == r.active_eq
            ),
            "Unavailable" if r.eq is None else "Unconfirmed",
        )
        self.presets.setPlaceholderText(current)
        self.presets.setCurrentIndex(self.presets.findData(r.active_eq))
        self.update_touch()
        self.found.setVisible(self.ringing or ready and r.can("ring"))
        self.found.setText("Stop chime" if self.ringing else "Ring both earbuds")
        self.found.setAccessibleName(self.found.text())
        self.found.setEnabled(not self.busy)
        active(self.found, self.ringing)
        if self.ringing:
            self.stack.widget(0).ensureWidgetVisible(self.found)
        lines = []
        if self.busy:
            lines.append("Waiting for confirmation…")
        elif ready and not all(r.can(k) for k in ("game", "dual", "eq", "noise")):
            lines.append(
                "Unavailable controls need a compatible reading from the buds."
            )
        if r.firmware:
            lines.append("Firmware  " + r.firmware[:36])
        if not state.connected and device:
            lines.append(
                "Enco Pod stays in the system tray when you close this window."
            )
        self.details.setText("  ·  ".join(lines))
        self.details.setVisible(bool(lines))
        self.stack.widget(0).widget().layout().activate()
        self.popup.cycle.setVisible(ready and r.can("noise"))
        if self.tray:
            self.tray.setToolTip(self.hero.accessibleName())
            self.noise_action.setEnabled(ready and r.can("noise") and not self.busy)
            self.game_action.setEnabled(ready and r.can("game") and not self.busy)

    def pump(self):
        while True:
            try:
                key, data = self.monitor.events.get_nowait()
            except queue.Empty:
                break
            if key == "status" and data.choice == self.monitor.selected:
                self.update_status(data)
            elif key == "audio" and data[0] is self.monitor.audio_watch:
                self.show_audio(data[1])
            elif key == "link" and self.state.enco:
                self.link = data
                self.info = Report()
                self.ringing = self.busy = False
                self.render()
            elif (
                key == "report"
                and self.state.connected
                and self.state.enco
                and data[0] is self.monitor.session
                and data[0].address == self.state.device.address
                and not data[0].closing.is_set()
            ):
                self.info, self.ringing, self.busy = data[1:]
                self.render()
            elif key == "message":
                if self.editor and self.editor.pending:
                    self.editor.sync()
                self.message(data)

    def update_music_label(self):
        label = (
            "Playback only" if self.mic.currentData() is None else "Selected microphone"
        )
        self.music.setText("Music  ·  " + label)
        self.music.setAccessibleName(self.music.text())

    def update_audio(self):
        self.monitor.audio_watch = object() if self.isVisible() else None
        if self.monitor.driver and self.monitor.audio_watch:
            self.music.setEnabled(False)
            self.calls.setEnabled(False)
            self.volume.setEnabled(False)
            self.undo.setEnabled(False)
            self.current_route.setText("Checking audio devices…")
            self.monitor.check.set()
            return
        try:
            snapshot = (audio.routes(), audio.defaults())
        except audio.ERRORS:
            snapshot = None
        self.show_audio(snapshot)

    def show_audio(self, snapshot):
        device = self.state.device
        self.calls.setVisible(not (device and device.endpoint))
        if snapshot is not None:
            ports, defaults = snapshot
            by_id = {p.id: p for p in ports}
            output = by_id.get(defaults.get((0, audio.ERole.eMultimedia)))
            microphone = by_id.get(defaults.get((1, audio.ERole.eCommunications)))
            lines = [
                "Selected   " + (device.name if device else "None"),
                "Output   " + (output.name if output else "None"),
                "Call mic   " + (microphone.name if microphone else "None"),
            ]
            self.current_route.setText("\n".join(lines))
            selected = (
                self.mic.currentData()
                if self.mic.count()
                else defaults.get((1, audio.ERole.eMultimedia))
            )
            earbud_mics = []
            microphones = [("Keep current microphones", None)]
            for port in ports:
                if not port.capture:
                    continue
                if device and device.matches(port.id, port.name):
                    earbud_mics.append(port.id)
                else:
                    microphones.append((port.name, port.id))
            self.earbud_mic = earbud_mics[0] if len(earbud_mics) == 1 else None
            current = [
                (self.mic.itemText(i), self.mic.itemData(i))
                for i in range(self.mic.count())
            ]
            if microphones != current:
                self.mic.clear()
                for title, key in microphones:
                    self.mic.addItem(title, key)
                self.mic.setCurrentIndex(max(0, self.mic.findData(selected)))
            self.update_music_label()
            music = audio.profile_output(ports, device, False) if device else None
            calls = audio.profile_output(ports, device, True) if device else None
            if self.state.connected and not music:
                if calls and "hands-free" in calls.name.casefold():
                    hint = (
                        "Only hands-free audio is connected. Connect stereo for Music."
                    )
                elif device.ambiguous or any(
                    not p.capture and device.matches(p.id, p.name) for p in ports
                ):
                    hint = "Choose a matching playback output in Devices."
                else:
                    hint = "Bluetooth is connected but Windows has no playback output for this device."
                self.current_route.setText(self.current_route.text() + "\n" + hint)
            available = music is not None or calls is not None
            if not available and self.sleep_timer.isActive():
                self.stop_sleep("Timer canceled because the output is unavailable.")
            self.sleep_toggle.setEnabled(available)
            self.music.setEnabled(music is not None)
            self.calls.setEnabled(calls is not None and self.earbud_mic is not None)
        else:
            self.current_route.setText("Windows audio devices are unavailable.")
            self.sleep_toggle.setEnabled(self.sleep_timer.isActive())
            self.music.setEnabled(False)
            self.calls.setEnabled(False)
        self.undo.setEnabled(bool(self.previous))
        self.stack.widget(1).widget().layout().activate()
        self.volume_read()

    def volume_read(self):
        if (
            self.stack.currentIndex() != 1
            or self.volume.isSliderDown()
            or not self.isVisible()
        ):
            return
        try:
            result = (
                audio.output_volume(self.state.device) if self.state.connected else None
            )
        except audio.ERRORS:
            result = None
        self.volume.setEnabled(result is not None)
        self.volume.blockSignals(True)
        self.volume.setValue(result or 0)
        self.volume.blockSignals(False)
        self.level.setText(
            f"Output volume  ·  {result}%"
            if result is not None
            else "Select this device as the default output"
        )

    def volume_change(self, value):
        try:
            if (
                self.state.connected
                and audio.output_volume(self.state.device, value) is not None
            ):
                self.level.setText(f"Output volume  ·  {value}%")
            else:
                self.volume_read()
        except audio.ERRORS:
            self.message("Couldn’t change the earbud volume.")

    def route(self, calls):
        try:
            previous = audio.use_route(
                self.earbud_mic if calls else self.mic.currentData(),
                calls,
                self.state.device,
            )
            for key, endpoint_id in previous.items():
                self.previous.setdefault(key, endpoint_id)
            self.message(
                "Defaults updated." if previous else "Already using this profile."
            )
        except audio.ERRORS as exc:
            self.message(str(exc)[:120])
        self.update_audio()

    def restore(self):
        try:
            audio.restore(self.previous)
            self.previous.clear()
            self.message("Previous defaults restored.")
        except audio.ERRORS as exc:
            self.message(str(exc)[:120])
        self.update_audio()

    def shutdown(self):
        self.sleep_cancel.set()
        self.sleep_timer.stop()
        self.monitor.close()
        self.shortcuts.enable(False)
        if self.tray:
            self.tray.hide()


def verify():
    """Exercise bundled Qt, tray assets and native APIs without connecting or changing settings."""
    from winrt.windows.media.control import (
        GlobalSystemMediaTransportControlsSessionManager,
    )

    assert GlobalSystemMediaTransportControlsSessionManager
    window = Flyout(Monitor(), offline_test=True)
    try:
        device = winlink.selected_pair("")
    except OSError:
        device = None
    cache = winlink.cached_level(device.address) if device else None
    window.update_status(Status(device, cache))
    window.show()
    QApplication.processEvents()
    assert not window.hero.art.isNull()
    assert QApplication.font().family() == "Manrope"
    assert window.grab().width() > 0
    window.tab(1)
    assert isinstance(audio.routes(), list)
    window.tab(2)
    window.hide()


def main():
    if "--check" in sys.argv:
        os.environ["QT_QPA_PLATFORM"] = "offscreen"
    app = QApplication(sys.argv)
    app.setApplicationVersion("0.1.6-beta")
    app.setQuitOnLastWindowClosed(False)
    theme(app)
    if "--check" in sys.argv:
        verify()
        return 0
    event = kernel.CreateEventW(None, False, False, r"Local\EncoPod_Show_Window_1")
    if event and ctypes.get_last_error() == 183:
        kernel.SetEvent(event)
        kernel.CloseHandle(event)
        return 0
    window = Flyout(Monitor())
    if event:
        check = QTimer()
        check.timeout.connect(
            lambda: (
                window.reveal() if kernel.WaitForSingleObject(event, 0) == 0 else None
            )
        )
        check.start(500)
    if not window.tray or "--tray" not in sys.argv:
        window.reveal()
    app.aboutToQuit.connect(window.shutdown)
    window.monitor.start()
    result = app.exec()
    if event:
        kernel.CloseHandle(event)
    return result


if __name__ == "__main__":
    sys.exit(main())

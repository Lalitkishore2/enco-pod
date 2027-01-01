"""Native, HiDPI-aware surfaces shared by the flyout and connection card."""

import ctypes
import sys
from functools import lru_cache
from pathlib import Path

from PySide6.QtCore import (
    QEasingCurve,
    QPointF,
    QPropertyAnimation,
    QRect,
    QRectF,
    QSize,
    Qt,
)
from PySide6.QtGui import (
    QColor,
    QFont,
    QFontDatabase,
    QIcon,
    QImage,
    QLinearGradient,
    QPainter,
    QPalette,
    QPen,
    QPixmap,
    QRadialGradient,
)
from PySide6.QtSvg import QSvgRenderer
from PySide6.QtWidgets import (
    QComboBox,
    QFrame,
    QHBoxLayout,
    QLabel,
    QPushButton,
    QSizePolicy,
    QVBoxLayout,
    QWidget,
)

ROOT = Path(__file__).resolve().parent
RES = (
    ROOT
    if getattr(sys, "frozen", False)
    else ROOT.parent / "android/app/src/main/res/font"
)
ART = ROOT if getattr(sys, "frozen", False) else ROOT.parent / "art"
PEARL, INK, MUTED, BLACK = "#F6F6F7", "#F9F9FA", "#C5C5C9", "#0A0A0B"
PATHS = {
    "sound": "M3 10v4M7.5 5v14M12 2v20M16.5 6v12M21 9v6",
    "link": "M5 18L17 6 12 2v20l5-4L5 6",
    "refresh": "M3 11a9 9 0 1 1 2 7M3 5v6h6",
    "close": "M5 5l14 14M19 5L5 19",
    "arrow": "M5 12h14m-6-6 6 6-6 6",
    "windows": "M2 4l20-2v20L2 20ZM11 3v18M2 12h20",
    "slider": "M3 7h5m4 0h9M3 17h10m4 0h4M8 7a2 2 0 1 0 4 0 2 2 0 1 0-4 0M13 17a2 2 0 1 0 4 0 2 2 0 1 0-4 0",
    "game": "M8 6h8Q20 6 21 12L22 17Q22 21 18 18L15 15H9L6 18Q2 21 2 17L3 12Q4 6 8 6M6 10h4M8 8v4M15 10h.2M17.5 12h.2",
    "dual": "M3 4h12a1 1 0 0 1 1 1v5M3 4v12h9M1 19h11M15 10h7v11h-7ZM18 18.5h1",
    "radar": "M12 2a10 10 0 1 0 10 10M12 7a5 5 0 1 0 5 5M12 12l8-8",
    "tap": "M6 10a6 6 0 1 1 11-3M10 14V7a2 2 0 0 1 4 0v5l5 1q2 1 1 4l-1 5h-8l-6-7q-1-4 5-1Z",
    "bell": "M3 17c5-3-1-13 9-13s4 10 9 13ZM10 20a2 2 0 0 0 4 0M12 4V2",
}


@lru_cache(maxsize=64)
def icon(key, color=PEARL, size=20):
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="none" stroke="{color}" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round" d="{PATHS[key]}"/></svg>'
    pix = QPixmap(size * 3, size * 3)
    pix.fill(Qt.transparent)
    painter = QPainter(pix)
    QSvgRenderer(svg.encode()).render(painter)
    painter.end()
    pix.setDevicePixelRatio(3)
    return QIcon(pix)


@lru_cache(maxsize=1)
def app_icon():
    pix = QPixmap(256, 256)
    pix.fill(Qt.transparent)
    p = QPainter(pix)
    p.setRenderHint(QPainter.Antialiasing)
    p.setPen(Qt.NoPen)
    polish = QLinearGradient(0, 0, 200, 255)
    polish.setColorAt(0, QColor("#515155"))
    polish.setColorAt(0.54, QColor("#1A1A1D"))
    polish.setColorAt(1, QColor("#050505"))
    p.setBrush(polish)
    p.setPen(QPen(QColor("#98989B"), 6))
    p.drawRoundedRect(3, 3, 250, 250, 72, 72)
    icon("sound", "#FFFFFF", 170).paint(p, QRect(43, 43, 170, 170))
    p.end()
    return QIcon(pix)


def theme(app):
    idx = QFontDatabase.addApplicationFont(str(RES / "manrope.ttf"))
    family = (QFontDatabase.applicationFontFamilies(idx) or ["Segoe UI"])[0]
    app.setFont(QFont(family, 10))
    app.setWindowIcon(app_icon())
    palette = app.palette()
    for role, color in (
        (QPalette.Window, BLACK),
        (QPalette.Base, "#19191B"),
        (QPalette.Button, "#333335"),
        (QPalette.AlternateBase, "#252528"),
        (QPalette.Text, INK),
        (QPalette.ButtonText, INK),
        (QPalette.WindowText, INK),
        (QPalette.PlaceholderText, MUTED),
        (QPalette.Highlight, PEARL),
        (QPalette.HighlightedText, BLACK),
        (QPalette.Accent, PEARL),
        (QPalette.ToolTipBase, "#242427"),
        (QPalette.ToolTipText, INK),
    ):
        palette.setColor(role, QColor(color))
    app.setPalette(palette)
    # Painted glass uses fixed gradients and a one-pixel edge. There is no
    # live backdrop capture or timer-driven effect.
    app.setStyleSheet("""
        QWidget { color:#F9F9FA; font-size:14px; }
        QDialog#equalizer, QMessageBox { background:#0A0A0B; }
        QFrame#shell {
            background:qlineargradient(x1:0,y1:0,x2:0.40,y2:1,stop:0 #19191B,stop:0.44 #09090A,stop:1 #050506);
            border:1px solid #343436; border-top-color:#66666A; border-radius:29px; }
        QFrame#rim {
            background:qlineargradient(x1:0,y1:0,x2:0.48,y2:1,stop:0 #76767A,stop:0.32 #363638,stop:0.74 #29292B,stop:1 #505054);
            border-radius:22px; }
        QFrame#core, QFrame#plot {
            background:qlineargradient(x1:0,y1:0,x2:0.52,y2:1,stop:0 #2A2A2C,stop:0.52 #1D1D1F,stop:1 #19191B);
            border-radius:21px; }
        QFrame#plot { border:1px solid #373739; border-top-color:#656569; }
        QFrame#tray {
            background:rgba(255,255,255,16); border-radius:22px;
            border:1px solid rgba(255,255,255,22);border-top-color:rgba(255,255,255,53); }
        QScrollArea, QScrollArea > QWidget > QWidget { background: transparent; border: none; }
        QScrollBar:vertical { width:5px; background: transparent; }
        QScrollBar::handle:vertical { background:#717174; min-height:40px; border-radius:2px; }
        QScrollBar::add-line:vertical, QScrollBar::sub-line:vertical { height:0; }
        QScrollBar::add-page:vertical, QScrollBar::sub-page:vertical { background:transparent; }
        QLabel { background:transparent; }
        QLabel#title { font-size:18px; font-weight:750; }
        QLabel#heading { font-size:16px; font-weight:750; }
        QLabel#small { font-size:13px; color:#C5C5C9; font-weight:550; }
        QLabel#caption { font-size:12px; color:#C5C5C9; font-weight:700; letter-spacing:1px; }
        QLabel#toast { color:#0A0A0B; background:#F6F6F7; border-radius:15px; padding:10px 14px; }
        QLabel#metric { font-size:13px; color:#F6F6F7; font-weight:750; }
        QPushButton, QComboBox, QLineEdit {
            background:rgba(255,255,255,19);
            color:#F9F9FA; border:1px solid rgba(255,255,255,22);
            border-top-color:rgba(255,255,255,44);
            border-radius:17px; padding:6px 10px; min-height:22px; font-weight:650; }
        QPushButton#style { min-height:24px; padding:5px 6px; border-radius:14px; font-size:13px; }
        QPushButton#tool { background:transparent; border-color:transparent; padding:0; border-radius:13px; }
        QPushButton#mode { padding:6px 5px; font-size:13px; }
        QPushButton#nav { padding:6px 4px; border-radius:17px; font-size:13px; }
        QPushButton#nav, QPushButton#mode { background:transparent; border-color:transparent; }
        QPushButton:hover, QPushButton#tool:hover, QPushButton#nav:hover, QPushButton#mode:hover, QComboBox:hover { background:#48484A; }
        QPushButton:pressed { background:#555557; }
        QPushButton:disabled, QComboBox:disabled { background:#222224; color:#ACACB0; }
        QPushButton[tone="active"], QPushButton#mode[tone="active"], QPushButton#nav[tone="active"], QPushButton#style[tone="active"] {
            background:qlineargradient(x1:0,y1:0,x2:0,y2:1,stop:0 #FFFFFF,stop:1 #EBEBEC); color:#0A0A0B; border:1px solid #FFFFFF; }
        QPushButton[tone="active"]:hover { background:#DADADD; }
        QPushButton:focus, QPushButton#mode:focus, QPushButton#style:focus, QPushButton#tool:focus, QPushButton#nav:focus, QComboBox:focus, QLineEdit:focus {
            border-color:#F6F6F7; }
        QPushButton[tone="active"]:focus, QPushButton#mode[tone="active"]:focus, QPushButton#nav[tone="active"]:focus, QPushButton#style[tone="active"]:focus {
            border-color:#858589; border-style:dashed; }
        QComboBox { padding:5px 9px; border-radius:13px; }
        QComboBox::drop-down { border:none; width:22px; }
        QLineEdit { padding:6px 9px; border-radius:12px; }
        QLineEdit[invalid="true"] { border-color:#FFAEA7; }
        QComboBox QAbstractItemView, QMenu {
            background:#212123; color:#F9F9FA; border:1px solid #464649;
            selection-color:#0A0A0B; selection-background-color:#F6F6F7; }
        QMenu::item { padding:8px 18px; }
        QMenu::item:selected { color:#0A0A0B; background:#F6F6F7; }
        QMenu::item:disabled { color:#ACACB0; }
        QSlider { min-height:28px; }
        QSlider::groove:horizontal { height:5px; border-radius:2px; background:#606064; }
        QSlider::sub-page:horizontal { background:#ECECEF; border-radius:2px; }
        QSlider::handle:horizontal { width:16px; margin:-6px 0; border-radius:8px; background:#FFFFFF; border:1px solid #D5D5D7; }
        QSlider::handle:horizontal:focus { background:#050506; border:2px solid #FFFFFF; }
        QToolTip { background:#242427; color:#F9F9FA; padding:5px; }
    """)


def box(parent=None, horizontal=False, gap=10, margin=0):
    layout = (QHBoxLayout if horizontal else QVBoxLayout)(parent)
    layout.setContentsMargins(margin, margin, margin, margin)
    layout.setSpacing(gap)
    return layout


def label(text, style="", wrap=False):
    w = QLabel()
    w.setTextFormat(Qt.PlainText)
    w.setText(text)
    w.setObjectName(style)
    w.setWordWrap(wrap)
    return w


def active(btn, selected):
    tone = "active" if selected else ""
    if btn.property("tone") == tone:
        return
    btn.setProperty("tone", tone)
    btn.style().unpolish(btn)
    btn.style().polish(btn)
    if key := btn.property("glyph"):
        btn.setIcon(icon(key, BLACK if selected else PEARL))


def button(text, callback, glyph="", kind="", title=None):
    w = QPushButton(text)
    w.setCursor(Qt.PointingHandCursor)
    w.setAccessibleName(title or text)
    w.setObjectName(kind)
    w.clicked.connect(lambda: callback())
    if title:
        w.setToolTip(title)
    if glyph:
        w.setProperty("glyph", glyph)
        w.setIcon(icon(glyph))
        w.setIconSize(QSize(18, 18))
    if kind == "tool":
        w.setFixedSize(36, 36)
    return w


class Selector(QComboBox):
    def wheelEvent(self, event):
        # Scrolling through the flyout must never change a hardware setting.
        event.ignore()

    def paintEvent(self, event):
        super().paintEvent(event)
        painter = QPainter(self)
        painter.setRenderHint(QPainter.Antialiasing)
        painter.setPen(QPen(QColor(MUTED), 1.5, Qt.SolidLine, Qt.RoundCap))
        x, y = self.width() - 16, self.height() // 2
        painter.drawLine(x - 4, y - 2, x, y + 2)
        painter.drawLine(x, y + 2, x + 4, y - 2)
        painter.end()


def combo(items, callback):
    field = Selector()
    field.setSizePolicy(QSizePolicy.Expanding, QSizePolicy.Fixed)
    field.setSizeAdjustPolicy(QComboBox.AdjustToMinimumContentsLengthWithIcon)
    for key, name in items.items():
        field.addItem(name, key)
    field.activated.connect(lambda index: callback(field.itemData(index)))
    return field


def card():
    outer, inner = QFrame(), QFrame()
    outer.setObjectName("rim")
    inner.setObjectName("core")
    box(outer, margin=1).addWidget(inner)
    return outer, box(inner, margin=16)


def animation(window):
    enabled = ctypes.c_int()
    if (
        not ctypes.windll.user32.SystemParametersInfoW(
            0x1042, 0, ctypes.byref(enabled), 0
        )
        or not enabled.value
    ):
        window.setWindowOpacity(1)
        return
    effect = QPropertyAnimation(window, b"windowOpacity", window)
    effect.setDuration(165)
    effect.setStartValue(0.15)
    effect.setEndValue(1.0)
    effect.setEasingCurve(QEasingCurve.OutCubic)
    effect.start(QPropertyAnimation.DeleteWhenStopped)


@lru_cache(maxsize=1)
def silver_buds():
    """Desaturate the shared art once, retaining its transparent edges."""
    source = QImage(str(ART / "buds.png"))
    silver = source.convertToFormat(QImage.Format_Grayscale8).convertToFormat(
        QImage.Format_ARGB32_Premultiplied
    )
    silver.setAlphaChannel(source.convertToFormat(QImage.Format_Alpha8))
    return QPixmap.fromImage(silver)


class Hero(QWidget):
    def __init__(self, compact=False):
        super().__init__()
        self.compact = compact
        self.setFixedHeight(176 if compact else 224)
        self.art = silver_buds()
        self.show_status("Checking Bluetooth", {}, None)

    def show_status(self, caption, readings, cache, name="My headphones"):
        if (
            getattr(self, "caption", None) == caption
            and self.device_name == name
            and self.readings == readings
            and self.cache == cache
        ):
            return
        self.caption, self.readings, self.cache = caption, dict(readings), cache
        self.device_name = name
        spoken = [caption]
        for i, side in enumerate(("Left", "Right", "Case"), 1):
            if i in readings:
                level, charging = readings[i]
                spoken.append(f"{side} {level}%" + (" charging" if charging else ""))
        if not readings and cache is not None:
            spoken.append(f"Windows cached battery {cache}%")
        self.setAccessibleName(self.device_name + ". " + ". ".join(spoken))
        self.update()

    def paintEvent(self, event):
        p = QPainter(self)
        p.setRenderHints(QPainter.Antialiasing | QPainter.SmoothPixmapTransform)
        w, h = self.width(), self.height()
        edge = QLinearGradient(0, 0, w, h)
        for pos, shade in (
            (0, "#8A8A8C"),
            (0.27, "#39393B"),
            (0.7, "#29292B"),
            (1, "#666669"),
        ):
            edge.setColorAt(pos, QColor(shade))
        glass = QRadialGradient(w * 0.28, -h * 0.09, w * 0.95)
        glass.setColorAt(0, QColor("#3B3B3E"))
        glass.setColorAt(0.56, QColor("#222224"))
        glass.setColorAt(1, QColor("#151517"))
        p.setPen(QPen(edge, 1))
        p.setBrush(glass)
        p.drawRoundedRect(QRectF(0.5, 0.5, w - 1, h - 1), 24, 24)

        def draw(rect, text, size, color=INK, weight=650):
            font = self.font()
            font.setPixelSize(size)
            font.setWeight(QFont.Weight(weight))
            p.setFont(font)
            p.setPen(QColor(color))
            p.drawText(
                rect,
                Qt.AlignCenter,
                p.fontMetrics().elidedText(text, Qt.ElideRight, int(rect.width())),
            )

        top = 10 if self.compact else 14
        draw(
            QRect(13, top, w - 26, 26),
            self.device_name,
            17 if self.compact else 20,
            INK,
            750,
        )
        draw(QRect(0, top + 26, w, 20), self.caption, 12, MUTED)
        size = 68 if self.compact else 104
        y = top + 44
        p.drawPixmap(QRect(w // 2 - size, y, size * 2, size), self.art)
        base = h - (26 if self.compact else 36)
        if self.readings:
            for ix, name in enumerate(("Left", "Right", "Case"), 1):
                x = int(w * (ix - 0.5) / 3)
                data = self.readings.get(ix)
                level = data[0] if data else 0
                radius = 16 if self.compact else 20
                cx = x - 18
                ring = QRectF(cx - radius, base - radius, radius * 2, radius * 2)
                p.setBrush(Qt.NoBrush)
                p.setPen(QPen(QColor("#505053"), 3))
                p.drawEllipse(ring)
                if data:
                    p.setPen(
                        QPen(
                            QColor("#FFAEA7" if level <= 15 and not data[1] else PEARL),
                            3,
                            Qt.SolidLine,
                            Qt.RoundCap,
                        )
                    )
                    p.drawArc(ring, 90 * 16, -round(level * 57.6))
                draw(ring, f"{level}%" if data else "—", 10 if self.compact else 12)
                draw(QRect(cx + radius + 4, base - 11, 36, 22), name, 12)
                if data and data[1]:
                    p.setPen(QPen(QColor(PEARL), 1.7))
                    p.drawPolyline(
                        [
                            QPointF(cx - radius - 5 + x, base + y)
                            for x, y in [(1, -6), (-3, 0), (1, 0), (-2, 6)]
                        ]
                    )
        elif self.cache is not None:
            draw(
                QRect(0, base - 11, w, 23),
                f"Windows battery  ·  {self.cache}%  (cached)",
                13,
                MUTED,
            )
        else:
            draw(QRect(0, base - 11, w, 23), "Battery readings unavailable", 13, MUTED)
        p.end()

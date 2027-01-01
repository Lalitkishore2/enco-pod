"""Offline EQ drafts and a separately confirmed write to the paired earbuds."""

import json
from bisect import bisect_right
from dataclasses import replace
from itertools import pairwise
from math import floor, log

from PySide6.QtCore import QPointF, QRectF, Qt, QTimer, Signal
from PySide6.QtGui import QColor, QLinearGradient, QPainter, QPainterPath, QPen
from PySide6.QtWidgets import (
    QApplication,
    QDialog,
    QFrame,
    QLineEdit,
    QMenu,
    QPushButton,
    QScrollArea,
    QSlider,
    QWidget,
)

from design import INK, MUTED, PEARL, active, box, button, combo, label
from link import EditPreset
from protocol import Custom

SHAPES = {
    "Balanced": (0, 0, 0, 0, 0, 0),
    "Bass": (4, 2, 0, -1, 0, 1),
    "Voices": (-2, -1, 2, 3, 1, 0),
    "Warm": (2, 2, 1, 0, -1, -2),
    "Detail": (-1, 0, 0, 2, 3, 2),
    "Cinema": (3, 1, -1, 2, 1, 2),
}
LIBRARY_KEY = "customEQ/library"
GROUPS = ("Bass", "Voices", "Treble")


def curve_label(preset):
    """Describe a default-named slot without modifying its name on the buds."""
    if preset.name != "My EQ":
        return preset.name
    if len(set(preset.levels)) == 1 and preset.levels[0] != 0:
        return f"Flat {preset.levels[0]:+} dB"
    if preset.bands == Custom().bands:
        for title, gains in SHAPES.items():
            if gains == preset.levels:
                return title
    return preset.name


def round_gain(value):
    """Match Android's roundToInt, including half steps below zero."""
    return floor(value + 0.5)


def project(bands, gains, target):
    """Use logarithmic interpolation when the device reports another band layout."""

    def value(hz):
        i = bisect_right(bands, hz)
        if not i or i == len(bands):
            v = gains[0 if not i else -1]
        else:
            a, b = bands[i - 1 : i + 1]
            t = log(hz / a) / log(b / a)
            v = gains[i - 1] + t * (gains[i] - gains[i - 1])
        return max(target.low, min(target.high, round_gain(v)))

    return tuple(value(hz) for hz in target.bands)


def load_library(raw):
    # QSettings is shared between releases. Ignore malformed or outdated entries.
    try:
        decoded = json.loads(raw)
    except (ValueError, TypeError):
        return {}
    valid = {}
    if not isinstance(decoded, dict):
        return valid
    for name, data in decoded.items():
        if not isinstance(data, list) or len(data) != 2:
            continue
        bands, gains = data
        if (
            valid_name(name)
            and isinstance(bands, list)
            and isinstance(gains, list)
            and 1 <= len(bands) == len(gains) <= 10
            and all(type(hz) is int and 1 <= hz <= 24000 for hz in bands)
            and sorted(set(bands)) == bands
            and all(type(v) is int and -6 <= v <= 6 for v in gains)
        ):
            valid[name] = (tuple(bands), tuple(gains))
    return valid


def valid_name(name):
    return bool(name.strip() and name.isprintable() and len(name.encode("utf8")) <= 20)


def frequency(hz):
    return str(hz) if hz < 1000 else f"{hz / 1000:g}k"


def group(hz):
    return 0 if hz <= 300 else 1 if hz < 4000 else 2


class Curve(QWidget):
    """Draw exact control points with a shape-preserving display spline."""

    started = Signal()
    adjusted = Signal(int, int)
    picked = Signal(int)

    def __init__(self):
        super().__init__()
        self.preset = Custom()
        self.compare = None
        self.selected = 0
        self.drag = None
        self.setMinimumHeight(155)
        self.setMaximumHeight(200)
        self.setCursor(Qt.PointingHandCursor)
        self.setFocusPolicy(Qt.StrongFocus)
        self.setToolTip(
            "Drag a point. Use left and right for bands, up and down for gain."
        )
        self.setAccessibleName(
            "Equalizer. Left and right choose a frequency, up and down adjust gain."
        )
        self.refresh(self.preset)

    def refresh(self, preset):
        self.preset = preset
        self.selected = min(self.selected, len(preset.levels) - 1)
        self.setAccessibleDescription(
            ", ".join(
                f"{hz} Hz {gain:+} dB"
                for hz, gain in zip(preset.bands, preset.levels, strict=True)
            )
        )
        self.update()

    def x(self, i):
        n = len(self.preset.bands)
        return 45 + (self.width() - 73) * (i / (n - 1) if n > 1 else 0.5)

    def y(self, value):
        p = self.preset
        return 22 + (self.height() - 59) * (p.high - value) / (p.high - p.low)

    def paintEvent(self, event):
        p = QPainter(self)
        p.setRenderHint(QPainter.Antialiasing)
        font = self.font()
        font.setPixelSize(12)
        font.setWeight(font.Weight.DemiBold)
        p.setFont(font)
        for level in (self.preset.high, 0, self.preset.low):
            y = self.y(level)
            p.setPen(QColor(MUTED))
            p.drawText(
                QRectF(0, y - 10, 25, 20),
                Qt.AlignCenter,
                str(level) if level <= 0 else f"+{level}",
            )
            p.setPen(
                QPen(
                    QColor("#646468" if level == 0 else "#424245"),
                    1,
                    Qt.DashLine if level == 0 else Qt.SolidLine,
                )
            )
            p.drawLine(QPointF(34, y), QPointF(self.width() - 12, y))
        if self.compare and self.compare != self.preset.levels:
            ghost = QPainterPath(QPointF(self.x(0), self.y(self.compare[0])))
            for i, (a, b) in enumerate(pairwise(self.compare)):
                mid = (self.x(i) + self.x(i + 1)) / 2
                ghost.cubicTo(mid, self.y(a), mid, self.y(b), self.x(i + 1), self.y(b))
            p.setPen(QPen(QColor("#98989F"), 1.5, Qt.DashLine))
            p.drawPath(ghost)
        points = [
            QPointF(self.x(i), self.y(level))
            for i, level in enumerate(self.preset.levels)
        ]
        curve = QPainterPath(points[0])
        for a, b in pairwise(points):
            mid = (a.x() + b.x()) / 2
            curve.cubicTo(mid, a.y(), mid, b.y(), b.x(), b.y())
        fill = QPainterPath(curve)
        fill.lineTo(points[-1].x(), self.height() - 33)
        fill.lineTo(points[0].x(), self.height() - 33)
        shade = QLinearGradient(0, 12, 0, self.height() - 32)
        shade.setColorAt(0, QColor(255, 255, 255, 57))
        shade.setColorAt(1, QColor(255, 255, 255, 0))
        p.fillPath(fill, shade)
        p.setPen(QPen(QColor(PEARL), 2.75))
        p.drawPath(curve)
        for i, point in enumerate(points):
            chosen = i == self.selected
            if chosen:
                p.setPen(Qt.NoPen)
                p.setBrush(QColor(255, 255, 255, 35))
                p.drawEllipse(point, 13, 13)
            p.setPen(QPen(QColor(PEARL), 2.5))
            p.setBrush(QColor(PEARL if chosen else "#19191B"))
            p.drawEllipse(point, 6, 6)
            p.setPen(QColor(PEARL if chosen else MUTED))
            hz = frequency(self.preset.bands[i])
            step = (self.width() - 73) / max(len(points) - 1, 1)
            if chosen or (step >= 42 or (i % 2 == 0 and abs(i - self.selected) > 1)):
                p.drawText(
                    QRectF(point.x() - 28, self.height() - 25, 56, 22),
                    Qt.AlignCenter,
                    hz,
                )
        if self.hasFocus():
            p.setBrush(Qt.NoBrush)
            p.setPen(QPen(QColor(INK), 1.5))
            p.drawRoundedRect(self.rect().adjusted(1, 1, -1, -1), 10, 10)
        p.end()

    def pick(self, i):
        self.selected = i
        self.picked.emit(i)
        self.update()

    def mousePressEvent(self, event):
        if event.button() == Qt.LeftButton:
            i = min(
                range(len(self.preset.bands)),
                key=lambda k: abs(self.x(k) - event.position().x()),
            )
            self.started.emit()
            self.pick(i)
            self.drag = (i, event.position().y(), self.preset.levels[i])

    def mouseMoveEvent(self, event):
        if self.drag is not None:
            i, y, level = self.drag
            delta = (y - event.position().y()) / (self.y(0) - self.y(1))
            self.adjusted.emit(i, level + round_gain(delta))

    def mouseReleaseEvent(self, event):
        self.drag = None

    def keyPressEvent(self, event):
        k = event.key()
        if k in (Qt.Key_Left, Qt.Key_Right):
            self.pick(
                (self.selected + (1 if k == Qt.Key_Right else -1))
                % len(self.preset.bands)
            )
        elif k in (Qt.Key_Up, Qt.Key_Down):
            self.adjusted.emit(
                self.selected,
                self.preset.levels[self.selected] + (1 if k == Qt.Key_Up else -1),
            )
        else:
            super().keyPressEvent(event)


class Slider(QSlider):
    def wheelEvent(self, event):
        event.ignore()


class PresetDialog(QDialog):
    def __init__(self, parent, presets):
        super().__init__(parent)
        self.host = parent
        self.setWindowTitle("Enco Pod  ·  Custom equalizer")
        self.setObjectName("equalizer")
        self.setMinimumWidth(352)
        self.resize(476, min(762, self.screen().availableGeometry().height() - 70))
        self.pending = None
        self.timeout = QTimer(self, singleShot=True)
        self.timeout.timeout.connect(lambda: self.finish_write(False))
        self.history = []
        self.side = 0
        self.other = None
        self.notice = ""
        self.slots = presets
        self.removed = None
        self.library = load_library(parent.prefs.value(LIBRARY_KEY, "{}"))
        root = box(self, margin=16, gap=10)
        head = box(horizontal=True, gap=6)
        head.addWidget(label("Custom equalizer", "title"), 1)
        self.undo = button("Undo", self.revert)
        self.reset = button("Reset", lambda: self.shape("Balanced"))
        head.addWidget(self.undo)
        head.addWidget(self.reset)
        root.addLayout(head)
        self.scroll = QScrollArea()
        self.scroll.setWidgetResizable(True)
        self.scroll.setHorizontalScrollBarPolicy(Qt.ScrollBarAlwaysOff)
        self.scroll.setFrameShape(QFrame.NoFrame)
        content = QWidget()
        self.scroll.setWidget(content)
        body = box(content, gap=10)
        body.setAlignment(Qt.AlignTop)
        root.addWidget(self.scroll, 1)
        plot = QFrame()
        plot.setObjectName("plot")
        panel = box(plot, margin=12, gap=4)
        title = box(horizontal=True)
        self.draft_buttons = []
        for i, name in enumerate(("A", "B")):
            selector = button(
                "Draft " + name,
                lambda i=i: self.swap(i),
                kind="style",
                title="Compare draft " + name,
            )
            selector.setMinimumWidth(72)
            active(selector, i == 0)
            title.addWidget(selector)
            self.draft_buttons.append(selector)
        title.addStretch()
        self.legend = label("Drag a point", "small")
        title.addWidget(self.legend)
        panel.addLayout(title)
        self.shapes = {}
        row = None
        for n, name in enumerate(SHAPES):
            if n % 3 == 0:
                row = box(horizontal=True, gap=6)
                panel.addLayout(row)
            btn = button(name, lambda key=name: self.shape(key), kind="style")
            self.shapes[name] = btn
            row.addWidget(btn, 1)
        self.chart = Curve()
        self.chart.started.connect(self.remember)
        self.chart.picked.connect(self.pick)
        self.chart.adjusted.connect(lambda i, v: self.controls[i].setValue(v))
        panel.addWidget(self.chart)
        mode = box(horizontal=True, gap=6)
        self.easy = button("Easy", lambda: self.fine_mode(False))
        self.fine = button("Fine tune", lambda: self.fine_mode(True))
        mode.addWidget(self.easy, 1)
        mode.addWidget(self.fine, 1)
        self.readout = label("", "metric")
        self.readout.setAlignment(Qt.AlignRight | Qt.AlignVCenter)
        mode.addWidget(self.readout, 1)
        panel.addLayout(mode)
        self.editors = QWidget()
        self.bands = box(self.editors, gap=1)
        panel.addWidget(self.editors)
        body.addWidget(plot)
        body.addWidget(label("Preset name", "small"))
        line = box(horizontal=True, gap=6)
        self.name = QLineEdit()
        self.name.setAccessibleName("Preset name")
        self.name.setPlaceholderText("Name this profile")
        self.name.setMaxLength(64)
        self.name.textChanged.connect(self.rename)
        line.addWidget(self.name, 1)
        self.library_button = button("PC library", self.show_library)
        line.addWidget(self.library_button)
        body.addLayout(line)
        self.options = combo({}, self.select)
        self.options.setAccessibleName("Earbud preset slot")
        slots = box(horizontal=True, gap=6)
        slots.addWidget(self.options, 1)
        self.activate = button("Use on buds", lambda: self.submit(True))
        self.activate.setToolTip("Resend this saved preset to select it")
        slots.addWidget(self.activate)
        body.insertLayout(0, slots)
        self.status = label("", "small", True)
        self.status.setMinimumHeight(40)
        root.addWidget(self.status)
        row = box(horizontal=True, gap=6)
        self.local = button("Save on PC", self.save_local)
        self.save = button("Save to buds", self.submit)
        self.copy_apo = button(
            "Copy for APO", self.copy_for_apo, title="Copy settings for Equalizer APO"
        )
        active(self.save, True)
        row.addWidget(button("Done", self.reject))
        row.addWidget(self.local, 1)
        row.addWidget(self.save, 1)
        row.addWidget(self.copy_apo, 1)
        root.addLayout(row)
        for b in self.findChildren(QPushButton):
            b.setAutoDefault(False)
        self.load(Custom())
        self.shapes["Balanced"].setFocus()
        self.refresh_slots()
        self.update_state()

    def swap(self, side):
        if side == self.side or self.pending:
            return
        current = self.result_preset()
        target, history = self.other or (current, [])
        self.other = (current, self.history)
        self.history = history
        self.side = side
        for i, b in enumerate(self.draft_buttons):
            active(b, i == side)
        self.load(target)
        self.refresh_slots()

    @staticmethod
    def detached(p):
        return replace(
            Custom(), name=p.name, levels=project(p.bands, p.levels, Custom())
        )

    def refresh_slots(self):
        self.active_id = self.host.info.active_eq
        self.options.clear()
        self.options.addItem(
            "New earbud preset"
            if len(self.slots or ()) < 3
            else "Full · Choose a preset to edit",
            0,
        )
        for c in self.slots or ():
            suffix = " · Active" if c.id == self.active_id else ""
            hint = curve_label(c)
            name = c.name if hint == c.name else f"{c.name} · {hint}"
            self.options.addItem(f"#{c.id}  {name}{suffix}", c.id)
        self.options.setVisible(bool(self.slots))
        self.options.setCurrentIndex(max(0, self.options.findData(self.preset.id)))

    def select(self, index):
        preset = next((p for p in self.slots or () if p.id == index), Custom())
        self.remember()
        self.load(preset)
        self.notice = (
            f"Editing slot #{preset.id}. Saving may activate it on both devices."
            if index
            else ""
        )
        self.update_state()

    def slider_row(self, text, low, high, on_change):
        cell = QWidget()
        row = box(cell, horizontal=True, gap=7)
        name = label(text, "small")
        name.setFixedWidth(70)
        row.addWidget(name)
        slider = Slider(Qt.Horizontal)
        slider.setRange(low, high)
        slider.setPageStep(1)
        slider.setAccessibleName(text + " gain in decibels")
        row.addWidget(slider, 1)
        value = label("", "metric")
        value.setFixedWidth(51)
        value.setAlignment(Qt.AlignRight | Qt.AlignVCenter)
        row.addWidget(value)
        slider.valueChanged.connect(on_change)
        slider.sliderPressed.connect(self.remember)
        slider.sliderPressed.connect(lambda: setattr(slider, "baseline", self.preset))
        self.bands.addWidget(cell)
        return cell, slider, value

    def load(self, preset):
        self.preset = preset
        self.notice = ""
        self.name.blockSignals(True)
        self.name.setText(preset.name)
        self.name.blockSignals(False)
        self.chart.selected = min(2, len(preset.bands) - 1)
        while self.bands.count():
            widget = self.bands.takeAt(0).widget()
            widget.hide()
            widget.deleteLater()
        self.rows = []
        for i, hz in enumerate(preset.bands):
            self.rows.append(
                self.slider_row(
                    f"{hz} Hz",
                    preset.low,
                    preset.high,
                    lambda v, i=i: self.adjust(i, v),
                )
            )
        self.controls = [r[1] for r in self.rows]
        self.simple = []
        for k, text in enumerate(GROUPS):
            self.simple.append(
                self.slider_row(
                    text,
                    preset.low,
                    preset.high,
                    lambda v, k=k: self.adjust_group(k, v),
                )
            )
        self.fine_mode(False)
        self.refresh()

    def fine_mode(self, fine):
        active(self.easy, not fine)
        active(self.fine, fine)
        for cell, _, _ in self.rows:
            cell.setVisible(fine)
        for i, (cell, _, _) in enumerate(self.simple):
            cell.setVisible(not fine and bool(self.group_indices(i)))
        self.readout.setVisible(fine and self.width() >= 395)

    def resizeEvent(self, event):
        super().resizeEvent(event)
        if hasattr(self, "readout"):
            self.readout.setVisible(
                self.fine.property("tone") == "active" and self.width() >= 395
            )

    def group_indices(self, key):
        return [i for i, hz in enumerate(self.preset.bands) if group(hz) == key]

    def group_gain(self, indices):
        return round_gain(sum(self.preset.levels[i] for i in indices) / len(indices))

    def pick(self, i):
        self.fine_mode(True)
        self.readout.setText(
            f"{frequency(self.preset.bands[i])} Hz   {self.preset.levels[i]:+} dB"
        )

    def remember(self):
        value = self.result_preset()
        if not self.history or self.history[-1] != value:
            self.history = (self.history + [value])[-32:]
        self.undo.setEnabled(True)

    def revert(self):
        if self.history:
            last = self.history.pop()
            if last.id and not any(
                last.id == c.id and last.bands == c.bands for c in self.slots or ()
            ):
                last = replace(last, id=0)
            self.load(last)
            self.refresh_slots()

    def adjust(self, i, v):
        if not self.controls[i].isSliderDown() and self.chart.drag is None:
            self.remember()
        levels = list(self.preset.levels)
        levels[i] = v
        self.chart.selected = i
        self.set_levels(tuple(levels))

    def adjust_group(self, key, value):
        indices = self.group_indices(key)
        if not indices:
            return
        if not self.simple[key][1].isSliderDown():
            self.remember()
        slider = self.simple[key][1]
        p = slider.baseline if slider.isSliderDown() else self.preset
        levels = list(p.levels)
        delta = value - round_gain(sum(p.levels[i] for i in indices) / len(indices))
        for i in indices:
            # Preserve the curve within each group until the user hits an end stop.
            if value in (p.low, p.high):
                levels[i] = value
            else:
                levels[i] = max(p.low, min(p.high, levels[i] + delta))
        # A clipped outer band may leave room on its neighbours.
        total = sum(levels[i] for i in indices)
        if round_gain(total / len(indices)) != value:
            left = value * len(indices) - total
            step = 1 if left > 0 else -1
            while left:
                room = [i for i in indices if p.low <= levels[i] + step <= p.high]
                if not room:
                    break
                for i in room[: abs(left)]:
                    levels[i] += step
                    left -= step
        self.set_levels(tuple(levels))

    def set_levels(self, levels):
        self.notice = ""
        self.preset = replace(self.preset, levels=levels)
        self.refresh()

    def refresh(self):
        p = self.preset
        self.chart.compare = (
            project(self.other[0].bands, self.other[0].levels, p)
            if self.other
            else None
        )
        self.legend.setText(
            ("Dashed · " + ("A" if self.side else "B"))
            if self.other and self.chart.compare != p.levels
            else "Drag a point"
        )
        self.chart.refresh(p)
        self.readout.setText(
            f"{frequency(p.bands[self.chart.selected])} Hz   {p.levels[self.chart.selected]:+} dB"
        )

        def update(row, value):
            _, slider, metric = row
            slider.blockSignals(True)
            slider.setValue(value)
            slider.blockSignals(False)
            metric.setText(f"{value:+} dB" if value else "0 dB")

        for row, v in zip(self.rows, p.levels, strict=True):
            update(row, v)
        for key, row in enumerate(self.simple):
            indices = self.group_indices(key)
            if indices:
                update(row, self.group_gain(indices))
        for key, btn in self.shapes.items():
            selected = project(Custom().bands, SHAPES[key], p) == p.levels
            active(btn, selected)
            btn.setAccessibleDescription(
                "Current curve" if selected else "Load this sound profile"
            )
        self.undo.setEnabled(bool(self.history))
        self.update_state()

    def shape(self, key):
        self.remember()
        levels = project(Custom().bands, SHAPES[key], self.preset)
        source = next((p for p in self.slots or () if p.id == self.preset.id), None)
        if self.name.text() in ("My EQ", *SHAPES):
            if not self.preset.id:
                self.name.setText(key)
            elif source and source.name == "My EQ":
                self.name.setText(key if levels != source.levels else source.name)
        self.set_levels(levels)

    def rename(self):
        self.notice = ""
        self.update_state()

    def result_preset(self):
        return replace(self.preset, name=self.name.text().strip())

    def copy_for_apo(self):
        p = self.result_preset()
        points = "; ".join(
            f"{hz} {gain}" for hz, gain in zip(p.bands, p.levels, strict=True)
        )
        headroom = max(0, max(p.levels))
        QApplication.clipboard().setText(f"Preamp: {-headroom} dB\nGraphicEQ: {points}")
        self.notice = "Settings copied. Paste into Equalizer APO for the intended output to use this curve."
        self.update_state()

    def show_library(self):
        menu = QMenu(self)
        menu.addAction("Copy for Equalizer APO", self.copy_for_apo)
        if self.library:
            menu.addSeparator()
        for name in sorted(self.library, key=str.casefold):
            menu.addAction(
                name.replace("&", "&&"),
                lambda checked=False, name=name: self.apply_local(name),
            )
        if self.library:
            menu.addSeparator()
            remove = menu.addMenu("Remove from PC")
            for name in sorted(self.library, key=str.casefold):
                remove.addAction(
                    name.replace("&", "&&"),
                    lambda checked=False, name=name: self.remove_local(name),
                )
        if self.removed:
            menu.addAction("Undo removal", self.restore_local)
        menu.exec(
            self.library_button.mapToGlobal(self.library_button.rect().bottomLeft())
        )
        menu.deleteLater()

    def apply_local(self, name):
        self.remember()
        self.name.setText(name)
        self.set_levels(project(*self.library[name], self.preset))

    def save_local(self):
        p = self.result_preset()
        if not valid_name(p.name):
            return
        if p.name in self.library and self.library[p.name] != (p.bands, p.levels):
            from PySide6.QtWidgets import QMessageBox

            if (
                QMessageBox.question(
                    self,
                    "Update local preset?",
                    f"Replace “{p.name}” in your PC library?",
                    QMessageBox.Yes | QMessageBox.Cancel,
                    QMessageBox.Cancel,
                )
                != QMessageBox.Yes
            ):
                return
        data = dict(self.library)
        data[p.name] = (p.bands, p.levels)
        if self.persist(
            data, "Saved in your PC library. Earbud settings are unchanged."
        ):
            self.removed = None

    def remove_local(self, name):
        data = dict(self.library)
        removed = (name, data.pop(name))
        if self.persist(
            data, "Removed from this PC. Choose PC library → Undo removal to restore."
        ):
            self.removed = removed
            self.update_state()

    def restore_local(self):
        if self.removed:
            name, profile = self.removed
            if self.persist(
                {**self.library, name: profile}, "Restored to your PC library."
            ):
                self.removed = None
                self.update_state()

    def persist(self, data, notice):
        settings = self.host.prefs
        settings.setValue(LIBRARY_KEY, json.dumps(data))
        settings.sync()
        if settings.status() != settings.Status.NoError:
            self.notice = "Couldn’t save locally. Keep this window open and try again."
        else:
            self.library = data
            self.notice = notice
        self.update_state()
        return settings.status() == settings.Status.NoError

    def update_state(self):
        p = self.result_preset()
        invalid = not valid_name(p.name)
        if self.name.property("invalid") != invalid:
            self.name.setProperty("invalid", invalid)
            self.name.style().unpolish(self.name)
            self.name.style().polish(self.name)
        self.library_button.setEnabled(not self.pending)
        generic = self.host.state.device is not None and not self.host.state.enco
        self.save.setVisible(not generic)
        self.copy_apo.setVisible(generic)
        message = ""
        may_activate = False
        if self.pending:
            message = "Waiting for the earbuds to report this profile…"
        elif invalid:
            message = "Enter a printable name of up to 20 UTF-8 bytes."
        elif generic:
            message = "Draft only. Saving on PC does not change playback. Copy this curve if you use Equalizer APO."
        elif not self.host.state.connected:
            message = "Offline. Save a draft on this PC, then reconnect to send it."
        elif self.slots is None:
            message = "No custom EQ reply yet. Save locally or reconnect the earbuds."
        elif self.host.busy or self.host.ringing:
            message = "Finish the current change or stop the chime before saving."
        elif not p.id and len(self.slots) >= 3:
            message = "All three slots are full. Select a preset to edit, then load a PC draft."
        elif not any(q.id == p.id and q.name == p.name for q in self.slots) and any(
            q.id != p.id and q.name.casefold() == p.name.casefold() for q in self.slots
        ):
            message = (
                "An earbud profile already uses this name. Rename it or edit that slot."
            )
        elif p in self.slots:
            may_activate = self.host.info.active_eq != p.id
            message = (
                "Already saved. Use on buds resends it for activation."
                if may_activate
                else "The buds report this preset as selected. Local edits do not change playback."
            )
        elif p.id and not any(c.id == p.id and c.bands == p.bands for c in self.slots):
            message = "Select a current earbud slot before saving."
        self.scroll.setEnabled(not self.pending)
        self.reset.setEnabled(not self.pending)
        self.undo.setEnabled(bool(self.history) and not self.pending)
        self.local.setEnabled(not invalid and not self.pending)
        self.save.setEnabled(not message)
        self.save.setText("Update buds" if p.id else "Save to buds")
        self.save.setAccessibleName(self.save.text())
        self.activate.setEnabled(may_activate)
        self.activate.setVisible(may_activate)
        hint = "A/B compares curves only. Save on PC keeps a draft. Saving to buds may change your sound."
        self.status.setText(
            message if invalid or self.pending else self.notice or message or hint
        )

    def submit(self, activate=False):
        p = self.result_preset()
        self.sync()
        control = self.activate if activate else self.save
        if not control.isEnabled() or p != self.result_preset():
            return
        prior = next((q for q in self.slots or () if q.id == p.id), None)
        if prior and prior != p:
            from PySide6.QtWidgets import QMessageBox

            if (
                QMessageBox.question(
                    self,
                    "Replace earbud preset?",
                    f"Replace “{prior.name}” in slot #{prior.id} and apply these gains to both earbuds?",
                    QMessageBox.Yes | QMessageBox.Cancel,
                    QMessageBox.Cancel,
                )
                != QMessageBox.Yes
            ):
                return
            self.sync()
            if (
                not self.save.isEnabled()
                or prior not in (self.slots or ())
                or self.result_preset() != p
            ):
                return
        try:
            p.serialize(self.slots)
        except ValueError as exc:
            self.notice = str(exc)
            self.update_state()
            return
        self.pending = p
        self.pending_source = prior
        self.saw_busy = False
        self.notice = ""
        self.timeout.start(7000)
        self.update_state()
        self.host.change("custom", EditPreset(prior, p) if prior else p)

    def finish_write(self, ok):
        if not self.pending:
            return
        self.timeout.stop()
        if (
            not ok
            and self.pending_source
            and self.pending_source not in (self.slots or ())
        ):
            self.load(self.detached(self.pending))
            self.history.clear()
            self.refresh_slots()
        self.pending = None
        self.notice = (
            ("Saved and confirmed by the earbuds. Check the sound during playback.")
            if ok
            else "Activation unconfirmed. Refresh and check the saved slot before retrying."
        )
        self.update_state()

    def sync(self):
        h = self.host
        slots = h.info.custom if h.can_control and h.info.can("custom") else None
        changed = self.slots != slots
        previous = next((c for c in self.slots or () if c.id == self.preset.id), None)
        if changed and self.other:
            draft, _ = self.other
            old = next((p for p in self.slots or () if p.id == draft.id), None)
            if draft.id and old not in (slots or ()):
                draft = self.detached(draft)
            self.other = (draft, [])
        self.slots = slots
        if changed and not self.pending:
            self.notice = ""
            if self.preset.id and previous not in (slots or ()):
                # An external edit may preserve the slot ID. Retain a draft and clear its destination.
                draft = self.result_preset()
                self.load(self.detached(draft))
                self.notice = "Earbud slots changed. Your draft is here. Choose a current slot to edit."
        if self.pending:
            p = self.pending
            self.saw_busy |= h.busy
            if slots is None:
                self.finish_write(False)
            elif self.saw_busy and not h.busy:
                match = next(
                    (
                        c
                        for c in slots
                        if (c.id == p.id or not p.id)
                        and (c.name, c.bands, c.levels) == (p.name, p.bands, p.levels)
                    ),
                    None,
                )
                if h.info.confirmed_custom != p:
                    match = None
                if match:
                    self.load(match)
                    self.history.clear()
                self.finish_write(bool(match))
        if changed:
            self.history.clear()
            if self.preset.id and not any(
                c.id == self.preset.id and c.bands == self.preset.bands
                for c in slots or ()
            ):
                draft = self.result_preset()
                self.load(self.detached(draft))
            self.refresh_slots()
        elif self.active_id != h.info.active_eq:
            self.refresh_slots()
        self.update_state()

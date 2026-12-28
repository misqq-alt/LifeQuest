package ru.afe.lifequest

import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

internal enum class Accent(val key: String, val title: String, val swatch: Color) {
    Green("green", "Зелёный", Color(0xff68e3b7)),
    Red("red", "Красный", Color(0xffff6670)),
    White("white", "Белый", Color.White);

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: Green
    }
}

// Skill colours stay constant so a skill can still be recognised across themes.
internal val bright = listOf(Color(0xffff957f), Color(0xffc4adff), Color(0xff7cd9ff), Color(0xffffd479))
private val daylightSkills = listOf(Color(0xffae3920), Color(0xff6840b2), Color(0xff086695), Color(0xff875400))

internal data class Palette(
    val choice: Accent, val bg: Color, val card: Color, val sub: Color, val ink: Color,
    val track: Color, val accents: List<Color>, val accent: Color, val button: Color, val buttonText: Color
)

internal fun paletteFor(light: Boolean, choice: Accent): Palette {
    val ink = if (light) Color(0xff17181e) else Color(0xfff6f7fa)
    val bg = if (light) Color(0xfff2f3f7) else Color(0xff0e0f13)
    val accent = when (choice) {
        Accent.Green -> if (light) Color(0xff006b58) else choice.swatch
        Accent.Red -> if (light) Color(0xffb51932) else Color(0xffff828b)
        Accent.White -> if (light) ink else Color.White
    }
    val button = when (choice) {
        Accent.Green -> accent
        Accent.Red -> if (light) Color(0xffc91c33) else choice.swatch
        Accent.White -> Color.White
    }
    return Palette(
        choice, bg, if (light) Color.White else Color(0xff1c1d24),
        if (light) Color(0xff5b606e) else Color(0xffaeafbc), ink,
        if (light) Color(0xffe1e3eb) else Color(0xff363740),
        if (light) daylightSkills else bright, accent, button,
        if (choice == Accent.White || !light) Color(0xff101322) else Color.White
    )
}

internal val Palette.hairline get() = ink.copy(alpha = if (bg == Color(0xff0e0f13)) .085f else .075f)
internal val Palette.surface2 get() = androidx.compose.ui.graphics.lerp(card, ink, .055f)
internal val LocalPalette = staticCompositionLocalOf { paletteFor(false, Accent.Green) }
internal val colors: Palette @Composable get() = LocalPalette.current

@Composable
private fun Swatch(choice: Accent) {
    Box(Modifier.size(22.dp).background(choice.swatch, CircleShape)
        .border(1.dp, colors.ink.copy(alpha = .24f), CircleShape))
}

internal val LocalMotion = compositionLocalOf { true }

@Composable
internal fun Settings(
    light: Boolean,
    toggle: (Offset, Boolean, Accent) -> Unit,
    name: String,
    hero: Int,
    stage: Int,
    rename: () -> Unit,
    chooseHero: () -> Unit,
    setMotion: (Boolean) -> Unit,
    corruptedWarning: String? = null,
    preRestorePreview: BackupPreview? = null,
    onExport: () -> Unit = {},
    onImport: () -> Unit = {},
    onRollback: () -> Unit = {},
    gameplay: @Composable () -> Unit = {}
) {
    val choice = colors.choice
    val motion = LocalMotion.current
    Gap(22)
    Label("Профиль", 19)
    Gap(12)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = chooseHero).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HeroScene(hero, stage, Modifier.size(48.dp).clip(CircleShape).background(colors.bg), portrait = true)
            Column(Modifier.weight(1f)) {
                Label("Сменить героя", 17)
                Label(formsFor(hero)[stage], 14, colors.sub)
            }
            LineIcon(Mark.NEXT,colors.sub,Modifier.size(17.dp))
        }
        Box(Modifier.padding(start = 74.dp, end = 14.dp).fillMaxWidth().height(1.dp).background(colors.track))
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = rename).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LineIcon(Mark.EDIT,colors.accent,Modifier.size(48.dp).background(colors.bg,CircleShape).padding(12.dp))
            Column(Modifier.weight(1f)) {
                Label("Изменить ник", 17)
                Label(name, 14, colors.sub)
            }
            LineIcon(Mark.NEXT,colors.sub,Modifier.size(17.dp))
        }
    }
    Gap(22)
    Label("Оформление", 19)
    Gap(12)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(false, true).forEach { day ->
            var center by remember { mutableStateOf(Offset.Zero) }
            Action(if (day) "Светлая" else "Тёмная",
                Modifier.weight(1f).onGloballyPositioned { center = it.boundsInRoot().center },
                active = day == light) {
                if (day != light) toggle(center, day, choice)
            }
        }
    }
    Gap(24)
    Label("Цвет кнопок", 19)
    Gap(12)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).selectableGroup()) {
        Accent.entries.forEach { option ->
            var center by remember { mutableStateOf(Offset.Zero) }
            val active = option == choice
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .onGloballyPositioned { center = it.boundsInRoot().center }
                .selectable(active, role = Role.RadioButton) {
                    if (!active) toggle(center, light, option)
                }.padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Swatch(option)
                Label(option.title, 16, modifier = Modifier.weight(1f), bold = active)
                if (active) Label("✓", 20, colors.accent)
            }
        }
    }
    Gap(24)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card)
        .toggleable(motion, role = Role.Switch, onValueChange = setMotion).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Label("Анимации", 17)
            Gap(6)
            Label("Движения героев и переходы между темами.", 14, colors.sub, lines = 20)
        }
        Switch(checked = motion, onCheckedChange = null)
    }
    Gap(24)
    gameplay()
    Label("Резервная копия", 19)
    Gap(12)
    if (corruptedWarning != null) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(colors.card).border(1.dp, colors.accents[0], RoundedCornerShape(16.dp)).padding(14.dp)) {
            Label("Обнаружена ошибка в данных", 15, colors.accents[0])
            Gap(4)
            Label(corruptedWarning, 13, colors.sub)
        }
        Gap(10)
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Label("Сохраняй весь профиль, историю дел, задачи, настройки и рекорды в JSON.", 14, colors.sub)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Action("Экспорт", Modifier.weight(1f), primary = true, height = 48, size = 14, onClick = onExport)
            Action("Импорт", Modifier.weight(1f), height = 48, size = 14, onClick = onImport)
        }
        if (preRestorePreview != null) {
            Action(
                "Откатить до импорта (${preRestorePreview.name}, Ур. ${preRestorePreview.level})",
                Modifier.fillMaxWidth(),
                height = 44,
                size = 13,
                onClick = onRollback
            )
        }
    }
}

package ru.afe.lifequest

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


@Composable
internal fun Gap(height: Int) = Spacer(Modifier.height(height.dp))

@Composable
internal fun Label(
    value: String, size: Int, color: Color = colors.ink, modifier: Modifier = Modifier,
    bold: Boolean = size >= 16, center: Boolean = false, lines: Int = size + 5
) {
    Text(value, modifier, color = color, style = TextStyle(
        fontSize = size.sp, lineHeight = lines.sp,
        letterSpacing = when { size >= 22 -> (-.62).sp; size >= 16 -> (-.26).sp; else -> 0.sp },
        fontWeight = when { !bold -> FontWeight.Normal; size >= 21 -> FontWeight.Bold; else -> FontWeight.SemiBold },
        textAlign = if (center) TextAlign.Center else TextAlign.Start
    ))
}

@Composable
internal fun Action(
    title: String, modifier: Modifier = Modifier.fillMaxWidth(), primary: Boolean = false,
    size: Int = 16, height: Int = 54, active: Boolean? = null,
    accent: Color = colors.accent, description: String? = null, icon: Mark? = null, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(if (height < 48) 13.dp else 16.dp)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val motion = LocalMotion.current
    val scale = animateFloatAsState(if (motion && pressed) .965f else 1f, tween(if (pressed) 70 else 150), label = "press")
    val bg = when {
        primary -> colors.button
        active == true -> accent.copy(alpha = .115f).compositeOver(colors.bg)
        else -> colors.card
    }
    val text = if (primary) colors.buttonText else if (active == true) accent else colors.ink
    val border = when {
        active == true -> Modifier.border(1.25.dp, accent.copy(alpha=.62f), shape)
        primary && colors.button != Color.White -> Modifier
        else -> Modifier.border(.8.dp,colors.hairline,shape)
    }
    Box(modifier.heightIn(min = height.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clip(shape).background(bg).then(border)
        .semantics {
            if (description != null) contentDescription = description
            if (active != null) selected = active
        }.clickable(interactionSource=source,indication=LocalIndication.current,role=Role.Button, onClick=onClick)
        .padding(horizontal = 5.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally)) {
            if(icon!=null) LineIcon(icon,text,Modifier.size((size+3).dp))
            Label(title, size, text, bold = true, center = true)
        }
    }
}

@Composable
internal fun Header(screen: Screen, back: () -> Unit, relics: () -> Unit, settings: () -> Unit) {
    val home=screen==Screen.Home
    Row(Modifier.fillMaxWidth().heightIn(min=50.dp), verticalAlignment = Alignment.CenterVertically) {
        if (home || screen == Screen.Welcome) {
            Image(painterResource(R.drawable.icon), null, Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)))
        } else RoundControl("Назад",Mark.BACK,back)
        Spacer(Modifier.width(10.dp))
        Text(screen.title,modifier=Modifier.weight(1f),fontSize=if(home) 23.sp else 22.sp,
            lineHeight=27.sp,letterSpacing=(-.68).sp,color=colors.ink,fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
        if (home) {
            Box(Modifier.size(46.dp).clip(CircleShape)
                .semantics { contentDescription = "Реликвии" }.clickable(role = Role.Button, onClick = relics),
                contentAlignment=Alignment.Center) {
                RelicIcon(null, Modifier.size(40.dp).background(colors.card,CircleShape)
                    .border(.8.dp,colors.hairline,CircleShape).padding(6.dp))
            }
            Spacer(Modifier.width(2.dp))
            RoundControl("Настройки",Mark.SETTINGS,settings)
        }
    }
}

@Composable
internal fun Input(value: String, hint: String, limit: Int, error: String?, update: (String) -> Unit, done: (() -> Unit)? = null, multiline: Boolean = false) {
    val focus = LocalFocusManager.current
    val source = remember { MutableInteractionSource() }
    val editing by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    BasicTextField(
        value, onValueChange = { if (it.length <= limit || it.length < value.length) update(it) }, interactionSource=source,
        modifier = Modifier.fillMaxWidth().background(colors.card, shape)
            .border(if(editing) 1.6.dp else .9.dp, when {
                error != null -> colors.accents[0]
                editing -> colors.accent
                else -> colors.hairline
            },shape)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        cursorBrush = SolidColor(colors.accent), singleLine = !multiline,
        minLines = if (multiline) 2 else 1, maxLines = if (multiline) 6 else 1,
        textStyle = TextStyle(fontSize = 17.sp, color = colors.ink, lineHeight = 21.sp),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (multiline) ImeAction.Default else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (done == null) focus.clearFocus() else done() }),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Label(hint, 17, colors.sub, bold = false)
                inner()
            }
        }
    )
    if (error != null) {
        Gap(6)
        Label(error, 14, colors.accents[0])
    }
}

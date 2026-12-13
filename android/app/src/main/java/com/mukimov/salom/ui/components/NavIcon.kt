package com.mukimov.salom.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
internal fun NavIcon(index: Int, color: Color, modifier: Modifier = Modifier.size(24.dp)) {
    // «Чаты», «Настройки» и «Shorts» — SVG-иконки владельца.
    when (index) {
        0 -> return SalomSvgIcon("chats", color, modifier)
        2 -> return SalomSvgIcon("settings", color, modifier)
        6 -> return SalomSvgIcon("shorts", color, modifier)
    }
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = Stroke(width = w * .075f)
        when (index) {
            0 -> { drawRoundRect(color, Offset(w*.12f,h*.14f), Size(w*.76f,h*.57f), CornerRadius(w*.18f), style = stroke); drawPath(Path().apply { moveTo(w*.25f,h*.69f); lineTo(w*.23f,h*.88f); lineTo(w*.48f,h*.72f) }, color, style = stroke) }
            1 -> { drawCircle(color,w*.16f,Offset(w*.37f,h*.3f),style=stroke); drawArc(color,180f,180f,false,Offset(w*.08f,h*.52f),Size(w*.6f,h*.6f),style=stroke); drawCircle(color,w*.12f,Offset(w*.77f,h*.36f),style=stroke); drawLine(color,Offset(w*.77f,h*.62f),Offset(w*.91f,h*.83f),w*.075f) }
            2 -> { drawCircle(color,w*.29f,center,style=stroke); drawCircle(color,w*.09f,center,style=stroke); for (i in 0..7) { val a = i * Math.PI / 4; drawLine(color,Offset(w*.5f+(kotlin.math.cos(a)*w*.32f).toFloat(),h*.5f+(kotlin.math.sin(a)*h*.32f).toFloat()),Offset(w*.5f+(kotlin.math.cos(a)*w*.43f).toFloat(),h*.5f+(kotlin.math.sin(a)*h*.43f).toFloat()),w*.09f) } }
            5 -> drawPath(Path().apply {
                moveTo(w * .12f, h * .46f); lineTo(w * .5f, h * .13f); lineTo(w * .88f, h * .46f)
                lineTo(w * .8f, h * .46f); lineTo(w * .8f, h * .86f); lineTo(w * .58f, h * .86f)
                lineTo(w * .58f, h * .62f); lineTo(w * .42f, h * .62f); lineTo(w * .42f, h * .86f)
                lineTo(w * .2f, h * .86f); lineTo(w * .2f, h * .46f); close()
            }, color)
            4 -> { drawPath(Path().apply { moveTo(w*.13f,h*.43f); lineTo(w*.88f,h*.17f); lineTo(w*.74f,h*.84f); lineTo(w*.49f,h*.64f); lineTo(w*.34f,h*.78f); lineTo(w*.3f,h*.55f); close() }, color, style = stroke); drawLine(color,Offset(w*.3f,h*.55f),Offset(w*.88f,h*.17f),w*.075f) }
            else -> { drawCircle(color,w*.18f,Offset(w*.5f,h*.3f),style=stroke); drawArc(color,180f,180f,false,Offset(w*.16f,h*.57f),Size(w*.68f,h*.55f),style=stroke) }
        }
    }
}

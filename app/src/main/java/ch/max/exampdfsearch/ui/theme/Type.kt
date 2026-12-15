package ch.max.exampdfsearch.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import ch.max.exampdfsearch.R

/** Atkinson Hyperlegible, packed inside the app (U2). */
val AppFont = FontFamily(
    Font(R.font.atkinson_hyperlegible_regular, FontWeight.Normal),
    Font(R.font.atkinson_hyperlegible_bold, FontWeight.Bold),
)

/** Sizes from the design: body 16, small 15, note 14, section title 20, bar title 20 bold. */
object AppText {
    val body = TextStyle(fontFamily = AppFont, fontSize = 16.sp, lineHeight = 22.4.sp)
    val bodyBold = body.copy(fontWeight = FontWeight.Bold)
    val small = body.copy(fontSize = 15.sp, lineHeight = 21.sp)
    val note = body.copy(fontSize = 14.sp, lineHeight = 19.6.sp)
    val title = body.copy(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
    val searchField = body.copy(fontSize = 18.sp, lineHeight = 25.2.sp)
}

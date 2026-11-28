package ug.bweranyangi.portal.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Eyebrow
import ug.bweranyangi.portal.Heading
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.school.Admissions

@Composable
fun ApplyPicker(compact: Boolean, onPick: (EntryClass) -> Unit, onTrack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Eyebrow("Apply online • ${Admissions.INTAKE_YEAR} intake")
        Heading("Which class is your daughter joining?", if (compact) 26 else 34)
        Text(
            "Choose a class to open the right form. It takes about 10 minutes and there is no application fee. " +
                "If your daughter is admitted, you will be asked to pay a commitment fee, which counts toward the first term's fees.",
            color = Brand.Muted,
        )
    }

    val main = listOf(
        Triple(EntryClass.S1, "Senior One", "From Primary Seven, with PLE results"),
        Triple(EntryClass.S5, "Senior Five", "From Senior Four, with UCE results"),
    )
    if (compact) {
        main.forEach { (cls, title, note) -> MainChoice(cls, title, note, Modifier.fillMaxWidth()) { onPick(cls) } }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            main.forEach { (cls, title, note) -> MainChoice(cls, title, note, Modifier.weight(1f)) { onPick(cls) } }
        }
    }

    Text("Other classes (transfers when vacancies arise)", color = Brand.Navy900, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
    val transfers = EntryClass.entries.filter { it.isTransfer }
    val rows = if (compact) transfers.chunked(2) else listOf(transfers)
    rows.forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            row.forEach { cls ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Brand.Surface)
                        .border(1.dp, Brand.Navy100, RoundedCornerShape(14.dp)).clickable { onPick(cls) }.padding(16.dp),
                ) {
                    Text(cls.label, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Brand.Navy900)
                    Text(
                        if (cls == EntryClass.S4 || cls == EntryClass.S6) "Very limited" else "If a vacancy exists",
                        color = Brand.Muted, fontSize = 12.sp,
                    )
                }
            }
        }
    }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.Gold50)
            .border(1.dp, Brand.Gold, RoundedCornerShape(14.dp)).clickable { onTrack() }.padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Already applied?", color = Brand.Navy900, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text("Track it with your reference number and phone number.", color = Brand.Muted, fontSize = 14.sp)
        }
        Text("Track »", color = Brand.Crimson, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun MainChoice(cls: EntryClass, title: String, note: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(18.dp)).background(Brand.Fill).clickable { onClick() }.padding(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(cls.label, color = Brand.Gold, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 40.sp)
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(note, color = Brand.OnDark, fontSize = 13.sp)
        }
        Text("»", color = Brand.Gold, fontSize = 30.sp)
    }
}

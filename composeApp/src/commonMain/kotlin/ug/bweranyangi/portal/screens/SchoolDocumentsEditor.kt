package ug.bweranyangi.portal.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ug.bweranyangi.portal.AppSignals
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Card
import ug.bweranyangi.portal.FormField
import ug.bweranyangi.portal.Notice
import ug.bweranyangi.portal.PortalPlatform
import ug.bweranyangi.portal.PrintPreview
import ug.bweranyangi.portal.friendlyError
import ug.bweranyangi.portal.staff.ActionButton
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.model.AdmissionSettingsView
import ug.bweranyangi.shared.model.FeeItem
import ug.bweranyangi.shared.model.FeeWhen
import ug.bweranyangi.shared.model.FeesStructure
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.model.RequirementFor
import ug.bweranyangi.shared.model.RequirementItem
import ug.bweranyangi.shared.model.RequirementsList
import ug.bweranyangi.shared.model.SchoolDocumentKind
import ug.bweranyangi.shared.model.SchoolLevel

/**
 * Fees & settings: the Director of Studies fills in the fees structure and the requirements list. The system builds
 * them as headed school documents and prints them with each admission letter.
 */
@Composable
fun SchoolDocumentsEditor(api: BwerasApi, platform: PortalPlatform, view: AdmissionSettingsView, compact: Boolean, onSaved: (AdmissionSettingsView) -> Unit) {
    val s = view.settings
    var year by remember(s) { mutableStateOf(s.fees.year.toString()) }
    var fees by remember(s) { mutableStateOf(s.fees.items.map { FeeRow(it.name, amountText(it.oLevelUgx), amountText(it.aLevelUgx), it.whenPaid) }) }
    var paymentNote by remember(s) { mutableStateOf(s.fees.paymentNote) }
    var accounts by remember(s) { mutableStateOf(s.fees.accounts) }
    var feeNotes by remember(s) { mutableStateOf(s.fees.notes) }
    var items by remember(s) { mutableStateOf(s.requirements.items) }
    var reqNotes by remember(s) { mutableStateOf(s.requirements.notes) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun structure() = FeesStructure(
        year = year.trim().toIntOrNull() ?: 0,
        items = fees.map { FeeItem(it.name, it.oLevel.digits(), it.aLevel.digits(), it.whenPaid) },
        paymentNote = paymentNote, accounts = accounts, notes = feeNotes,
    )

    fun open(kind: SchoolDocumentKind, level: SchoolLevel) = scope.launch {
        error = null
        try {
            val url = api.schoolDocumentUrl(api.printLink(), kind, level)
            if (platform.isDesktopApp) {
                val pdf = api.download(url)
                val pages = withContext(Dispatchers.Default) { platform.renderPdfPages(pdf) }
                if (pages.isNullOrEmpty()) platform.openInNewTab(url)
                else AppSignals.printPreview = PrintPreview(title = "${kind.title} - ${level.short}", fileName = "${kind.title} ${level.short}.pdf", pdf = pdf, pages = pages)
            } else platform.openInNewTab(url)
        } catch (e: Throwable) { error = friendlyError(e) }
    }

    // ------------------------------------------------------------ fees structure
    Card(padding = 16) {
        Text("Fees structure", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 16.sp)
        Text(
            "Type each fee once, with its amount for O-Level and for A-Level (leave a level empty when it does not pay that fee). " +
                "The headed document and its totals are built for you and printed with each admission letter.",
            color = Brand.Muted, fontSize = 12.sp,
        )
        FormField("Year the fees are for", year, { year = it.filter(Char::isDigit).take(4) }, null, Modifier.width(220.dp), keyboardType = KeyboardType.Number)
        if (fees.isEmpty()) Notice("No fees entered yet. Press \"Add a fee\" to start, e.g. Tuition, Boarding, Development, Uniform.")
        fees.forEachIndexed { i, row ->
            fun update(r: FeeRow) { fees = fees.toMutableList().also { it[i] = r } }
            HorizontalDivider(color = Brand.Navy100)
            Rows(compact) {
                FormField("Fee", row.name, { update(row.copy(name = it.take(80))) }, null, if (compact) Modifier.fillMaxWidth() else Modifier.weight(2.4f), placeholder = "e.g. Tuition")
                FormField("O-Level UGX", row.oLevel, { update(row.copy(oLevel = it.filter(Char::isDigit).take(9))) }, null, if (compact) Modifier.fillMaxWidth() else Modifier.weight(1.3f), required = false, keyboardType = KeyboardType.Number)
                FormField("A-Level UGX", row.aLevel, { update(row.copy(aLevel = it.filter(Char::isDigit).take(9))) }, null, if (compact) Modifier.fillMaxWidth() else Modifier.weight(1.3f), required = false, keyboardType = KeyboardType.Number)
            }
            Choices {
                Text("Paid:", color = Brand.Muted, fontSize = 12.sp)
                FeeWhen.entries.forEach { w -> ug.bweranyangi.portal.staff.Chip(w.label, row.whenPaid == w) { update(row.copy(whenPaid = w)) } }
                TextButton(onClick = { fees = fees.toMutableList().also { it.removeAt(i) } }) { Text("Remove", color = Brand.Err) }
            }
        }
        ActionButton("Add a fee", null) { fees = fees + FeeRow() }
        val st = structure()
        SchoolLevel.entries.forEach { lvl ->
            if (st.isFilledFor(lvl)) {
                Text(
                    "${lvl.short}: a new learner pays ${ParentMessages.ugx(st.firstTerm(lvl))} in her first term" +
                        (st.total(lvl, FeeWhen.EveryTerm).takeIf { it > 0 && it != st.firstTerm(lvl) }?.let { ", then ${ParentMessages.ugx(it)} each term" } ?: "") + ".",
                    color = Brand.Navy900, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        FormField("How to pay", paymentNote, { paymentNote = it.take(800) }, null, required = false, singleLine = false, hint = "Printed under the fees. Fees go only to Stanbic Bank, Jubilee SACCO or SchoolPay.")
        FormField("Account numbers", accounts, { accounts = it.take(600) }, null, required = false, singleLine = false, placeholder = "Stanbic Bank, Bushenyi: account ...\nJubilee SACCO: account ...\nSchoolPay code: ...", hint = "One per line")
        FormField("Other notes (optional)", feeNotes, { feeNotes = it.take(800) }, null, required = false, singleLine = false, placeholder = "e.g. Fees are paid before the start of each term.")
        Choices {
            Text("See the document:", color = Brand.Muted, fontSize = 12.sp)
            SchoolLevel.entries.forEach { lvl -> ActionButton(lvl.short, null) { open(SchoolDocumentKind.Fees, lvl) } }
        }
    }

    // ------------------------------------------------------------ requirements list
    Card(padding = 16) {
        Text("Requirements list", fontWeight = FontWeight.Bold, color = Brand.Navy900, fontSize = 16.sp)
        Text(
            "What each new learner brings. Give items a heading (e.g. Scholastic, Bedding, Uniform, Personal) to group them, and say whether an item is for everyone or one level only.",
            color = Brand.Muted, fontSize = 12.sp,
        )
        if (items.isEmpty()) Notice("No items yet. Press \"Add an item\" to start.")
        items.forEachIndexed { i, it0 ->
            fun update(r: RequirementItem) { items = items.toMutableList().also { it[i] = r } }
            HorizontalDivider(color = Brand.Navy100)
            Rows(compact) {
                FormField("Item", it0.item, { update(it0.copy(item = it.take(100))) }, null, if (compact) Modifier.fillMaxWidth() else Modifier.weight(2.6f), placeholder = "e.g. Mattress (3 ft by 6 ft)")
                FormField("Quantity", it0.quantity, { update(it0.copy(quantity = it.take(30))) }, null, if (compact) Modifier.fillMaxWidth() else Modifier.weight(1f), required = false, placeholder = "e.g. 2")
                FormField("Heading", it0.group, { update(it0.copy(group = it.take(40))) }, null, if (compact) Modifier.fillMaxWidth() else Modifier.weight(1.3f), required = false, placeholder = "e.g. Bedding")
            }
            Choices {
                Text("For:", color = Brand.Muted, fontSize = 12.sp)
                RequirementFor.entries.forEach { f -> ug.bweranyangi.portal.staff.Chip(f.label, it0.forWhom == f) { update(it0.copy(forWhom = f)) } }
                TextButton(onClick = { items = items.toMutableList().also { l -> l.removeAt(i) } }) { Text("Remove", color = Brand.Err) }
            }
        }
        ActionButton("Add an item", null) { items = items + RequirementItem("", group = items.lastOrNull()?.group.orEmpty()) }
        FormField("Note at the top (optional)", reqNotes, { reqNotes = it.take(800) }, null, required = false, singleLine = false)
        Choices {
            Text("See the document:", color = Brand.Muted, fontSize = 12.sp)
            SchoolLevel.entries.forEach { lvl -> ActionButton(lvl.short, null) { open(SchoolDocumentKind.Requirements, lvl) } }
        }
    }

    error?.let { Notice(it, Brand.ErrBg, Brand.Err) }
    saved?.let { Notice(it, Brand.OkBg, Brand.Ok) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(enabled = !busy, onClick = {
            busy = true; error = null; saved = null
            scope.launch {
                try {
                    val v = api.saveSchoolDocuments(structure(), RequirementsList(items, reqNotes))
                    saved = "Fees structure and requirements list saved. Admission letters now include them."
                    onSaved(v)
                } catch (e: Throwable) { error = friendlyError(e) } finally { busy = false }
            }
        }) { Text("Save fees structure and requirements list") }
        if (busy) CircularProgressIndicator(color = Brand.Crimson, modifier = Modifier.width(22.dp))
    }
}

private data class FeeRow(val name: String = "", val oLevel: String = "", val aLevel: String = "", val whenPaid: FeeWhen = FeeWhen.EveryTerm)

private fun amountText(v: Long) = if (v > 0) v.toString() else ""

private fun String.digits(): Long = filter(Char::isDigit).toLongOrNull() ?: 0

/** Side by side on a wide screen, one under the other on a phone (each field is full width there) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Rows(compact: Boolean, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    if (compact) FlowRow(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), content = { content() })
    else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top, content = content)
}

/** A line of choices that wraps on a small screen */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) { content() }

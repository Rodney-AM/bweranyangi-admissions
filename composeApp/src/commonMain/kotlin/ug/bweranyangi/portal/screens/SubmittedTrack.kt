package ug.bweranyangi.portal.screens

import ug.bweranyangi.portal.SerifFont
import androidx.compose.ui.graphics.Color
import ug.bweranyangi.portal.friendlyError
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import ug.bweranyangi.portal.Brand
import ug.bweranyangi.portal.Card
import ug.bweranyangi.portal.Eyebrow
import ug.bweranyangi.portal.FieldPair
import ug.bweranyangi.portal.FormField
import ug.bweranyangi.portal.Heading
import ug.bweranyangi.portal.Notice
import ug.bweranyangi.portal.Pill
import ug.bweranyangi.portal.PortalPlatform
import ug.bweranyangi.portal.formatUgx
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.model.ApplicationStatus
import ug.bweranyangi.shared.model.FeeNotice
import ug.bweranyangi.shared.model.FeeStatus
import ug.bweranyangi.shared.model.ParentMessages
import ug.bweranyangi.shared.model.SubmitResponse
import ug.bweranyangi.shared.model.TrackResponse
import ug.bweranyangi.shared.school.School

@Composable
fun SubmittedScreen(
    reference: String,
    response: SubmitResponse?,
    api: BwerasApi,
    platform: PortalPlatform,
    onTrack: () -> Unit,
    onHome: () -> Unit,
    homeLabel: String = "Back to the website",
) {
    Eyebrow("Application received")
    Heading("Thank you - your application has been submitted")
    Card {
        Text("Your reference number", color = Brand.Muted, fontSize = 13.sp)
        Text(reference, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Brand.Navy900)
        Text("Write it down or take a screenshot - you need it, with your phone number, to track the application.", color = Brand.Muted, fontSize = 13.sp)
        Notice(
            "There is no application fee. A confirmation SMS is being sent to your phone" +
                " (and an email, if you gave an email address). The Admissions Office will review the application and contact you.",
            Brand.OkBg, Brand.Ok,
        )
    }
    Card {
        Text("What happens next", fontFamily = SerifFont, fontSize = 20.sp, color = Brand.Navy900)
        listOf(
            "The Admissions Office reviews applications after the closing date.",
            "If your daughter is admitted, you will receive an SMS and email asking you to pay a commitment fee at the bank by a set date.",
            "The commitment fee confirms her place and is counted toward the first term's school fees.",
            "After paying, bring the bank receipt to the school to collect the admission form.",
            "You can check the status, the fee and the bank details at any time with \"Track application\".",
        ).forEach { Text("•  $it", color = Brand.Navy900, fontSize = 14.sp) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = onTrack, colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White)) { Text("Track this application") }
        OutlinedButton(onClick = onHome) { Text(homeLabel) }
    }
}

@Composable
fun TrackScreen(initialReference: String, api: BwerasApi, compact: Boolean) {
    var reference by remember(initialReference) { mutableStateOf(initialReference) }
    var phone by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<TrackResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Eyebrow("Track application")
    Heading("Check the status of an application")
    Card {
        Text("Enter the reference number you received and the parent's phone number used on the form.", color = Brand.Muted, fontSize = 14.sp)
        FieldPair(
            compact,
            { FormField("Reference number", reference, { x -> reference = x }, null, it, placeholder = "e.g., s1-2027-1a2b3c4d") },
            { FormField("Parent's phone number", phone, { x -> phone = x }, null, it, placeholder = "0772 123456", keyboardType = KeyboardType.Phone) },
        )
        error?.let { Text(it, color = Brand.Err, fontSize = 14.sp) }
        Button(
            onClick = {
                loading = true
                error = null
                result = null
                scope.launch {
                    try {
                        result = api.track(reference, phone)
                        if (result == null) error = "No application matches that reference and phone number."
                    } catch (e: Throwable) {
                        error = "Could not check right now. ${friendlyError(e)}"
                    } finally {
                        loading = false
                    }
                }
            },
            enabled = !loading && reference.isNotBlank() && phone.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
            modifier = Modifier.height(48.dp),
        ) { Text(if (loading) "Checking…" else "Check status") }
    }

    result?.let { r ->
        val fee = r.fee
        Card {
            Text(r.learnerName, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Brand.Navy900)
            Text("${r.entryClass.label} application, ${r.id}", color = Brand.Muted, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill(r.status.label, if (r.status == ApplicationStatus.Admitted) Brand.Ok else Brand.Navy50, if (r.status == ApplicationStatus.Admitted) androidx.compose.ui.graphics.Color.White else Brand.Navy900)
                if (fee != null) {
                    val ok = fee.status == FeeStatus.Received
                    Pill(fee.status.label, if (ok) Brand.OkBg else Brand.Gold50, if (ok) Brand.Ok else Brand.Navy900)
                }
            }
            Text(
                when (r.status) {
                    ApplicationStatus.Admitted -> "Congratulations! Admission number ${r.admissionNumber ?: ""}, ${r.entryClass.label}."
                    ApplicationStatus.Rejected -> "Thank you for applying. We regret that a place could not be offered this time, as all places have been taken. Please call ${School.PHONE} for guidance."
                    ApplicationStatus.Waitlisted -> "Places are currently full, so she is on the WAITING LIST. We will contact you if a place becomes available - there is nothing to pay now."
                    ApplicationStatus.UnderReview -> "The Admissions Office is reviewing this application."
                    else -> "Received and waiting for review. There is no application fee."
                },
                color = Brand.Navy900, fontSize = 14.sp,
            )
            r.letterUrl?.let { url ->
                val uri = androidx.compose.ui.platform.LocalUriHandler.current
                Button(
                    onClick = { runCatching { uri.openUri(url) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
                ) { Text("Download the admission letter (PDF)") }
                Text("Print it and bring it on reporting day. Its QR code lets the school check it is genuine.", color = Brand.Muted, fontSize = 13.sp)
            }
            if (r.placeReleased) {
                Notice("The place offered earlier has been released, as the commitment fee was not received in time or the place was given up. Please call ${School.PHONE} if you have any questions.", Brand.ErrBg, Brand.Err)
            }
        }
        r.interview?.let { i ->
            Card {
                Text(i.kind.label, fontFamily = SerifFont, fontSize = 20.sp, color = Brand.Navy900)
                Text("${ParentMessages.prettyDate(i.date)} at ${i.time}, ${i.place}.", color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                if (i.note.isNotBlank()) Text(i.note, color = Brand.Navy900, fontSize = 14.sp)
                Text("If she cannot come on that day, please call ${School.PHONE}.", color = Brand.Muted, fontSize = 13.sp)
            }
        }
        if (fee != null) FeeCard(fee, r.admissionNumber, r.learnerName)
        r.reporting?.let { rep ->
            Card {
                Text("Reporting day", fontFamily = SerifFont, fontSize = 20.sp, color = Brand.Navy900)
                Text(
                    if (rep.date.isNotBlank()) "${ParentMessages.prettyDate(rep.date)}, ${rep.time}." else "The reporting date will be announced. Check here again or wait for our SMS.",
                    color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 15.sp,
                )
                if (rep.whatToBring.isNotEmpty()) {
                    Text("What to bring", color = Brand.Muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    rep.whatToBring.forEach { Text("- $it", color = Brand.Navy900, fontSize = 14.sp) }
                }
            }
        }
    }
}

/** Commitment fee: amount, deadline and where to pay - or the confirmation once received */
@Composable
private fun FeeCard(fee: FeeNotice, admissionNumber: String?, learner: String) {
    Card {
        Text("Commitment fee", fontFamily = SerifFont, fontSize = 20.sp, color = Brand.Navy900)
        if (fee.status == FeeStatus.Received) {
            Notice(
                "Received - thank you. The place is confirmed" + (fee.receiptNumber?.let { " (receipt $it)" } ?: "") +
                    ". The amount is counted toward the first term's school fees. " +
                    fee.collectionInstructions.ifBlank { "Bring the bank receipt to the school to collect the admission form." },
                Brand.OkBg, Brand.Ok,
            )
        } else {
            FeeToPay(fee, admissionNumber, learner)
        }
    }
}

@Composable
private fun FeeToPay(fee: FeeNotice, admissionNumber: String?, learner: String) {
        Text(formatUgx(fee.amountUgx), fontFamily = SerifFont, fontSize = 30.sp, color = Brand.Crimson)
        Text("Pay by ${ParentMessages.prettyDate(fee.dueDate)} to confirm the place. It is counted toward the first term's school fees.", color = Brand.Navy900, fontSize = 14.sp)
        if (fee.accountNumber.isNotBlank()) {
            listOf(
                "Bank" to fee.bankName,
                "Account name" to fee.accountName,
                "Account number" to fee.accountNumber,
                "Branch" to fee.branch,
                "Reference" to listOfNotNull(learner, admissionNumber).joinToString(", "),
            ).filter { it.second.isNotBlank() }.forEach { (k, v) ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("$k:", color = Brand.Muted, fontSize = 14.sp, modifier = Modifier.width(130.dp))
                    Text(v, color = Brand.Navy900, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        } else {
            Text("The school office will give you the bank details. Call ${School.PHONE}.", color = Brand.Navy900, fontSize = 14.sp)
        }
        if (fee.instructions.isNotBlank()) Text(fee.instructions, color = Brand.Muted, fontSize = 13.sp)
        Text("Online payment is not available. Pay at the bank only, and keep the deposit slip.", color = Brand.Muted, fontSize = 13.sp)
        Notice(
            "Next: collect the admission form. " + fee.collectionInstructions.ifBlank {
                "After paying, bring the bank receipt to the school to collect the admission form."
            },
        )
}

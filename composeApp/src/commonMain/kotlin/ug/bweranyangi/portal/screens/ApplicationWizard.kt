package ug.bweranyangi.portal.screens

import ug.bweranyangi.portal.SerifFont
import ug.bweranyangi.portal.friendlyError
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import ug.bweranyangi.portal.SelectField
import ug.bweranyangi.shared.api.BwerasApi
import ug.bweranyangi.shared.api.PickedFile
import ug.bweranyangi.shared.api.ValidationException
import ug.bweranyangi.shared.form.ApplicationForm
import ug.bweranyangi.shared.form.ApplicationForm.Keys
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Ple
import ug.bweranyangi.shared.model.Residence
import ug.bweranyangi.shared.model.SubmitResponse
import ug.bweranyangi.shared.model.UaceSection
import ug.bweranyangi.shared.model.Uce
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.school.School
import ug.bweranyangi.shared.validation.ApplicationValidator

private const val MAX_DOCUMENT_BYTES = 5 * 1024 * 1024

/**
 * Multi-step application form for every class. Pure common Compose code: the same screen
 * runs on the web today and in the Android/iOS apps later.
 */
@Composable
fun ApplicationWizard(
    cls: EntryClass,
    api: BwerasApi,
    platform: PortalPlatform,
    compact: Boolean,
    onBack: () -> Unit,
    onSubmitted: (SubmitResponse) -> Unit,
) {
    val today = remember { platform.today() }
    // What the parent typed is kept on this phone as they go, so a dropped connection or a closed page does not
    // lose it. The result slip and the consent tick are not kept; the draft goes once the application is sent.
    val draftKey = "apply-draft-${cls.slug}"
    val draft = remember(cls) { ApplyDraft.load(platform, draftKey, today) }
    val values = remember(cls) {
        mutableStateMapOf<String, String>().apply { putAll(ApplicationForm.defaults(cls, today.year)); draft?.let { putAll(it) } }
    }
    var restored by remember(cls) { mutableStateOf(draft != null) }
    val errors = remember(cls) { mutableStateMapOf<String, String>() }
    var step by remember(cls) { mutableIntStateOf(0) }
    var document by remember(cls) { mutableStateOf<PickedFile?>(null) }
    var consent by remember(cls) { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var banner by remember(cls) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val steps = listOf(
        "Learner",
        "Parent / guardian",
        when (cls) {
            EntryClass.S1 -> "PLE results"
            EntryClass.S5 -> "UCE & combination"
            else -> "Current school"
        },
        "Document & submit",
    )

    fun v(key: String) = values[key].orEmpty()
    fun set(key: String, value: String) {
        values[key] = value
        errors.remove(key)
        ApplyDraft.save(platform, draftKey, values, today)
    }

    /** Validates the current step with the shared Ugandan admission rules */
    fun validateStep(): Boolean {
        val all = ApplicationValidator.validate(ApplicationForm.build(cls, values), today).errors
        val forStep = all.filterKeys { ApplicationForm.stepOf(it) == step }.toMutableMap()
        if (step == 3) {
            if (document == null) forStep[Keys.DOCUMENT] = if (cls.isTransfer) "Upload the latest report card" else "Upload the result slip"
            if (!consent) forStep[Keys.CONSENT] = "Please tick to confirm the information is true"
        }
        errors.clear()
        errors.putAll(forStep)
        return forStep.isEmpty()
    }

    fun submit() {
        val doc = document ?: return
        submitting = true
        banner = null
        scope.launch {
            try {
                val response = api.submitApplication(ApplicationForm.build(cls, values), doc)
                ApplyDraft.clear(platform, draftKey)
                onSubmitted(response)
            } catch (e: ValidationException) {
                errors.clear()
                errors.putAll(e.errors)
                step = e.errors.keys.minOfOrNull { ApplicationForm.stepOf(it) } ?: step
                banner = "Please correct the highlighted fields."
            } catch (e: Throwable) {
                banner = "Could not submit. ${friendlyError(e, "Please check your internet connection and try again.")}"
            } finally {
                submitting = false
            }
        }
    }

    // ---------------- Header ----------------
    TextButton(onClick = onBack) { Text("« Choose a different class", color = Brand.Navy900) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brand.gradient).padding(if (compact) 18.dp else 26.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Eyebrow(if (cls.isMainIntake) "${cls.label} intake ${Admissions.INTAKE_YEAR}" else "Transfer / vacancy request", Brand.Gold)
        Heading(
            when (cls) {
                EntryClass.S1 -> "Senior One (S.1) Application"
                EntryClass.S5 -> "Senior Five (S.5) Application"
                else -> "${cls.label} Transfer Application"
            },
            if (compact) 24 else 30,
            Color.White,
        )
        Text("No application fee, commitment fee only after admission", color = Brand.OnDark, fontSize = 13.sp)
        // Step indicator
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { i, title ->
                val state = when {
                    i == step -> 0
                    i < step -> 1
                    else -> 2
                }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (state == 0) Color.White else Color.White.copy(alpha = if (state == 1) 0.22f else 0.08f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                ) {
                    Text(
                        if (state == 1) "✓ ${i + 1}" else "${i + 1}",
                        color = if (state == 0) Brand.Crimson else Brand.Gold, fontWeight = FontWeight.Bold, fontSize = 12.sp,
                    )
                    if (!compact) Text(title, color = if (state == 0) Brand.Navy900 else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }

    if (compact) Text("Step ${step + 1} of 4 - ${steps[step]}", color = Brand.Navy900, fontWeight = FontWeight.SemiBold)
    banner?.let { Notice(it, Brand.ErrBg, Brand.Err) }
    if (restored) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) {
                Notice("We kept what you typed earlier on this device. Check it, attach the document again, and continue.")
            }
            TextButton(onClick = {
                ApplyDraft.clear(platform, draftKey)
                values.clear()
                values.putAll(ApplicationForm.defaults(cls, today.year))
                errors.clear()
                step = 0
                restored = false
            }) { Text("Start again", color = Brand.Err) }
        }
    }

    // ---------------- Steps ----------------
    Card {
        when (step) {
            0 -> {
                SectionTitle("About the learner")
                FormField("Full name (as on the result slip)", v(Keys.FULL_NAME), { set(Keys.FULL_NAME, it) }, errors[Keys.FULL_NAME], placeholder = "e.g., ATUHAIRE Precious")
                FieldPair(
                    compact,
                    { FormField("Date of birth", v(Keys.DOB), { x -> set(Keys.DOB, x) }, errors[Keys.DOB], it, placeholder = "YYYY-MM-DD", hint = "Example: 2013-03-14") },
                    { FormField("Nationality", v(Keys.NATIONALITY), { x -> set(Keys.NATIONALITY, x) }, errors[Keys.NATIONALITY], it) },
                )
                FormField("Learner Identification Number (LIN)", v(Keys.LIN), { x -> set(Keys.LIN, x) }, errors[Keys.LIN], hint = "14 letters and numbers, e.g. U12FO221A12845 (from the school's EMIS records)")
                SelectField("Religion / denomination", School.religions.map { r -> r to r }, v(Keys.RELIGION), { x -> set(Keys.RELIGION, x) }, Modifier.fillMaxWidth(), errors[Keys.RELIGION])
                Text("Gender: Female (girls' school), All learners are boarders (full boarding school)", color = Brand.Muted, fontSize = 13.sp)
            }

            1 -> {
                SectionTitle("Parent / guardian")
                FieldPair(
                    compact,
                    { FormField("Full name", v(Keys.G_NAME), { x -> set(Keys.G_NAME, x) }, errors[Keys.G_NAME], it) },
                    { FormField("Relationship", v(Keys.G_RELATIONSHIP), { x -> set(Keys.G_RELATIONSHIP, x) }, errors[Keys.G_RELATIONSHIP], it, placeholder = "Mother, Father, Guardian…") },
                )
                FieldPair(
                    compact,
                    { FormField("Parent's National ID number (NIN)", v(Keys.G_NIN), { x -> set(Keys.G_NIN, x) }, errors[Keys.G_NIN], it, placeholder = "CM12345678ABCD", hint = "14 characters on the national ID, starting CM or CF") },
                    { FormField("Passport number", v(Keys.G_PASSPORT), { x -> set(Keys.G_PASSPORT, x) }, errors[Keys.G_PASSPORT], it, required = false, hint = "Only if the parent has no Ugandan national ID") },
                )
                val idLater = v(Keys.G_ID_TO_FOLLOW) == "on"
                Row(
                    Modifier.fillMaxWidth().clickable { set(Keys.G_ID_TO_FOLLOW, if (idLater) "" else "on"); errors.remove(Keys.G_NIN) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(idLater, { set(Keys.G_ID_TO_FOLLOW, if (it) "on" else ""); errors.remove(Keys.G_NIN) }, colors = CheckboxDefaults.colors(checkedColor = Brand.Crimson))
                    Text(
                        "ID to follow: the parent has no NIN or passport yet and will bring an ID to the school by reporting day",
                        fontSize = 13.sp, color = Brand.Navy900,
                    )
                }
                FieldPair(
                    compact,
                    { FormField("Phone number", v(Keys.G_PHONE), { x -> set(Keys.G_PHONE, x) }, errors[Keys.G_PHONE], it, placeholder = "0772 123456", keyboardType = KeyboardType.Phone) },
                    { FormField("Alternative phone", v(Keys.G_ALT_PHONE), { x -> set(Keys.G_ALT_PHONE, x) }, errors[Keys.G_ALT_PHONE], it, required = false, keyboardType = KeyboardType.Phone) },
                )
                FieldPair(
                    compact,
                    { FormField("Email", v(Keys.G_EMAIL), { x -> set(Keys.G_EMAIL, x) }, errors[Keys.G_EMAIL], it, required = false, keyboardType = KeyboardType.Email, hint = "To receive the confirmation and admission letter by email") },
                    { FormField("Home district", v(Keys.G_DISTRICT), { x -> set(Keys.G_DISTRICT, x) }, errors[Keys.G_DISTRICT], it) },
                )
                FormField("Home address / village", v(Keys.G_ADDRESS), { set(Keys.G_ADDRESS, it) }, errors[Keys.G_ADDRESS], placeholder = "e.g., Kizinda Village, Ishaka Division, Bushenyi")
            }

            2 -> when (cls) {
                EntryClass.S1 -> PleStep(compact, ::v, ::set, errors)
                EntryClass.S5 -> UceStep(compact, ::v, ::set, errors)
                else -> TransferStep(cls, compact, ::v, ::set, errors)
            }

            else -> {
                SectionTitle(if (cls.isTransfer) "Latest report card" else "Result slip")
                Text("PDF only - maximum 5 MB. Photos are not accepted: scan the document, or save it as a PDF (most phone scanner apps can).", color = Brand.Muted, fontSize = 14.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = {
                        platform.pickDocument { file ->
                            val isPdf = file.name.lowercase().endsWith(".pdf") && file.bytes.size > 4 &&
                                file.bytes[0] == '%'.code.toByte() && file.bytes[1] == 'P'.code.toByte() && file.bytes[2] == 'D'.code.toByte() && file.bytes[3] == 'F'.code.toByte()
                            if (!isPdf) {
                                errors[Keys.DOCUMENT] = "Only PDF files are accepted. Scan the document or save it as a PDF"
                            } else if (file.bytes.size > MAX_DOCUMENT_BYTES) {
                                errors[Keys.DOCUMENT] = "The file must be 5 MB or smaller"
                            } else {
                                document = file
                                errors.remove(Keys.DOCUMENT)
                            }
                        }
                    }) { Text(if (document == null) "Choose file" else "Replace file") }
                    document?.let { Text("✓ ${it.name} (${(it.bytes.size / 1024).coerceAtLeast(1)} KB)", color = Brand.Ok, fontSize = 14.sp) }
                }
                errors[Keys.DOCUMENT]?.let { Text(it, color = Brand.Err, fontSize = 13.sp) }

                SectionTitle("Check and confirm")
                Summary(cls, values)
                Row(
                    Modifier.fillMaxWidth().clickable { consent = !consent; errors.remove(Keys.CONSENT) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(consent, { consent = it; errors.remove(Keys.CONSENT) }, colors = CheckboxDefaults.colors(checkedColor = Brand.Crimson))
                    Text(
                        "I confirm that the information given is true.",
                        fontSize = 14.sp, color = Brand.Navy900,
                    )
                }
                errors[Keys.CONSENT]?.let { Text(it, color = Brand.Err, fontSize = 13.sp) }
            }
        }
    }

    // ---------------- Navigation ----------------
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (step > 0) OutlinedButton(onClick = { step -= 1; errors.clear() }) { Text("Back") }
        Row(Modifier.weight(1f)) {}
        if (step < 3) {
            Button(
                onClick = { if (validateStep()) step += 1 },
                colors = ButtonDefaults.buttonColors(containerColor = Brand.Fill, contentColor = Color.White),
                modifier = Modifier.height(48.dp),
            ) { Text("Continue »") }
        } else {
            Button(
                onClick = { if (validateStep()) submit() },
                enabled = !submitting,
                colors = ButtonDefaults.buttonColors(containerColor = Brand.CrimsonFill, contentColor = Color.White),
                modifier = Modifier.height(48.dp),
            ) { Text(if (submitting) "Submitting…" else "Submit application") }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontFamily = SerifFont, fontSize = 20.sp, color = Brand.Navy900)
}

@Composable
private fun PleStep(compact: Boolean, v: (String) -> String, set: (String, String) -> Unit, errors: Map<String, String>) {
    SectionTitle("Primary Leaving Examination (PLE) results")
    FormField("Primary school", v(Keys.PLE_SCHOOL), { set(Keys.PLE_SCHOOL, it) }, errors[Keys.PLE_SCHOOL])
    FieldPair(
        compact,
        { FormField("PLE centre number", v(Keys.PLE_CENTRE), { x -> set(Keys.PLE_CENTRE, x) }, errors[Keys.PLE_CENTRE], it, placeholder = "012345", keyboardType = KeyboardType.Number) },
        { FormField("PLE index number", v(Keys.PLE_INDEX), { x -> set(Keys.PLE_INDEX, x) }, errors[Keys.PLE_INDEX], it, placeholder = "012345/001") },
    )
    FormField("Year of PLE", v(Keys.PLE_YEAR), { set(Keys.PLE_YEAR, it) }, errors[Keys.PLE_YEAR], keyboardType = KeyboardType.Number)

    Text("Grades in the four PLE subjects", fontWeight = FontWeight.SemiBold, color = Brand.Navy900)
    Text("Every subject must be ${Ple.ONLINE_WEAKEST_GRADE} or better to apply online.", color = Brand.Muted, fontSize = 13.sp)
    Ple.subjects.indices.chunked(2).forEach { pair ->
        FieldPair(
            compact,
            { m -> GradeSelect(pair[0], v, set, m) },
            { m -> if (pair.size > 1) GradeSelect(pair[1], v, set, m) },
        )
    }
    val grades = Ple.subjects.mapIndexed { i, s -> s to v(Keys.pleGrade(i)) }.toMap()
    val aggregate = Ple.aggregate(grades)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Pill("Aggregate $aggregate", Brand.Fill, Brand.Gold, mono = true)
        Pill("Division ${Ple.division(aggregate)}", Brand.Navy50, Brand.Navy900)
        Text("calculated automatically", color = Brand.Muted, fontSize = 12.sp)
    }
    (Ple.onlineLimitMessage(grades) ?: errors[Keys.PLE_GRADES])?.let { Text(it, color = Brand.Err, fontSize = 13.sp) }
}

@Composable
private fun GradeSelect(index: Int, v: (String) -> String, set: (String, String) -> Unit, modifier: Modifier) {
    SelectField(Ple.subjects[index], Ple.grades.map { it to it }, v(Keys.pleGrade(index)), { set(Keys.pleGrade(index), it) }, modifier)
}

@Composable
private fun UceStep(compact: Boolean, v: (String) -> String, set: (String, String) -> Unit, errors: Map<String, String>) {
    SectionTitle("Is she in S.4 at Bweranyangi now?")
    listOf("yes" to "Yes, she is in S.4 at Bweranyangi", "" to "No, she is at another school").forEach { (value, text) ->
        Row(Modifier.fillMaxWidth().clickable { set(Keys.OWN_STUDENT, value) }, verticalAlignment = Alignment.CenterVertically) {
            RadioButton(v(Keys.OWN_STUDENT) == value, { set(Keys.OWN_STUDENT, value) }, colors = RadioButtonDefaults.colors(selectedColor = Brand.Crimson))
            Text(text, color = Brand.Navy900, fontSize = 14.sp)
        }
    }
    if (v(Keys.OWN_STUDENT) == "yes") {
        FormField("Her Bweranyangi admission number", v(Keys.OWN_ADMISSION), { set(Keys.OWN_ADMISSION, it) }, errors[Keys.OWN_ADMISSION], placeholder = "As on her report card")
    }
    SectionTitle("Uganda Certificate of Education (UCE) results")
    FormField("O' Level school", v(Keys.UCE_SCHOOL), { set(Keys.UCE_SCHOOL, it) }, errors[Keys.UCE_SCHOOL])
    FieldPair(
        compact,
        { FormField("UNEB centre number", v(Keys.UCE_CENTRE), { x -> set(Keys.UCE_CENTRE, x) }, errors[Keys.UCE_CENTRE], it, placeholder = "U0001") },
        { FormField("UCE index number", v(Keys.UCE_INDEX), { x -> set(Keys.UCE_INDEX, x) }, errors[Keys.UCE_INDEX], it, placeholder = "U0001/001") },
    )
    FormField("Year of UCE", v(Keys.UCE_YEAR), { set(Keys.UCE_YEAR, it) }, errors[Keys.UCE_YEAR], keyboardType = KeyboardType.Number)
    Text("Online applications take the new UCE results (${Uce.FIRST_NEW_YEAR} or later). For older results please contact the Admissions Office.", color = Brand.Muted, fontSize = 13.sp)

    SectionTitle("UCE grades")
    Text("Her grade in each subject, as on the result slip (A to E).", color = Brand.Muted, fontSize = 13.sp)
    val gradeOptions = listOf("" to "Choose…") + Uce.levels.map { it to it }
    Text("Compulsory subjects", color = Brand.Crimson, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    Uce.compulsory.indices.chunked(2).forEach { pair ->
        FieldPair(
            compact,
            { m -> SelectField(Uce.compulsory[pair[0]], gradeOptions, v(Keys.uceGrade(pair[0])), { x -> set(Keys.uceGrade(pair[0]), x) }, m) },
            { m -> if (pair.size > 1) SelectField(Uce.compulsory[pair[1]], gradeOptions, v(Keys.uceGrade(pair[1])), { x -> set(Keys.uceGrade(pair[1]), x) }, m) },
        )
    }
    Text("Optional subjects she took (one to three)", color = Brand.Crimson, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    repeat(Uce.MAX_ELECTIVES) { j ->
        FieldPair(
            compact,
            { m ->
                SelectField(
                    "Optional subject ${j + 1}", listOf("" to (if (j == 0) "Choose…" else "None")) + Uce.electives.map { it to it },
                    v(Keys.uceOptSubject(j)), { x -> set(Keys.uceOptSubject(j), x) }, m,
                )
            },
            { m -> SelectField("Grade", gradeOptions, v(Keys.uceOptGrade(j)), { x -> set(Keys.uceOptGrade(j), x) }, m) },
        )
    }
    errors[Keys.UCE_GRADES]?.let { Text(it, color = Brand.Err, fontSize = 13.sp) }

    // The combinations her grades qualify her for
    SectionTitle("Choose a subject combination")
    Text(
        "Sciences: B or better in each subject of the combination. Humanities: C or better. She can only take subjects she took at " +
            "O' Level, except Economics, which needs C or better in Mathematics. Every student also takes General Paper.",
        color = Brand.Muted, fontSize = 13.sp,
    )
    val grades = ApplicationForm.uceGrades(allFields(v))
    val complete = Uce.compulsory.all { it in grades } && grades.keys.any { it in Uce.electives }
    val eligible = if (complete) Uce.eligible(grades) else School.combinations
    if (!complete) Text("Choose her grades in all the compulsory subjects and at least one optional subject to see the combinations she qualifies for.", color = Brand.Navy900, fontSize = 13.sp)
    else if (eligible.isEmpty()) Text(Uce.NONE_ELIGIBLE, color = Brand.Err, fontSize = 13.sp)
    else Text("She qualifies for ${eligible.size} combination${if (eligible.size > 1) "s" else ""}. Choose the one for this application.", color = Brand.Ok, fontSize = 13.sp)
    // A combination chosen before the grades changed, that she no longer qualifies for, is cleared
    val stale = complete && v(Keys.COMBINATION).isNotEmpty() && eligible.none { it.code == v(Keys.COMBINATION) }
    LaunchedEffect(stale) { if (stale) set(Keys.COMBINATION, "") }
    UaceSection.entries.forEach { section ->
        val here = eligible.filter { it.section == section }
        if (here.isNotEmpty()) Text(section.label, color = Brand.Crimson, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
        here.forEach { c ->
            val selected = v(Keys.COMBINATION) == c.code
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (selected) Brand.Crimson50 else Brand.Surface)
                    .border(1.dp, if (selected) Brand.Crimson else Brand.Navy100, RoundedCornerShape(12.dp))
                    .clickable { set(Keys.COMBINATION, c.code) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected, { set(Keys.COMBINATION, c.code) }, colors = RadioButtonDefaults.colors(selectedColor = Brand.Crimson))
                Column {
                    Text(c.code, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, color = Brand.Navy900)
                    Text(c.subjectsText, color = Brand.Muted, fontSize = 13.sp)
                }
            }
        }
    }
    errors[Keys.COMBINATION]?.let { Text(it, color = Brand.Err, fontSize = 13.sp) }
}

/** The form fields the UCE grades are read from */
private fun allFields(v: (String) -> String): Map<String, String> = buildMap {
    Uce.compulsory.indices.forEach { put(Keys.uceGrade(it), v(Keys.uceGrade(it))) }
    repeat(Uce.MAX_ELECTIVES) { j -> put(Keys.uceOptSubject(j), v(Keys.uceOptSubject(j))); put(Keys.uceOptGrade(j), v(Keys.uceOptGrade(j))) }
}

@Composable
private fun TransferStep(cls: EntryClass, compact: Boolean, v: (String) -> String, set: (String, String) -> Unit, errors: Map<String, String>) {
    SectionTitle("Current school & reason for transfer")
    Notice("Places in ${cls.label} are offered only when vacancies arise. Submitting this form does not guarantee a place; shortlisted learners may be invited for an interview.")
    FormField("Current school", v(Keys.T_SCHOOL), { set(Keys.T_SCHOOL, it) }, errors[Keys.T_SCHOOL])
    FieldPair(
        compact,
        { FormField("Current class", v(Keys.T_CLASS), { x -> set(Keys.T_CLASS, x) }, errors[Keys.T_CLASS], it) },
        {
            if (cls == EntryClass.S6) {
                SelectField("Current A' Level combination", School.combinations.map { c -> c.code to c.code }, v(Keys.T_COMBINATION), { x -> set(Keys.T_COMBINATION, x) }, it, errors[Keys.T_COMBINATION])
            } else {
                FormField("Latest results summary", v(Keys.T_RESULTS), { x -> set(Keys.T_RESULTS, x) }, null, it, required = false, placeholder = "e.g., Term 2 average 78%")
            }
        },
    )
    FormField("Reason for transfer", v(Keys.T_REASON), { set(Keys.T_REASON, it) }, errors[Keys.T_REASON], singleLine = false)
}

@Composable
private fun Summary(cls: EntryClass, values: Map<String, String>) {
    val app = ApplicationForm.build(cls, values)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Navy50).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SummaryLine("Learner", "${app.learner.fullName}, born ${app.learner.dateOfBirth}")
        SummaryLine("LIN", app.learner.lin)
        SummaryLine("Parent", "${app.guardian.fullName}, ${app.guardian.phone}" + (app.guardian.idText.takeIf { it.isNotEmpty() }?.let { ", $it" } ?: ""))
        app.ple?.let { SummaryLine("PLE", "${it.indexNumber}, Aggregate ${it.aggregate}, Division ${it.division}") }
        app.uce?.let { SummaryLine("UCE", "${it.indexNumber}, " + Uce.summary(app.aLevel?.combinationCode, it.grades).ifEmpty { "levels not entered" }) }
        app.aLevel?.let { SummaryLine("Combination", "${it.combinationCode} - ${it.principals.joinToString(", ")} + ${it.subsidiary.label}") }
        app.transfer?.let { SummaryLine("Transfer", "From ${it.currentSchool} (${it.currentClass}) to ${cls.label}") }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row {
        Text("$label: ", color = Brand.Muted, fontSize = 14.sp)
        Text(value, color = Brand.Navy900, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

/** The unfinished application form kept on the parent's device (browser storage), for about a month at most */
private object ApplyDraft {
    private const val SAVED_ON = "_savedOn"
    // Plain text, one field per line: key, a tab, the value (line breaks inside a value kept as \n)
    private fun encode(map: Map<String, String>) = map.entries.joinToString("\n") { (k, v) ->
        k + "\t" + v.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", " ")
    }

    private fun decode(text: String): Map<String, String> = text.split("\n").mapNotNull { line ->
        val tab = line.indexOf('\t').takeIf { it > 0 } ?: return@mapNotNull null
        line.substring(0, tab) to line.substring(tab + 1).replace("\\n", "\n").replace("\\\\", "\\")
    }.toMap()

    private fun iso(d: ug.bweranyangi.shared.validation.SimpleDate) = ug.bweranyangi.portal.staff.isoDate(d.year, d.month, d.day)

    fun load(platform: PortalPlatform, key: String, today: ug.bweranyangi.shared.validation.SimpleDate): Map<String, String>? = runCatching {
        val map = decode(platform.storageGet(key) ?: return null)
        // Older than about a month: start fresh
        val saved = map[SAVED_ON].orEmpty().split('-').mapNotNull { it.toIntOrNull() }
        fun days(y: Int, m: Int, d: Int) = y * 372 + m * 31 + d
        if (saved.size != 3 || days(today.year, today.month, today.day) - days(saved[0], saved[1], saved[2]) > 31) {
            platform.storageSet(key, null)
            return null
        }
        map - SAVED_ON
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    fun save(platform: PortalPlatform, key: String, values: Map<String, String>, today: ug.bweranyangi.shared.validation.SimpleDate) {
        runCatching { platform.storageSet(key, encode(values + (SAVED_ON to iso(today)))) }
    }

    fun clear(platform: PortalPlatform, key: String) {
        runCatching { platform.storageSet(key, null) }
    }
}

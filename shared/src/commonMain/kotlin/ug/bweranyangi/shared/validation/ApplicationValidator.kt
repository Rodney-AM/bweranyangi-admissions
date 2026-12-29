package ug.bweranyangi.shared.validation

import ug.bweranyangi.shared.model.ALevelChoice
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.Ple
import ug.bweranyangi.shared.model.PleResults
import ug.bweranyangi.shared.model.Subsidiary
import ug.bweranyangi.shared.model.TransferDetails
import ug.bweranyangi.shared.model.Uce
import ug.bweranyangi.shared.model.UceResults
import ug.bweranyangi.shared.school.School

/**
 * Ugandan admission rules, shared by the website (server-side) and every app (client-side).
 * Errors are keyed by field name, e.g. "learner.fullName".
 */
class ValidationResult(val errors: Map<String, String>) {
    val isValid: Boolean get() = errors.isEmpty()
    operator fun get(field: String): String? = errors[field]
}

object ApplicationValidator {
    private val namePattern = Regex("^[\\p{L}\\p{M}'\\-\\s.]{3,100}$")
    private val ugPhone = Regex("^\\+256[237]\\d{8}$")
    /** Learner Identification Number (EMIS): exactly 14 letters and numbers, e.g. U12FO221A12845 */
    private val lin = Regex("^[A-Z0-9]{14}$")
    /** Ugandan National Identification Number: 14 characters, CM (male) or CF (female) then 12 letters / numbers */
    private val nin = Regex("^C[MF][A-Z0-9]{12}$")

    /** NIN as stored: capitals, no spaces */
    fun normaliseNin(raw: String): String = raw.filter { !it.isWhitespace() }.uppercase()

    /** True for a well-formed NIN such as CM12345678ABCD */
    fun isValidNin(raw: String): Boolean = nin.matches(normaliseNin(raw))

    const val NIN_MESSAGE = "Enter the parent's NIN: 14 characters starting CM or CF, e.g. CM12345678ABCD"
    const val ID_MISSING = "Enter the parent's NIN, a passport number if the parent has no Ugandan national ID, or tick \"ID to follow\""

    /** Passport numbers differ by country (e.g. A00123456, PC123456): 6 to 15 letters and numbers */
    private val passport = Regex("^[A-Z0-9]{6,15}$")

    fun isValidPassport(raw: String): Boolean = passport.matches(normaliseNin(raw))

    const val ID_TO_FOLLOW_LABEL = "The parent has no NIN or passport yet: the ID will be brought to the school before or on reporting day"

    /**
     * The parent's ID: a valid NIN, or (only when no NIN is given) a valid passport number.
     * With [idToFollow] both may be left empty; anything typed must still be valid. Null = fine
     */
    fun parentIdError(nin: String?, passportNo: String?, idToFollow: Boolean = false): Pair<String, String>? {
        val n = normaliseNin(nin.orEmpty())
        val p = normaliseNin(passportNo.orEmpty())
        return when {
            n.isNotEmpty() -> if (isValidNin(n)) null else "guardian.nin" to NIN_MESSAGE
            p.isNotEmpty() -> if (isValidPassport(p)) null else "guardian.passport" to "Enter the passport number: 6 to 15 letters and numbers, no spaces"
            idToFollow -> null
            else -> "guardian.nin" to ID_MISSING
        }
    }
    private val email = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
    private val isoDate = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")
    private val pleCentre = Regex("^\\d{5,6}$")
    private val pleIndex = Regex("^\\d{5,6}/\\d{3}$")
    private val unebCentre = Regex("^U\\d{4}$")
    private val uceIndex = Regex("^U\\d{4}/\\d{3,4}$")

    /** Normalise a Ugandan phone typed as 0772…, 772… or +256772… to E.164 */
    fun normalisePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() || it == '+' }
        return when {
            digits.startsWith("+256") -> digits
            digits.startsWith("256") -> "+$digits"
            digits.startsWith("0") && digits.length == 10 -> "+256" + digits.drop(1)
            digits.length == 9 -> "+256$digits"
            else -> digits
        }
    }

    fun validate(app: Application, today: SimpleDate): ValidationResult {
        val e = linkedMapOf<String, String>()
        validateLearner(app.learner, app.entryClass, today, e)
        validateGuardian(app.guardian, e)
        when {
            app.entryClass == EntryClass.S1 ->
                app.ple?.let { validatePle(it, today, e) } ?: e.put("ple", "PLE results are required for S.1")
            app.entryClass == EntryClass.S5 -> {
                app.uce?.let { validateUce(it, app.aLevel?.combinationCode, today, e) } ?: e.put("uce", "UCE results are required for S.5")
                app.returning?.let { r ->
                    if (r.admissionNumber.isBlank()) e["uce.ownAdmission"] = "Enter her Bweranyangi admission number (on her report card or school ID)"
                    else if (r.admissionNumber.length > 30) e["uce.ownAdmission"] = "The admission number is too long"
                }
                app.aLevel?.let { validateALevel(it, e) } ?: run { if ("aLevel.combinationCode" !in e) e["aLevel.combinationCode"] = "Choose a subject combination" }
            }
            else -> app.transfer?.let { validateTransfer(it, app.entryClass, e) }
                ?: e.put("transfer", "Transfer details are required")
        }
        return ValidationResult(e)
    }

    private fun validateLearner(l: Learner, cls: EntryClass, today: SimpleDate, e: MutableMap<String, String>) {
        if (!namePattern.matches(l.fullName.trim())) e["learner.fullName"] = "Enter the full name (letters only, at least 3 characters)"
        val (minAge, maxAge) = when (cls) {
            EntryClass.S1 -> 9 to 16
            EntryClass.S2, EntryClass.S3, EntryClass.S4 -> 10 to 20
            EntryClass.S5, EntryClass.S6 -> 13 to 24
        }
        val dob = SimpleDate.parse(l.dateOfBirth)
        if (dob == null) e["learner.dateOfBirth"] = "Enter the date of birth"
        else {
            val age = today.yearsSince(dob)
            if (age < minAge || age > maxAge) e["learner.dateOfBirth"] = "Age must be between $minAge and $maxAge years for ${cls.label}"
        }
        if (l.nationality.trim().length < 2) e["learner.nationality"] = "Nationality is required"
        if (!lin.matches(l.lin.trim().uppercase())) e["learner.lin"] = "The LIN has exactly 14 letters and numbers, e.g. U12FO221A12845 (no spaces)"
        l.nin?.takeIf { it.isNotBlank() }?.let { if (!isValidNin(it)) e["learner.nin"] = "Invalid NIN format" }
        if (l.religion !in School.religions) e["learner.religion"] = "Select religion / denomination"
    }

    /** The first problem with corrected contact details (numbers already normalised), or null */
    fun contactError(phone: String, altPhone: String, mail: String): String? = when {
        !ugPhone.matches(phone) -> "Enter a Ugandan mobile number for the parent, e.g. 0772 123456"
        altPhone.isNotBlank() && !ugPhone.matches(altPhone) -> "The other phone number is not a valid Ugandan number"
        altPhone.isNotBlank() && altPhone == phone -> "The other phone number is the same as the main one"
        mail.isNotBlank() && !email.matches(mail.trim()) -> "Enter a valid email address, or leave it blank"
        else -> null
    }

    private fun validateGuardian(g: Guardian, e: MutableMap<String, String>) {
        if (!namePattern.matches(g.fullName.trim())) e["guardian.fullName"] = "Enter the parent / guardian's full name"
        if (g.relationship.trim().length < 2) e["guardian.relationship"] = "Relationship is required (e.g. Mother)"
        if (!ugPhone.matches(g.phone)) e["guardian.phone"] = "Enter a Ugandan mobile number, e.g. 0772 123456"
        g.altPhone?.takeIf { it.isNotBlank() }?.let { if (!ugPhone.matches(it)) e["guardian.altPhone"] = "Enter a valid Ugandan number" }
        g.email?.takeIf { it.isNotBlank() }?.let { if (!email.matches(it.trim())) e["guardian.email"] = "Enter a valid email address" }
        // Required: the parent's national ID (NIN), or a passport number for a parent without one
        parentIdError(g.nin, g.passport, g.idToFollow)?.let { (key, message) -> e[key] = message }
        if (g.district.trim().length < 2) e["guardian.district"] = "Home district is required"
        if (g.address.trim().length < 5) e["guardian.address"] = "Home address / village is required"
    }

    private fun validatePle(p: PleResults, today: SimpleDate, e: MutableMap<String, String>) {
        if (p.primarySchool.trim().length < 3) e["ple.primarySchool"] = "Primary school name is required"
        if (!pleCentre.matches(p.centreNumber.trim())) e["ple.centreNumber"] = "PLE centre number is 5-6 digits, e.g. 012345"
        if (!pleIndex.matches(p.indexNumber.trim())) e["ple.indexNumber"] = "PLE index number looks like 012345/001"
        else if (!p.indexNumber.startsWith(p.centreNumber.trim() + "/")) e["ple.indexNumber"] = "Index number must begin with the centre number"
        if (p.examYear !in 2020..today.year) e["ple.examYear"] = "PLE year must be between 2020 and ${today.year}"
        if (Ple.subjects.any { p.grades[it] !in Ple.grades }) e["ple.grades"] = "Enter grades for all four PLE subjects"
        else Ple.onlineLimitMessage(p.grades)?.let { e["ple.grades"] = it }
    }

    private fun validateUce(u: UceResults, combination: String?, today: SimpleDate, e: MutableMap<String, String>) {
        if (u.previousSchool.trim().length < 3) e["uce.previousSchool"] = "O' Level school name is required"
        if (!unebCentre.matches(u.centreNumber.trim().uppercase())) e["uce.centreNumber"] = "UNEB centre number looks like U0001"
        if (!uceIndex.matches(u.indexNumber.trim().uppercase())) e["uce.indexNumber"] = "UCE index number looks like U0001/001"
        else if (!u.indexNumber.uppercase().startsWith(u.centreNumber.trim().uppercase() + "/")) e["uce.indexNumber"] = "Index number must begin with the centre number"
        if (u.examYear !in Uce.FIRST_NEW_YEAR..today.year) {
            e["uce.examYear"] = if (u.examYear in 1990 until Uce.FIRST_NEW_YEAR) {
                "Online applications take the new UCE results (${Uce.FIRST_NEW_YEAR} or later). For older results please contact the school's Admissions Office"
            } else "UCE year must be between ${Uce.FIRST_NEW_YEAR} and ${today.year}"
        }
        val grades = Uce.clean(u.grades)
        val missing = Uce.compulsory.filter { it !in grades }
        val optional = grades.keys.filter { it in Uce.electives }
        when {
            missing.isNotEmpty() -> e["uce.grades"] = "Choose her grade (A to E, as on the result slip) in " + missing.joinToString(", ")
            optional.size < Uce.MIN_ELECTIVES -> e["uce.grades"] = "Choose the optional subject she took at UCE and her grade in it"
            optional.size > Uce.MAX_ELECTIVES -> e["uce.grades"] = "Enter at most ${Uce.MAX_ELECTIVES} optional subjects"
        }
        if ("uce.grades" !in e) {
            when {
                Uce.eligible(grades).isEmpty() -> e["aLevel.combinationCode"] = Uce.NONE_ELIGIBLE
                combination == null -> e["aLevel.combinationCode"] = "Choose a combination. She qualifies for: " + Uce.eligible(grades).joinToString(", ") { it.code }
                else -> Uce.limitMessage(combination, grades)?.let { e["aLevel.combinationCode"] = it }
            }
        }
    }

    private fun validateALevel(a: ALevelChoice, e: MutableMap<String, String>) {
        if (School.combination(a.combinationCode) == null) e["aLevel.combinationCode"] = "Choose one of the school's combinations"
        if (a.principals.distinct().size != 3) e["aLevel.combinationCode"] = "Three different principal subjects are required"
        // UNEB rule: Principal Mathematics cannot be combined with Subsidiary Mathematics
        if ("Mathematics" in a.principals && a.subsidiary == Subsidiary.SubMath) {
            e["aLevel.combinationCode"] = "Principal Mathematics must be taken with Sub-ICT, not Sub-Math"
        }
    }

    private fun validateTransfer(t: TransferDetails, cls: EntryClass, e: MutableMap<String, String>) {
        if (t.currentSchool.trim().length < 3) e["transfer.currentSchool"] = "Current school is required"
        if (t.currentClass.trim().length < 2) e["transfer.currentClass"] = "Current class is required"
        if (t.reason.trim().length < 10) e["transfer.reason"] = "Please give a short reason (at least 10 characters)"
        if (cls == EntryClass.S6 && School.combination(t.currentCombination) == null) {
            e["transfer.currentCombination"] = "S.6 transfers must match one of the school's combinations"
        }
    }
}

/** Minimal calendar date so validation needs no extra libraries on any platform. */
data class SimpleDate(val year: Int, val month: Int, val day: Int) {
    fun yearsSince(other: SimpleDate): Int {
        var years = year - other.year
        if (month < other.month || (month == other.month && day < other.day)) years--
        return years
    }

    companion object {
        fun parse(iso: String?): SimpleDate? {
            val m = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$").matchEntire(iso?.trim() ?: return null) ?: return null
            val (y, mo, d) = m.destructured
            val date = SimpleDate(y.toInt(), mo.toInt(), d.toInt())
            return date.takeIf { date.month in 1..12 && date.day in 1..31 }
        }
    }
}

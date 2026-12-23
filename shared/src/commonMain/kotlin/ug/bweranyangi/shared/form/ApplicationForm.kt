package ug.bweranyangi.shared.form

import ug.bweranyangi.shared.model.ALevelChoice
import ug.bweranyangi.shared.model.Application
import ug.bweranyangi.shared.model.EntryClass
import ug.bweranyangi.shared.model.Guardian
import ug.bweranyangi.shared.model.Learner
import ug.bweranyangi.shared.model.Ple
import ug.bweranyangi.shared.model.PleResults
import ug.bweranyangi.shared.model.Residence
import ug.bweranyangi.shared.model.TransferDetails
import ug.bweranyangi.shared.model.Uce
import ug.bweranyangi.shared.model.UceResults
import ug.bweranyangi.shared.school.Admissions
import ug.bweranyangi.shared.school.School
import ug.bweranyangi.shared.validation.ApplicationValidator

/**
 * The application form as flat key/value fields - the single mapping used by the HTML form,
 * the Compose web portal and (later) the Android/iOS apps. Keys match validation error keys.
 */
object ApplicationForm {
    object Keys {
        const val FULL_NAME = "learner.fullName"
        const val DOB = "learner.dateOfBirth"
        const val NATIONALITY = "learner.nationality"
        const val LIN = "learner.lin"
        const val NIN = "learner.nin"
        const val RELIGION = "learner.religion"
        const val RESIDENCE = "residence"

        const val G_NAME = "guardian.fullName"
        const val G_RELATIONSHIP = "guardian.relationship"
        const val G_PHONE = "guardian.phone"
        const val G_ALT_PHONE = "guardian.altPhone"
        const val G_EMAIL = "guardian.email"
        const val G_NIN = "guardian.nin"
        const val G_PASSPORT = "guardian.passport"
        /** "on" when the parent will bring the ID later (no NIN or passport yet) */
        const val G_ID_TO_FOLLOW = "guardian.idToFollow"
        const val G_DISTRICT = "guardian.district"
        const val G_ADDRESS = "guardian.address"

        const val PLE_SCHOOL = "ple.primarySchool"
        const val PLE_CENTRE = "ple.centreNumber"
        const val PLE_INDEX = "ple.indexNumber"
        const val PLE_YEAR = "ple.examYear"
        fun pleGrade(i: Int) = "ple.grade.$i"
        const val PLE_GRADES = "ple.grades"

        const val UCE_SCHOOL = "uce.previousSchool"
        const val UCE_CENTRE = "uce.centreNumber"
        const val UCE_INDEX = "uce.indexNumber"
        const val UCE_YEAR = "uce.examYear"
        /** Grade (A-E) in compulsory subject number i of [Uce.compulsory] */
        fun uceGrade(i: Int) = "uce.grade.$i"
        /** Optional subject number j (0 or 1): which subject, and her grade */
        fun uceOptSubject(j: Int) = "uce.opt.$j.subject"
        fun uceOptGrade(j: Int) = "uce.opt.$j.grade"
        const val UCE_GRADES = "uce.grades"
        /** "yes" when she is in S.4 at Bweranyangi now, and her admission number */
        const val OWN_STUDENT = "uce.ownStudent"
        const val OWN_ADMISSION = "uce.ownAdmission"
        const val COMBINATION = "aLevel.combinationCode"

        const val T_SCHOOL = "transfer.currentSchool"
        const val T_CLASS = "transfer.currentClass"
        const val T_REASON = "transfer.reason"
        const val T_COMBINATION = "transfer.currentCombination"
        const val T_RESULTS = "transfer.lastResults"

        const val DOCUMENT = "document"
        const val CONSENT = "consent"
    }

    /** Sensible starting values for a new form */
    fun defaults(cls: EntryClass, currentYear: Int): Map<String, String> = buildMap {
        put(Keys.NATIONALITY, "Ugandan")
        put(Keys.RELIGION, School.religions.first())
        put(Keys.RESIDENCE, Residence.Boarding.name)
        put(Keys.G_DISTRICT, "Bushenyi")
        when (cls) {
            EntryClass.S1 -> {
                put(Keys.PLE_YEAR, (currentYear - 1).toString())
                Ple.subjects.indices.forEach { put(Keys.pleGrade(it), "D1") }
            }
            EntryClass.S5 -> {
                put(Keys.UCE_YEAR, (currentYear - 1).toString())
            }
            else -> put(Keys.T_CLASS, cls.previousClass)
        }
    }

    /** Which wizard step a field (or error key) belongs to: 0 learner, 1 parent, 2 results, 3 document */
    fun stepOf(key: String): Int = when {
        key.startsWith("learner.") || key == Keys.RESIDENCE -> 0
        key.startsWith("guardian.") -> 1
        key.startsWith("ple") || key.startsWith("uce") || key.startsWith("aLevel") || key.startsWith("transfer") -> 2
        else -> 3
    }

    /** Her UCE grades from the form: compulsory subjects, then the optional ones she chose (blanks left out) */
    fun uceGrades(f: Map<String, String>): Map<String, String> = buildMap {
        fun grade(key: String) = f[key]?.trim()?.uppercase()?.takeIf { it in Uce.levels }
        Uce.compulsory.forEachIndexed { i, subject -> grade(Keys.uceGrade(i))?.let { put(subject, it) } }
        repeat(Uce.MAX_ELECTIVES) { j ->
            val subject = f[Keys.uceOptSubject(j)]?.trim().orEmpty()
            if (subject in Uce.electives) grade(Keys.uceOptGrade(j))?.let { put(subject, it) }
        }
    }

    fun build(
        cls: EntryClass,
        f: Map<String, String>,
        id: String = "new",
        now: String = "",
    ): Application {
        fun s(key: String) = f[key]?.trim().orEmpty()
        fun opt(key: String) = s(key).takeIf { it.isNotEmpty() }
        val combo = School.combination(opt(Keys.COMBINATION))

        return Application(
            id = id,
            entryClass = cls,
            learner = Learner(
                fullName = s(Keys.FULL_NAME),
                dateOfBirth = s(Keys.DOB),
                nationality = s(Keys.NATIONALITY).ifEmpty { "Ugandan" },
                lin = s(Keys.LIN).uppercase(),
                nin = opt(Keys.NIN)?.uppercase(),
                religion = s(Keys.RELIGION),
            ),
            guardian = Guardian(
                fullName = s(Keys.G_NAME),
                relationship = s(Keys.G_RELATIONSHIP),
                phone = ApplicationValidator.normalisePhone(s(Keys.G_PHONE)),
                altPhone = opt(Keys.G_ALT_PHONE)?.let(ApplicationValidator::normalisePhone),
                email = opt(Keys.G_EMAIL),
                district = s(Keys.G_DISTRICT),
                address = s(Keys.G_ADDRESS),
                nin = ApplicationValidator.normaliseNin(s(Keys.G_NIN)).ifEmpty { null },
                passport = ApplicationValidator.normaliseNin(s(Keys.G_PASSPORT)).ifEmpty { null },
                idToFollow = s(Keys.G_ID_TO_FOLLOW) == "on",
            ),
            // Full boarding school: every learner is a boarder
            residence = Residence.Boarding,
            ple = if (cls == EntryClass.S1) PleResults(
                primarySchool = s(Keys.PLE_SCHOOL),
                centreNumber = s(Keys.PLE_CENTRE),
                indexNumber = s(Keys.PLE_INDEX),
                examYear = s(Keys.PLE_YEAR).toIntOrNull() ?: 0,
                grades = Ple.subjects.mapIndexed { i, subject -> subject to s(Keys.pleGrade(i)) }.toMap(),
            ) else null,
            uce = if (cls == EntryClass.S5) UceResults(
                // A Bweranyangi girl's O' Level school is Bweranyangi
                previousSchool = s(Keys.UCE_SCHOOL).ifEmpty { if (s(Keys.OWN_STUDENT) == "yes") School.NAME else "" },
                centreNumber = s(Keys.UCE_CENTRE).uppercase(),
                indexNumber = s(Keys.UCE_INDEX).uppercase(),
                examYear = s(Keys.UCE_YEAR).toIntOrNull() ?: 0,
                grades = uceGrades(f),
            ) else null,
            returning = if (cls == EntryClass.S5 && s(Keys.OWN_STUDENT) == "yes") {
                ug.bweranyangi.shared.model.ReturningStudent(s(Keys.OWN_ADMISSION).uppercase().replace(Regex("\\s+"), ""))
            } else null,
            aLevel = if (cls == EntryClass.S5 && combo != null) {
                ALevelChoice(combo.code, combo.section, combo.principals, combo.subsidiary)
            } else null,
            transfer = if (cls.isTransfer) TransferDetails(
                currentSchool = s(Keys.T_SCHOOL),
                currentClass = s(Keys.T_CLASS),
                reason = s(Keys.T_REASON),
                currentCombination = opt(Keys.T_COMBINATION),
                lastResults = opt(Keys.T_RESULTS),
            ) else null,
            createdAt = now,
            updatedAt = now,
        )
    }
}

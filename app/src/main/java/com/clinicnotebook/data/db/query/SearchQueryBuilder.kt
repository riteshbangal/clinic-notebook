package com.clinicnotebook.data.db.query

import com.clinicnotebook.domain.model.DateRange
import java.util.Locale

/** SQL text plus positional bind arguments. Free of Android types so it can be unit tested on the JVM. */
data class SqlQuery(val sql: String, val args: List<Any>)

/** Everything that narrows a list of consultations: history screens, search and the dashboard. */
data class ConsultationFilter(
    val text: String = "",
    val patientId: Long? = null,
    val range: DateRange = DateRange(),
    val newestFirst: Boolean = true,
    val limit: Int = DEFAULT_LIMIT,
) {
    companion object {
        const val DEFAULT_LIMIT = 500
    }
}

/** Column lists shared by every list query so the result always matches the Room projection classes. */
object ConsultationSql {
    const val SUMMARY_COLUMNS =
        "c.id AS id, c.patient_id AS patient_id, p.name AS patient_name, p.patient_code AS patient_code, " +
            "c.consultation_date AS consultation_date, substr(c.symptoms, 1, 160) AS symptoms_preview, " +
            "c.diagnosis AS diagnosis, c.outcome AS outcome, " +
            "(SELECT group_concat(m.medicine_name || CASE WHEN m.potency = '' THEN '' ELSE ' ' || m.potency END, ', ') " +
            "FROM prescriptions m WHERE m.consultation_id = c.id) AS medicines"

    const val FROM_CONSULTATIONS_WITH_PATIENT =
        " FROM consultations c INNER JOIN patients p ON p.id = c.patient_id"

    const val PATIENT_LIST_COLUMNS =
        "p.*, " +
            "(SELECT COUNT(*) FROM consultations c WHERE c.patient_id = p.id) AS consultation_count, " +
            "(SELECT MAX(c.consultation_date) FROM consultations c WHERE c.patient_id = p.id) AS last_consultation_date"
}

/**
 * Builds keyword searches as parameterised LIKE queries.
 *
 * Every whitespace-separated term must match at least one searchable column (AND across terms,
 * OR across columns). User input is only ever bound as an argument, never concatenated into SQL,
 * and LIKE wildcards in the input are escaped so "100%" matches literally.
 *
 * LIKE scans are fast enough for a single practitioner's records (tens of thousands of rows).
 * A full-text index can replace this later without changing callers.
 */
object SearchQueryBuilder {
    const val MAX_TERMS = 8
    const val MAX_LIMIT = 5_000

    private val WHITESPACE = Regex("\\s+")

    val CONSULTATION_TEXT_COLUMNS = listOf(
        "p.name", "p.patient_code",
        "c.symptoms", "c.observations", "c.diagnosis", "c.test_results",
        "c.advice", "c.follow_up", "c.outcome_notes", "c.notes",
    )
    val MEDICINE_TEXT_COLUMNS = listOf("m.medicine_name", "m.potency")
    val PATIENT_TEXT_COLUMNS = listOf("p.name", "p.patient_code", "p.medical_history")

    fun tokenize(text: String): List<String> =
        text.trim()
            .split(WHITESPACE)
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(MAX_TERMS)

    fun escapeLike(term: String): String = buildString(term.length + 4) {
        for (ch in term) {
            if (ch == '\\' || ch == '%' || ch == '_') append('\\')
            append(ch)
        }
    }

    fun containsPattern(term: String): String = "%" + escapeLike(term) + "%"

    private fun anyColumnLike(columns: List<String>): String =
        columns.joinToString(separator = " OR ") { "$it LIKE ? ESCAPE '\\'" }

    fun consultations(filter: ConsultationFilter): SqlQuery {
        val conditions = mutableListOf<String>()
        val args = mutableListOf<Any>()

        filter.patientId?.let {
            conditions += "c.patient_id = ?"
            args += it
        }
        val range = filter.range.normalized()
        range.from?.let {
            conditions += "c.consultation_date >= ?"
            args += it.toEpochDay()
        }
        range.to?.let {
            conditions += "c.consultation_date <= ?"
            args += it.toEpochDay()
        }

        val termClause = "(" + anyColumnLike(CONSULTATION_TEXT_COLUMNS) +
            " OR EXISTS (SELECT 1 FROM prescriptions m WHERE m.consultation_id = c.id AND (" +
            anyColumnLike(MEDICINE_TEXT_COLUMNS) + ")))"
        for (term in tokenize(filter.text)) {
            conditions += termClause
            val pattern = containsPattern(term)
            repeat(CONSULTATION_TEXT_COLUMNS.size + MEDICINE_TEXT_COLUMNS.size) { args += pattern }
        }

        val order = if (filter.newestFirst) "DESC" else "ASC"
        val sql = buildString {
            append("SELECT ").append(ConsultationSql.SUMMARY_COLUMNS)
            append(ConsultationSql.FROM_CONSULTATIONS_WITH_PATIENT)
            if (conditions.isNotEmpty()) append(" WHERE ").append(conditions.joinToString(separator = " AND "))
            append(" ORDER BY c.consultation_date ").append(order).append(", c.id ").append(order)
            append(" LIMIT ").append(filter.limit.coerceIn(1, MAX_LIMIT))
        }
        return SqlQuery(sql, args)
    }

    fun patients(text: String, limit: Int): SqlQuery {
        val terms = tokenize(text)
        val args = mutableListOf<Any>()
        val sql = buildString {
            append("SELECT ").append(ConsultationSql.PATIENT_LIST_COLUMNS).append(" FROM patients p")
            if (terms.isNotEmpty()) {
                append(" WHERE ")
                append(terms.joinToString(separator = " AND ") { "(" + anyColumnLike(PATIENT_TEXT_COLUMNS) + ")" })
                for (term in terms) {
                    val pattern = containsPattern(term)
                    repeat(PATIENT_TEXT_COLUMNS.size) { args += pattern }
                }
            }
            append(" ORDER BY p.name COLLATE NOCASE ASC, p.id ASC")
            append(" LIMIT ").append(limit.coerceIn(1, MAX_LIMIT))
        }
        return SqlQuery(sql, args)
    }
}

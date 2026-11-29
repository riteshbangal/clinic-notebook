package com.clinicnotebook

import com.clinicnotebook.data.db.query.ConsultationFilter
import com.clinicnotebook.data.db.query.ConsultationSql
import com.clinicnotebook.data.db.query.SearchQueryBuilder
import com.clinicnotebook.domain.model.DateRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SearchQueryBuilderTest {

    private val perTermArgs =
        SearchQueryBuilder.CONSULTATION_TEXT_COLUMNS.size + SearchQueryBuilder.MEDICINE_TEXT_COLUMNS.size

    @Test
    fun tokenize_splitsOnWhitespace_dropsBlanksAndCaseInsensitiveDuplicates() {
        assertEquals(listOf("Arnica", "30C"), SearchQueryBuilder.tokenize("  Arnica \t 30C  arnica "))
        assertEquals(emptyList<String>(), SearchQueryBuilder.tokenize("   "))
    }

    @Test
    fun tokenize_capsNumberOfTerms() {
        val many = (1..20).joinToString(" ") { "t$it" }
        assertEquals(SearchQueryBuilder.MAX_TERMS, SearchQueryBuilder.tokenize(many).size)
    }

    @Test
    fun escapeLike_escapesWildcardsAndEscapeCharacter() {
        assertEquals("100\\%", SearchQueryBuilder.escapeLike("100%"))
        assertEquals("a\\_b", SearchQueryBuilder.escapeLike("a_b"))
        assertEquals("c:\\\\x", SearchQueryBuilder.escapeLike("c:\\x"))
        assertEquals("%100\\%%", SearchQueryBuilder.containsPattern("100%"))
    }

    @Test
    fun consultations_withoutFilters_hasNoWhereClauseOrArgs() {
        val q = SearchQueryBuilder.consultations(ConsultationFilter())
        // The column list contains correlated sub-queries; only the main query must be unfiltered.
        assertFalse(q.sql.substringAfter(ConsultationSql.FROM_CONSULTATIONS_WITH_PATIENT).contains("WHERE"))
        assertTrue(q.args.isEmpty())
        assertTrue(q.sql.endsWith("ORDER BY c.consultation_date DESC, c.id DESC LIMIT 500"))
    }

    @Test
    fun consultations_neverInlinesUserText_andBindsOneArgPerPlaceholder() {
        val text = "headache'; DROP TABLE patients; --"
        val q = SearchQueryBuilder.consultations(ConsultationFilter(text = text))
        assertFalse(q.sql.contains("DROP TABLE"))
        assertEquals(q.sql.count { it == '?' }, q.args.size)
        assertEquals(SearchQueryBuilder.tokenize(text).size * perTermArgs, q.args.size)
    }

    @Test
    fun consultations_bindsPatientAndDatesBeforeTermsInOrder() {
        val q = SearchQueryBuilder.consultations(
            ConsultationFilter(
                text = "fever",
                patientId = 7,
                range = DateRange(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)),
                newestFirst = false,
                limit = 20,
            ),
        )
        assertEquals(7L, q.args[0])
        assertEquals(LocalDate.of(2026, 1, 1).toEpochDay(), q.args[1])
        assertEquals(LocalDate.of(2026, 1, 31).toEpochDay(), q.args[2])
        assertEquals("%fever%", q.args[3])
        assertEquals(3 + perTermArgs, q.args.size)
        assertEquals(q.sql.count { it == '?' }, q.args.size)
        assertTrue(q.sql.contains("ORDER BY c.consultation_date ASC, c.id ASC LIMIT 20"))
    }

    @Test
    fun consultations_swapsReversedDateRange() {
        val q = SearchQueryBuilder.consultations(
            ConsultationFilter(range = DateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 1, 1))),
        )
        assertEquals(listOf<Any>(LocalDate.of(2026, 1, 1).toEpochDay(), LocalDate.of(2026, 3, 1).toEpochDay()), q.args)
    }

    @Test
    fun consultations_clampsLimit() {
        assertTrue(SearchQueryBuilder.consultations(ConsultationFilter(limit = 0)).sql.endsWith("LIMIT 1"))
        assertTrue(
            SearchQueryBuilder.consultations(ConsultationFilter(limit = 1_000_000)).sql
                .endsWith("LIMIT ${SearchQueryBuilder.MAX_LIMIT}"),
        )
    }

    @Test
    fun patients_matchesEveryTermAcrossNameCodeAndHistory() {
        val q = SearchQueryBuilder.patients("asha P-0001", 50)
        assertEquals(2 * SearchQueryBuilder.PATIENT_TEXT_COLUMNS.size, q.args.size)
        assertEquals(q.sql.count { it == '?' }, q.args.size)
        assertTrue(q.sql.contains("ORDER BY p.name COLLATE NOCASE ASC"))
        assertTrue(q.sql.endsWith("LIMIT 50"))
    }

    @Test
    fun patients_withBlankQuery_listsEveryone() {
        val q = SearchQueryBuilder.patients("  ", 10)
        assertFalse(q.sql.substringAfter(" FROM patients p").contains("WHERE"))
        assertTrue(q.args.isEmpty())
    }
}

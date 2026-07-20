package com.stalks.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Helpers de data/hora do chat. Porte do antigo `STalksTimes`, mas em `java.time`:
 * os formatadores são imutáveis e thread-safe (statics reutilizados), sem o `new SimpleDateFormat`
 * por render nem os dois `Calendar` por comparação que a stack antiga alocava.
 */
object ChatTimes {

    /** Mensagens do mesmo autor dentro desta janela colapsam num grupo visual. */
    val GROUP_GAP: Duration = Duration.ofMinutes(7)

    private val PT_BR = Locale.forLanguageTag("pt-BR")
    private val ZONE: ZoneId = ZoneId.systemDefault()
    private val TIME = DateTimeFormatter.ofPattern("HH:mm", PT_BR)
    private val DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", PT_BR)
    private val LONG_DAY = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", PT_BR)

    private fun date(instant: Instant): LocalDate = instant.atZone(ZONE).toLocalDate()

    /** "Hoje às 14:32", "Ontem às 09:10" ou "18/07/2026 14:32". */
    fun relative(instant: Instant, now: Instant): String {
        val time = TIME.format(instant.atZone(ZONE))
        return when {
            sameDay(instant, now) -> "Hoje às $time"
            isYesterday(instant, now) -> "Ontem às $time"
            else -> DATE.format(instant.atZone(ZONE)) + " " + time
        }
    }

    /** Rótulo do separador de dia: "Hoje", "Ontem" ou "18 de julho de 2026". */
    fun dayLabel(instant: Instant, now: Instant): String = when {
        sameDay(instant, now) -> "Hoje"
        isYesterday(instant, now) -> "Ontem"
        else -> LONG_DAY.format(instant.atZone(ZONE))
    }

    fun sameDay(a: Instant, b: Instant): Boolean = date(a) == date(b)

    fun isYesterday(instant: Instant, now: Instant): Boolean = date(instant) == date(now).minusDays(1)

    /** True quando a mensagem pode juntar-se ao grupo da anterior (mesmo dia, intervalo curto). */
    fun groupable(previous: Instant?, next: Instant): Boolean {
        if (previous == null) return false
        val gap = Duration.between(previous, next)
        return !gap.isNegative && gap <= GROUP_GAP && sameDay(previous, next)
    }
}

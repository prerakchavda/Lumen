package com.seerflix.tv.core.data

import java.time.LocalDate
import java.time.Month

/** Fixed windows are inclusive. March keeps St Patrick's Day ahead of an overlapping early Easter. */
internal object SeasonalCalendar {
    private const val FIRST_WEEK_END = 7
    private const val VALENTINES_END = 16
    private const val CHRISTMAS_END = 26
    private const val EASTER_LEAD_DAYS = 14L
    private const val ST_PATRICKS_START = 10
    private const val ST_PATRICKS_END = 19
    private val stPatricksDays = ST_PATRICKS_START..ST_PATRICKS_END

    fun plan(date: LocalDate, region: String): SeasonalPlan = when (date.month) {
        Month.JANUARY -> if (date.dayOfMonth <= FIRST_WEEK_END) {
            WinterSpringPlans.newYear()
        } else {
            WinterSpringPlans.winter()
        }
        Month.FEBRUARY -> if (date.dayOfMonth <= VALENTINES_END) {
            WinterSpringPlans.valentines()
        } else {
            WinterSpringPlans.awards()
        }
        Month.MARCH, Month.APRIL, Month.MAY -> spring(date)
        Month.JUNE -> SummerAutumnPlans.summer(date.weekEndingOn(SeasonalCatalogEngine.fathersDay(date.year)))
        Month.JULY -> july(date, region)
        Month.AUGUST -> SummerAutumnPlans.summer(false)
        Month.SEPTEMBER -> SummerAutumnPlans.autumn()
        Month.OCTOBER -> SummerAutumnPlans.halloween(
            region == "CA" && date.weekEndingOn(SeasonalCatalogEngine.caThanksgiving(date.year))
        )
        Month.NOVEMBER -> if (date <= SeasonalCatalogEngine.usThanksgiving(date.year)) {
            SummerAutumnPlans.thanksgiving()
        } else {
            WinterSpringPlans.christmas()
        }
        Month.DECEMBER -> if (date.dayOfMonth <= CHRISTMAS_END) {
            WinterSpringPlans.christmas()
        } else {
            WinterSpringPlans.newYear()
        }
    }

    private fun july(date: LocalDate, region: String): SeasonalPlan =
        if (date.dayOfMonth <= FIRST_WEEK_END && (region == "US" || region.isBlank())) {
            SummerAutumnPlans.independenceDay()
        } else {
            SummerAutumnPlans.summer(false)
        }

    private fun spring(date: LocalDate): SeasonalPlan {
        val easter = SeasonalCatalogEngine.westernEaster(date.year)
        return when {
            date.month == Month.MARCH && date.dayOfMonth in stPatricksDays -> WinterSpringPlans.stPatricks()
            date in easter.minusDays(EASTER_LEAD_DAYS)..easter.plusDays(1) -> WinterSpringPlans.easter()
            date.weekEndingOn(SeasonalCatalogEngine.mothersDay(date.year)) -> WinterSpringPlans.mothersDay()
            date.month == Month.MARCH && date.dayOfMonth < stPatricksDays.first -> WinterSpringPlans.awards()
            else -> WinterSpringPlans.spring()
        }
    }

    private fun LocalDate.weekEndingOn(holiday: LocalDate): Boolean =
        this in holiday.minusWeeks(1).plusDays(1)..holiday
}

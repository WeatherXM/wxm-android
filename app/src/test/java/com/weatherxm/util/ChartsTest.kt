package com.weatherxm.util

import android.content.Context
import android.content.res.Resources
import android.graphics.Color
import android.graphics.DashPathEffect
import android.util.Log
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.weatherxm.R
import com.weatherxm.ui.common.LineChartData
import com.weatherxm.ui.common.WeatherUnit
import com.weatherxm.ui.common.WeatherUnitType
import com.weatherxm.ui.common.show
import io.kotest.core.spec.style.BehaviorSpec
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.slot
import io.mockk.unmockkConstructor
import io.mockk.unmockkObject
import io.mockk.unmockkStatic

class ChartsTest : BehaviorSpec({
    val context = mockk<Context>(relaxed = true)
    val resources = mockk<Resources>(relaxed = true)
    val chart = mockk<LineChart>(relaxed = true)
    val lineData = slot<LineData>()

    val rateLabel = "Precip. Rate"
    val accumulationLabel = "Daily Precip."
    val timestamps = MutableList(7) { "$it:00" }

    fun chartData(vararg values: Float) = LineChartData(
        timestamps,
        values.mapIndexed { i, value -> Entry(i.toFloat(), value) }.toMutableList()
    )

    /**
     * Rate (primary) & accumulation (secondary) have a different number of lines & gaps:
     * - Rate: 3 lines ([0], [3, 4], [6]) & 2 gaps ([1, 2], [5])
     * - Accumulation: 1 line ([0, 1, 2, 3, 4, 5, 6]) & no gaps
     */
    val rateWithGaps = chartData(0F, Float.NaN, Float.NaN, 2F, 3F, Float.NaN, 5F)
    val accumulationWithoutGaps = chartData(0F, 0F, 0F, 2F, 5F, 5F, 10F)

    /**
     * - Rate: 1 line ([0, 1, 2, 3, 4, 5, 6]) & no gaps
     * - Accumulation: 2 lines ([0, 1], [4, 5, 6]) & 1 gap ([2, 3])
     */
    val rateWithoutGaps = chartData(0F, 1F, 0F, 2F, 3F, 0F, 5F)
    val accumulationWithGaps = chartData(0F, 1F, Float.NaN, Float.NaN, 6F, 6F, 11F)

    beforeSpec {
        mockkStatic(Color::class)
        mockkStatic(Log::class)
        mockkStatic("com.weatherxm.ui.common.ViewsKt")
        mockkConstructor(DashPathEffect::class)
        mockkObject(UnitSelector)
        every { Log.e(any(), any()) } returns 0
        every { Color.rgb(any() as Int, any(), any()) } returns 0
        justRun { chart.show(any(), any()) }
        every { chart.context } returns context
        every { chart.resources } returns resources
        every { chart.data = capture(lineData) } answers { }
        every { chart.lineData } answers { lineData.captured }
        every { resources.getString(R.string.precipitation_rate) } returns rateLabel
        every { resources.getString(R.string.daily_precipitation) } returns accumulationLabel
        every {
            UnitSelector.getPrecipitationUnit(context, any())
        } returns WeatherUnit(WeatherUnitType.MILLIMETERS, "mm")
    }

    /**
     * Every index returned should point to the highlightable LineDataSet of the precipitation rate
     * (primary) that actually contains these x points in the chart's data.
     */
    fun verifyIndexesPointToRateLineDataSets(dataSetIndexToXPoints: Map<Int, List<Float>>) {
        dataSetIndexToXPoints.forEach { (index, xPoints) ->
            lineData.captured.getDataSetByIndex(index).apply {
                label shouldBe rateLabel
                isHighlightEnabled shouldBe true
                (0 until entryCount).map { getEntryForIndex(it).x } shouldContainExactly xPoints
                (0 until entryCount).none { getEntryForIndex(it).y.isNaN() } shouldBe true
            }
        }
    }

    context("Get the indexes of the LineDataSets to highlight in the precipitation chart") {
        When("only the precipitation rate (primary) has gaps") {
            val result = chart.initPrecipitation24hChart(
                rateWithGaps, accumulationWithoutGaps, true
            )
            then("the chart should have all the LineDataSets (accumulation first, then rate)") {
                lineData.captured.dataSetCount shouldBe 6
            }
            then("the indexes should be the ones of the rate's LineDataSets with values") {
                result shouldBe mapOf(
                    1 to listOf(0F),
                    2 to listOf(3F, 4F),
                    3 to listOf(6F)
                )
                verifyIndexesPointToRateLineDataSets(result)
            }
            then("only the rate's LineDataSets with values should be highlightable") {
                lineData.captured.dataSets.mapIndexedNotNull { index, dataSet ->
                    index.takeIf { dataSet.isHighlightEnabled }
                } shouldContainExactly listOf(1, 2, 3)
            }
        }
        When("only the accumulated precipitation (secondary) has gaps") {
            val result = chart.initPrecipitation24hChart(
                rateWithoutGaps, accumulationWithGaps, true
            )
            then("the chart should have all the LineDataSets (accumulation first, then rate)") {
                lineData.captured.dataSetCount shouldBe 4
            }
            then("the indexes should be the ones of the rate's LineDataSets with values") {
                result shouldBe mapOf(3 to listOf(0F, 1F, 2F, 3F, 4F, 5F, 6F))
                verifyIndexesPointToRateLineDataSets(result)
            }
            then("only the rate's LineDataSets with values should be highlightable") {
                lineData.captured.dataSets.mapIndexedNotNull { index, dataSet ->
                    index.takeIf { dataSet.isHighlightEnabled }
                } shouldContainExactly listOf(3)
            }
        }
    }

    afterSpec {
        unmockkStatic(Color::class)
        unmockkStatic(Log::class)
        unmockkStatic("com.weatherxm.ui.common.ViewsKt")
        unmockkConstructor(DashPathEffect::class)
        unmockkObject(UnitSelector)
    }
})

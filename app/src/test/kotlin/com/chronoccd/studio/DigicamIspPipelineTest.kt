package com.chronoccd.studio

import com.chronoccd.studio.data.NostalgicDigicamCatalog
import com.chronoccd.studio.data.TimestampConfig
import com.chronoccd.studio.data.TimestampFormat
import com.chronoccd.studio.isp.DigicamIspPipeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DigicamIspPipelineTest {

    @Test
    fun catalogHasSixDistinct2000sDigicams() {
        assertEquals(6, NostalgicDigicamCatalog.size)
        val ids = NostalgicDigicamCatalog.map { it.id }.toSet()
        assertEquals(
            setOf("ixus_70", "cyber_t1", "super_f30", "cool_e32", "exilim_s2", "ricoh_grd"),
            ids
        )

        for (camera in NostalgicDigicamCatalog) {
            assertEquals(9, camera.ispSpec.colorMatrix3x3.size)
            assertTrue(camera.releaseYear in 2001..2008)
            assertTrue(camera.ispSpec.sensorPitchScale in 0.65f..0.95f)
            assertTrue(camera.ispSpec.jpegQuality in 60..90)
            assertTrue(camera.ispSpec.finalExportJpegQuality >= 92)
            assertTrue(camera.ispSpec.blackClipLinear in 0.03f..0.05f)
            assertTrue(camera.ispSpec.exposureBiasGain in 1.4f..1.8f)
            assertTrue(camera.ispSpec.whiteClipLinear in 0.72f..0.82f)
            assertTrue(camera.ispSpec.sigmaLumaFloor in 0.014f..0.030f)
            if (camera.id == "ricoh_grd") {
                assertEquals(0f, camera.ispSpec.saturationBoost, 0f)
                assertEquals(0f, camera.ispSpec.shadowChromaSpeckle, 0f)
            } else {
                assertTrue(camera.ispSpec.shadowChromaSpeckle in 0.025f..0.045f)
            }
        }
        assertEquals(6, NostalgicDigicamCatalog.map { it.ispSpec.sensorLongEdgePx }.toSet().size)
        assertEquals(6, NostalgicDigicamCatalog.map { it.ispSpec.usmCrispness }.toSet().size)
        assertEquals(6, NostalgicDigicamCatalog.map { it.ispSpec.jpegQuality }.toSet().size)
        assertEquals(6, NostalgicDigicamCatalog.map { it.ispSpec.sigmaLumaFloor }.toSet().size)
        assertEquals(6, NostalgicDigicamCatalog.map { it.ispSpec.shadowChromaSpeckle }.toSet().size)
    }

    @Test
    fun quartzTimestampFormatsMatchAuthentic2000sPatterns() {
        val base = TimestampConfig(
            enabled = true,
            useNostalgicYearOverride = true,
            nostalgicYear = 2006,
            customMonth = 10,
            customDay = 29,
            customHour = 17,
            customMinute = 49
        )

        assertEquals(
            "'06 10 29",
            base.copy(format = TimestampFormat.CLASSIC_JP).formattedString()
        )
        assertEquals(
            "2006.10.29",
            base.copy(format = TimestampFormat.CYBER_DOT).formattedString()
        )
        assertEquals(
            "OCT 29 2006",
            base.copy(format = TimestampFormat.US_QUARTZ).formattedString()
        )
        assertEquals(
            "29.10.2006 17:49",
            base.copy(format = TimestampFormat.FULL_DATETIME).formattedString()
        )
    }

    @Test
    fun timestampDefaultsToLiveDateAndClampsLeapYearDay() {
        val leapDate = LocalDateTime.of(2024, 2, 29, 9, 5)
        val nonLeapNostalgic = TimestampConfig(
            enabled = true,
            format = TimestampFormat.FULL_DATETIME,
            useNostalgicYearOverride = true,
            nostalgicYear = 2007
        )
        assertEquals("28.02.2007 09:05", nonLeapNostalgic.formattedString(leapDate))

        val leapNostalgic = nonLeapNostalgic.copy(nostalgicYear = 2004)
        assertEquals("29.02.2004 09:05", leapNostalgic.formattedString(leapDate))

        val liveYearConfig = nonLeapNostalgic.copy(
            format = TimestampFormat.CYBER_DOT,
            useNostalgicYearOverride = false
        )
        assertEquals("2024.02.29", liveYearConfig.formattedString(leapDate))
    }

    @Test
    fun digicamIspSpecSupportsStructuralEqualityForColorMatrix() {
        val baseSpec = NostalgicDigicamCatalog.first().ispSpec
        val clonedSameMatrix = baseSpec.copy(colorMatrix3x3 = baseSpec.colorMatrix3x3.copyOf())
        assertEquals(baseSpec, clonedSameMatrix)
        assertEquals(baseSpec.hashCode(), clonedSameMatrix.hashCode())

        val mutatedMatrix = baseSpec.colorMatrix3x3.copyOf().also { it[0] += 0.05f }
        val differentSpec = baseSpec.copy(colorMatrix3x3 = mutatedMatrix)
        assertNotEquals(baseSpec, differentSpec)
    }

    @Test
    fun workingDimensionsRespectHeapCapInBothPreviewAndExport() {
        val lowRamHeapBytes = 192L * 1024L * 1024L // 192 MB Java heap
        val maxSafe = DigicamIspPipeline.computeMaxSafePixels(lowRamHeapBytes)

        val (prevW, prevH) = DigicamIspPipeline.computeWorkingDimensions(
            srcW = 4032,
            srcH = 3024,
            specLongEdgePx = 1600,
            sensorPitchMultiplier = 1f,
            useFullSensorResolution = true,
            isPreviewMode = true,
            maxHeapBytes = lowRamHeapBytes
        )
        assertTrue(prevW % 2 == 0 && prevH % 2 == 0)
        assertTrue(prevW.toLong() * prevH.toLong() <= maxSafe)

        val (expW, expH) = DigicamIspPipeline.computeWorkingDimensions(
            srcW = 8160,
            srcH = 6120,
            specLongEdgePx = 1600,
            sensorPitchMultiplier = 1f,
            useFullSensorResolution = true,
            isPreviewMode = false,
            maxHeapBytes = lowRamHeapBytes
        )
        assertTrue(expW % 2 == 0 && expH % 2 == 0)
        assertTrue(expW.toLong() * expH.toLong() <= maxSafe)
    }

    @Test
    fun finalUpscaleCapsExtremePanoramaAspectRatio() {
        val heapBytes = 512L * 1024L * 1024L
        // 10:1 stitched panorama at retro internal size (1600x160)
        val (outW, outH) = DigicamIspPipeline.computeFinalUpscaleDimensions(
            sensorW = 1600,
            sensorH = 160,
            maxHeapBytes = heapBytes
        )
        assertTrue(outW <= 2560)
        assertTrue(outW % 2 == 0 && outH % 2 == 0)

        // Standard 4:3 VGA (640x480) still upscales cleanly to 1440x1080
        val (stdW, stdH) = DigicamIspPipeline.computeFinalUpscaleDimensions(
            sensorW = 640,
            sensorH = 480,
            maxHeapBytes = heapBytes
        )
        assertEquals(1440, stdW)
        assertEquals(1080, stdH)
    }

    @Test
    fun linearToSrgbByteLutIsAccurateAndMonotonic() {
        assertEquals(0, DigicamIspPipeline.encodeLinearByteToSrgb(0))
        assertEquals(255, DigicamIspPipeline.encodeLinearByteToSrgb(255))
        // Mid linear (~0.214 -> sRGB ~0.50 -> ~127)
        val midSrgb = DigicamIspPipeline.encodeLinearByteToSrgb(55)
        assertTrue(midSrgb in 125..131)

        var prev = -1
        for (i in 0..255) {
            val cur = DigicamIspPipeline.encodeLinearByteToSrgb(i)
            assertTrue("Non-monotonic at $i: $cur < $prev", cur >= prev)
            prev = cur
        }
    }

    @Test
    fun softFlashShoulderPreservesHighlightHeadroomAndContinuity() {
        // Exact linear identity at and below the 0.70 knee
        assertEquals(0.0f, DigicamIspPipeline.applySoftFlashShoulder(0.0f), 1e-6f)
        assertEquals(0.45f, DigicamIspPipeline.applySoftFlashShoulder(0.45f), 1e-6f)
        assertEquals(0.70f, DigicamIspPipeline.applySoftFlashShoulder(0.70f), 1e-6f)

        // C1 slope continuity right across the knee (~1.0 slope)
        val eps = 1e-4f
        val slopeAbove = (DigicamIspPipeline.applySoftFlashShoulder(0.70f + eps) - 0.70f) / eps
        assertEquals(1.0f, slopeAbove, 1e-2f)

        // Strictly monotonic compression preserving separation well past 1.0 without hard clipping
        val samples = listOf(0.70f, 0.85f, 1.00f, 1.40f, 2.00f, 3.50f)
        val outputs = samples.map { DigicamIspPipeline.applySoftFlashShoulder(it) }
        for (i in 1 until outputs.size) {
            assertTrue("Expected ${outputs[i]} > ${outputs[i - 1]}", outputs[i] > outputs[i - 1])
        }
        assertTrue("Expected bright flash highlight (< 0.95) at 1.4x", outputs[3] < 0.95f)
        assertTrue("Expected asymptotic cap (< 1.0) at 3.5x", outputs.last() < 1.0f)
    }

    @Test
    fun olpfSigmaKeepsVgaAndRetroModesCrisp() {
        val vgaSigma = DigicamIspPipeline.computeOlpfSigma(
            olpfLowPassStrength = 0.85f,
            strength = 1.0f,
            longEdgePx = 640
        )
        assertTrue("Expected crisp VGA OLPF sigma <= 0.55px, got $vgaSigma", vgaSigma in 0.42f..0.55f)

        for (camera in NostalgicDigicamCatalog) {
            val sigma = DigicamIspPipeline.computeOlpfSigma(
                olpfLowPassStrength = camera.ispSpec.olpfLowPassStrength,
                strength = 1.0f,
                longEdgePx = camera.ispSpec.sensorLongEdgePx
            )
            assertTrue(
                "Expected realistic CCD OLPF sigma in [0.42, 0.78] for ${camera.id}, got $sigma",
                sigma in 0.42f..0.78f
            )
        }
    }

    @Test
    fun missedFlashBlackFrameDetectorDistinguishesBlackFramesFromLitShots() {
        // Missed strobe flash -> near-zero raw frame in both sRGB and linear modes
        assertTrue(
            com.chronoccd.studio.ui.screens.isMissedFlashFrameStats(
                meanLuma = 0.005f,
                p95MaxChannel = 0.015f,
                linearTonemapActive = false
            )
        )
        assertTrue(
            com.chronoccd.studio.ui.screens.isMissedFlashFrameStats(
                meanLuma = 0.004f,
                p95MaxChannel = 0.012f,
                linearTonemapActive = true
            )
        )

        // Dim indoor flash shot with visible foreground detail must NOT trigger retry
        assertTrue(
            !com.chronoccd.studio.ui.screens.isMissedFlashFrameStats(
                meanLuma = 0.06f,
                p95MaxChannel = 0.24f,
                linearTonemapActive = false
            )
        )
        assertTrue(
            !com.chronoccd.studio.ui.screens.isMissedFlashFrameStats(
                meanLuma = 0.025f,
                p95MaxChannel = 0.11f,
                linearTonemapActive = true
            )
        )
    }

    @Test
    fun geoFixSelectionFiltersInvalidAndPrefersFreshAccurateFixes() {
        val now = 1_700_000_000_000L
        val nullIsland = com.chronoccd.studio.data.GeoFix(0.0, 0.0, 5f, now)
        val staleFix = com.chronoccd.studio.data.GeoFix(19.4326, -99.1332, 4f, now - 25L * 60 * 60 * 1000)
        val coarseRecent = com.chronoccd.studio.data.GeoFix(19.4326, -99.1332, 120f, now - 10_000L)
        val fineRecent = com.chronoccd.studio.data.GeoFix(19.4327, -99.1331, 8f, now - 35_000L)
        val olderFine = com.chronoccd.studio.data.GeoFix(20.6597, -103.3496, 3f, now - 10L * 60 * 1000)

        assertTrue(!com.chronoccd.studio.data.LocationCaptureHelper.isUsableGeoFix(nullIsland, now))
        assertTrue(!com.chronoccd.studio.data.LocationCaptureHelper.isUsableGeoFix(staleFix, now))
        assertTrue(com.chronoccd.studio.data.LocationCaptureHelper.isUsableGeoFix(fineRecent, now))

        // Within the 2-minute freshness window, higher accuracy wins (fineRecent beats coarseRecent)
        val bestWithinWindow = com.chronoccd.studio.data.LocationCaptureHelper.selectBestGeoFix(
            listOf(nullIsland, staleFix, coarseRecent, fineRecent, olderFine),
            now
        )
        assertEquals(fineRecent, bestWithinWindow)

        // Significantly newer fix (> 2 minutes newer) beats a 10-minute-old fine fix
        val fresherWins = com.chronoccd.studio.data.LocationCaptureHelper.selectBestGeoFix(
            listOf(olderFine, coarseRecent),
            now
        )
        assertEquals(coarseRecent, fresherWins)
    }

    @Test
    fun exifOffsetFormatterProducesValidExif231Offsets() {
        assertEquals(
            "+00:00",
            com.chronoccd.studio.ui.ChronoCCDViewModel.formatExifOffset(java.time.ZoneOffset.UTC)
        )
        assertEquals(
            "-06:00",
            com.chronoccd.studio.ui.ChronoCCDViewModel.formatExifOffset(java.time.ZoneOffset.ofHours(-6))
        )
        assertEquals(
            "+05:30",
            com.chronoccd.studio.ui.ChronoCCDViewModel.formatExifOffset(java.time.ZoneOffset.ofHoursMinutes(5, 30))
        )
        assertEquals(
            "-08:00",
            com.chronoccd.studio.ui.ChronoCCDViewModel.formatExifOffset(java.time.ZoneOffset.ofHours(-8))
        )
    }
}

package com.floflorean.shift

import com.floflorean.shift.data.ConversionOptions
import com.floflorean.shift.data.MediaKind
import com.floflorean.shift.data.OutputFormat
import com.floflorean.shift.data.PickedFile
import com.floflorean.shift.data.QualityLevel
import com.floflorean.shift.data.ScalePreset
import com.floflorean.shift.domain.FormatCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatCatalogTest {

    @Test
    fun detectKind_handlesCommonAndExoticExtensionsAndMimes() {
        assertEquals(MediaKind.IMAGE, FormatCatalog.detectKind(null, "IMG_4821.HEIC"))
        assertEquals(MediaKind.IMAGE, FormatCatalog.detectKind("image/webp", "sticker"))
        assertEquals(MediaKind.VIDEO, FormatCatalog.detectKind(null, "clip.mkv"))
        assertEquals(MediaKind.AUDIO, FormatCatalog.detectKind("audio/ogg", "voice.opus"))
        assertEquals(MediaKind.PDF, FormatCatalog.detectKind("application/pdf", "invoice.pdf"))
        assertNull(FormatCatalog.detectKind("application/zip", "archive.zip"))
    }

    @Test
    fun compatibleFormatsForFiles_intersectsMixedAudioAndVideo() {
        val video = PickedFile("1", "u1", "a.mp4", 1000, "video/mp4", "mp4", MediaKind.VIDEO)
        val audio = PickedFile("2", "u2", "b.wav", 1000, "audio/wav", "wav", MediaKind.AUDIO)

        val shared = FormatCatalog.compatibleFormatsForFiles(listOf(video, audio))
        assertTrue(OutputFormat.MP3 in shared)
        assertTrue(OutputFormat.M4A in shared)
        assertTrue(OutputFormat.WAV in shared)
        assertTrue(OutputFormat.FLAC in shared)
        assertTrue(OutputFormat.OGG in shared)
        assertFalse(OutputFormat.MP4 in shared)
        assertFalse(OutputFormat.GIF in shared)
    }

    @Test
    fun compatibleFormatsForFiles_emptyWhenIncompatible() {
        val img = PickedFile("1", "u1", "a.png", 1000, "image/png", "png", MediaKind.IMAGE)
        val audio = PickedFile("2", "u2", "b.mp3", 1000, "audio/mpeg", "mp3", MediaKind.AUDIO)

        assertTrue(FormatCatalog.compatibleFormatsForFiles(listOf(img, audio)).isEmpty())
    }

    @Test
    fun buildOutputFileName_includesScaleAndPageSuffixesCleanly() {
        val scaledOpts = ConversionOptions(
            targetFormat = OutputFormat.MP4,
            scale = ScalePreset.SCALE_50
        )
        assertEquals("vacation_50pct.mp4", FormatCatalog.buildOutputFileName("vacation.mov", scaledOpts))

        val pdfPageOpts = ConversionOptions(targetFormat = OutputFormat.PNG)
        assertEquals("slides_p3.png", FormatCatalog.buildOutputFileName("slides.pdf", pdfPageOpts, pageIndex = 3))

        // Audio outputs ignore scale suffix
        val audioOpts = ConversionOptions(targetFormat = OutputFormat.MP3, scale = ScalePreset.SCALE_50)
        assertEquals("track.mp3", FormatCatalog.buildOutputFileName("track.wav", audioOpts))
    }

    @Test
    fun buildFfmpegArgs_mp4UsesEvenScalingAndFaststart() {
        val args = FormatCatalog.buildFfmpegArgs(
            inputPath = "/tmp/my clip.mov",
            outputPath = "/tmp/out.mp4",
            options = ConversionOptions(
                targetFormat = OutputFormat.MP4,
                quality = QualityLevel.COMPACT,
                scale = ScalePreset.SCALE_50,
                stripAudio = true
            )
        ).toList()

        assertEquals("-y", args[0])
        assertEquals("/tmp/my clip.mov", args[2])
        assertTrue(args.any { it.contains("trunc(iw*0.50/2)*2") })
        assertTrue("libx264" in args)
        assertTrue("yuv420p" in args)
        assertTrue("-an" in args)
        assertTrue("+faststart" in args)
        assertEquals("/tmp/out.mp4", args.last())
    }

    @Test
    fun buildFfmpegArgs_gifUsesPalettegenFiltergraph() {
        val args = FormatCatalog.buildFfmpegArgs(
            inputPath = "/tmp/in.mp4",
            outputPath = "/tmp/out.gif",
            options = ConversionOptions(
                targetFormat = OutputFormat.GIF,
                quality = QualityLevel.BALANCED,
                gifFps = 12
            )
        ).toList()

        val vfIndex = args.indexOf("-vf")
        assertTrue(vfIndex >= 0)
        val filter = args[vfIndex + 1]
        assertTrue(filter.contains("fps=12"))
        assertTrue(filter.contains("palettegen"))
        assertTrue(filter.contains("paletteuse"))
    }

    @Test
    fun formatBytesAndSizeDelta_produceCleanTabularStrings() {
        assertEquals("512 B", FormatCatalog.formatBytes(512))
        assertEquals("2 KB", FormatCatalog.formatBytes(2048))
        assertEquals("1.5 MB", FormatCatalog.formatBytes(1_572_864))
        assertEquals("-75%", FormatCatalog.formatSizeDelta(1000, 250))
        assertEquals("+20%", FormatCatalog.formatSizeDelta(1000, 1200))
        assertNull(FormatCatalog.formatSizeDelta(0, 500))
    }
}

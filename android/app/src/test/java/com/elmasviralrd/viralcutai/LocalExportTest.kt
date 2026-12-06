package com.elmasviralrd.viralcutai

import androidx.media3.common.util.UnstableApi
import com.elmasviralrd.viralcutai.domain.AspectRatio
import com.elmasviralrd.viralcutai.domain.ExportResolution
import com.elmasviralrd.viralcutai.media.LocalClipper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pruebas puras de exportación local: dimensiones de salida y recorte
 * centrado por aspecto. No tocan Android ni Media3 en tiempo de ejecución:
 * solo las funciones de cálculo de LocalClipper.
 */
@UnstableApi
class LocalExportTest {

    @Test
    fun `output dimensions match aspect and resolution`() {
        assertEquals(720 to 1280, LocalClipper.outputDimensions(AspectRatio.VERTICAL, ExportResolution.HD_720))
        assertEquals(1080 to 1920, LocalClipper.outputDimensions(AspectRatio.VERTICAL, ExportResolution.FULL_HD_1080))
        assertEquals(1280 to 720, LocalClipper.outputDimensions(AspectRatio.HORIZONTAL, ExportResolution.HD_720))
        assertEquals(1920 to 1080, LocalClipper.outputDimensions(AspectRatio.HORIZONTAL, ExportResolution.FULL_HD_1080))
        assertEquals(720 to 720, LocalClipper.outputDimensions(AspectRatio.SQUARE, ExportResolution.HD_720))
        assertEquals(1080 to 1080, LocalClipper.outputDimensions(AspectRatio.SQUARE, ExportResolution.FULL_HD_1080))
        assertEquals(576 to 720, LocalClipper.outputDimensions(AspectRatio.PORTRAIT, ExportResolution.HD_720))
        assertEquals(864 to 1080, LocalClipper.outputDimensions(AspectRatio.PORTRAIT, ExportResolution.FULL_HD_1080))
    }

    @Test
    fun `2K and 4K dimensions match aspect`() {
        assertEquals(810 to 1440, LocalClipper.outputDimensions(AspectRatio.VERTICAL, ExportResolution.QHD_1440))
        assertEquals(1215 to 2160, LocalClipper.outputDimensions(AspectRatio.VERTICAL, ExportResolution.UHD_2160))
        assertEquals(2560 to 1440, LocalClipper.outputDimensions(AspectRatio.HORIZONTAL, ExportResolution.QHD_1440))
        assertEquals(3840 to 2160, LocalClipper.outputDimensions(AspectRatio.HORIZONTAL, ExportResolution.UHD_2160))
        assertEquals(1440 to 1440, LocalClipper.outputDimensions(AspectRatio.SQUARE, ExportResolution.QHD_1440))
        assertEquals(2160 to 2160, LocalClipper.outputDimensions(AspectRatio.SQUARE, ExportResolution.UHD_2160))
    }

    @Test
    fun `2K and 4K require a real capability check`() {
        assertTrue(ExportResolution.QHD_1440.requiresCapabilityCheck)
        assertTrue(ExportResolution.UHD_2160.requiresCapabilityCheck)
        assertEquals(ExportResolution.QHD_1440, ExportResolution.fromLabel("1440p 2K"))
        assertEquals(ExportResolution.UHD_2160, ExportResolution.fromLabel("2160p 4K"))
        assertEquals(ExportResolution.FULL_HD_1080, ExportResolution.fromLabel("desconocida"))
    }

    @Test
    fun `no crop when source already matches target aspect`() {
        assertNull(LocalClipper.cropFractions(1080, 1920, AspectRatio.VERTICAL))
        assertNull(LocalClipper.cropFractions(1920, 1080, AspectRatio.HORIZONTAL))
        assertNull(LocalClipper.cropFractions(720, 720, AspectRatio.SQUARE))
    }

    @Test
    fun `wide source to vertical crops left and right only`() {
        val crop = LocalClipper.cropFractions(1920, 1080, AspectRatio.VERTICAL)
        assertNotNull(crop)
        // 1920x1080 (16:9) → 9:16: (1 - 0.5625/1.7778)/2 = 0.3418 por lado.
        assertEquals(0.3418f, crop!!.left, 0.001f)
        assertEquals(0.3418f, crop.right, 0.001f)
        assertEquals(0f, crop.top, 0.001f)
        assertEquals(0f, crop.bottom, 0.001f)
    }

    @Test
    fun `tall source to horizontal crops top and bottom only`() {
        val crop = LocalClipper.cropFractions(1080, 1920, AspectRatio.HORIZONTAL)
        assertNotNull(crop)
        // 1080x1920 (9:16) → 16:9: (1 - 0.5625/1.7778)/2 = 0.3418 por lado.
        assertEquals(0f, crop!!.left, 0.001f)
        assertEquals(0f, crop.right, 0.001f)
        assertEquals(0.3418f, crop.top, 0.001f)
        assertEquals(0.3418f, crop.bottom, 0.001f)
    }

    @Test
    fun `invalid source dimensions return no crop`() {
        assertNull(LocalClipper.cropFractions(0, 0, AspectRatio.VERTICAL))
        assertNull(LocalClipper.cropFractions(-1, 1080, AspectRatio.VERTICAL))
    }
}

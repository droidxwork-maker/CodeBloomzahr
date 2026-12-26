package com.example.videoagent

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoWebMediaAndFramingTests {

    @Test
    fun framePresetAndFitMode_aliasesResolveCorrectly() {
        assertEquals(ImageFramePreset.PORTRAIT_4_5, ImageFramePreset.fromString("vertical"))
        assertEquals(ImageFramePreset.PORTRAIT_4_5, ImageFramePreset.fromString("4:5"))
        assertEquals(ImageFramePreset.PORTRAIT_3_4, ImageFramePreset.fromString("3:4"))
        assertEquals(ImageFramePreset.STORY_9_16, ImageFramePreset.fromString("9:16"))
        assertEquals(ImageFramePreset.SQUARE_1_1, ImageFramePreset.fromString("rounded-square"))
        assertEquals(ImageFramePreset.LANDSCAPE_16_9, ImageFramePreset.fromString("16:9"))
        assertEquals(ImageFramePreset.CIRCLE, ImageFramePreset.fromString("avatar"))
        assertEquals(ImageFramePreset.ICON_BADGE, ImageFramePreset.fromString("logo_badge"))
        assertEquals(ImageFramePreset.ICON_BADGE, ImageFramePreset.fromString("squircle"))
        assertEquals(ImageFramePreset.POLAROID, ImageFramePreset.fromString("polaroid"))
        assertEquals(ImageFramePreset.ORIGINAL, ImageFramePreset.fromString("unknown_value"))

        assertEquals(ImageFitMode.FIT_CENTER, ImageFitMode.fromString("contain"))
        assertEquals(ImageFitMode.FIT_CENTER, ImageFitMode.fromString("fit_center"))
        assertEquals(ImageFitMode.CENTER_CROP, ImageFitMode.fromString("cover"))
        assertEquals(ImageFitMode.CENTER_CROP, ImageFitMode.fromString(null))
    }

    @Test
    fun imageOverlayItem_jsonRoundTripAndLegacyCircleMigration() {
        val original = ImageOverlayItem(
            id = "img_test",
            assetId = "asset_42",
            imagePath = "/tmp/logo.png",
            label = "ChatGPT",
            startMs = 1_500L,
            endMs = 4_500L,
            xFraction = 0.25f,
            yFraction = 0.30f,
            widthFraction = 0.22f,
            cornerRadiusFraction = 0.24f,
            borderHex = "#00E5A3",
            borderWidthFraction = 0.008f,
            kenBurnsEnabled = false,
            shadowEnabled = true,
            framePreset = ImageFramePreset.ICON_BADGE,
            fitMode = ImageFitMode.FIT_CENTER,
            frameColorHex = "#FFFFFF",
            paddingFraction = 0.16f
        )

        val restored = ImageOverlayItem.fromJson(original.toJson())
        assertEquals(original.id, restored.id)
        assertEquals(original.assetId, restored.assetId)
        assertEquals(original.label, restored.label)
        assertEquals(ImageFramePreset.ICON_BADGE, restored.framePreset)
        assertEquals(ImageFitMode.FIT_CENTER, restored.fitMode)
        assertEquals("#FFFFFF", restored.frameColorHex)
        assertEquals(0.16f, restored.paddingFraction, 0.0001f)
        assertEquals(0.008f, restored.borderWidthFraction, 0.0001f)

        // Legacy JSON using snake_case border_width_fraction and circleCrop only
        val legacyJson = JSONObject()
            .put("imagePath", "/tmp/avatar.jpg")
            .put("startMs", 0L)
            .put("endMs", 2000L)
            .put("circleCrop", true)
            .put("border_width_fraction", 0.012)
        val legacy = ImageOverlayItem.fromJson(legacyJson)
        assertEquals(ImageFramePreset.CIRCLE, legacy.effectiveFramePreset)
        assertTrue(legacy.circleCrop)
        assertEquals(0.012f, legacy.borderWidthFraction, 0.0001f)

        // Direct construction with legacy circleCrop=true still exposes effectiveFramePreset == CIRCLE
        val directLegacy = ImageOverlayItem(
            imagePath = "/tmp/old.png",
            startMs = 0L,
            endMs = 1000L,
            circleCrop = true
        )
        assertEquals(ImageFramePreset.CIRCLE, directLegacy.effectiveFramePreset)
    }

    @Test
    fun centerCropSourceRect_cropsWithoutDistortion() {
        // Landscape 1600x900 inside portrait 4:5 frame (400x500) -> crops left/right evenly
        val cropLandscape = VideoImageFrameRenderer.computeCenterCropSourceRect(1600, 900, 400f, 500f)
        assertEquals(0f, cropLandscape.top, 0.01f)
        assertEquals(900f, cropLandscape.bottom, 0.01f)
        assertEquals(720f, cropLandscape.width, 0.5f)
        assertEquals(440f, cropLandscape.left, 0.5f)
        assertEquals(4f / 5f, cropLandscape.width / cropLandscape.height, 0.001f)

        // Portrait 900x1600 inside landscape 16:9 frame (800x450) -> crops top/bottom with upper bias (0.35)
        val cropPortrait = VideoImageFrameRenderer.computeCenterCropSourceRect(900, 1600, 800f, 450f)
        assertEquals(0f, cropPortrait.left, 0.01f)
        assertEquals(900f, cropPortrait.right, 0.01f)
        assertEquals(506.25f, cropPortrait.height, 0.5f)
        val expectedTop = (1600f - 506.25f) * 0.35f
        assertEquals(expectedTop, cropPortrait.top, 0.5f)
        assertEquals(16f / 9f, cropPortrait.width / cropPortrait.height, 0.001f)
    }

    @Test
    fun fitCenterDestRect_fitsWideLogoInsidePaddedSquareWithoutOverflow() {
        val innerLeft = 10f
        val innerTop = 10f
        val innerRight = 110f
        val innerBottom = 110f
        val fit = VideoImageFrameRenderer.computeFitCenterDestRect(
            bmpW = 400,
            bmpH = 200,
            innerLeft = innerLeft,
            innerTop = innerTop,
            innerRight = innerRight,
            innerBottom = innerBottom
        )
        assertEquals(100f, fit.width, 0.01f)
        assertEquals(50f, fit.height, 0.01f)
        assertEquals(10f, fit.left, 0.01f)
        assertEquals(35f, fit.top, 0.01f)
        assertTrue(fit.left >= innerLeft && fit.right <= innerRight)
        assertTrue(fit.top >= innerTop && fit.bottom <= innerBottom)
        assertEquals(2f, fit.width / fit.height, 0.001f)
    }

    @Test
    fun resolveBrandDomain_mapsKnownBrandsUrlsAndRejectsGarbage() {
        assertEquals("openai.com", VideoWebMediaClient.resolveBrandDomain("ChatGPT"))
        assertEquals("openai.com", VideoWebMediaClient.resolveBrandDomain("GPT"))
        assertEquals("claude.ai", VideoWebMediaClient.resolveBrandDomain("Claude"))
        assertEquals("github.com", VideoWebMediaClient.resolveBrandDomain("GitHub"))
        assertEquals("gemini.google.com", VideoWebMediaClient.resolveBrandDomain("Gemini"))
        assertEquals("linear.app", VideoWebMediaClient.resolveBrandDomain("https://www.linear.app/features"))
        assertNull(VideoWebMediaClient.resolveBrandDomain(""))
        assertNull(VideoWebMediaClient.resolveBrandDomain("not a valid brand!!!"))
    }

    @Test
    fun buildBrandIconCandidateUrls_returnsThreeHttpsUrlsStartingWithUnavatar() {
        val urls = VideoWebMediaClient.buildBrandIconCandidateUrls("ChatGPT", 256)
        assertEquals(3, urls.size)
        assertTrue(urls.all { it.startsWith("https://") })
        assertTrue(urls[0].startsWith("https://unavatar.io/openai.com"))
        assertTrue(urls[1].contains("google.com/s2/favicons"))
        assertTrue(urls[2].contains("logo.clearbit.com/openai.com"))
    }

    @Test
    fun detectSupportedRasterImage_validatesMagicBytesAndRejectsMarkup() {
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0, 0)
        val jpgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 0, 0, 0, 0, 0, 0, 0)
        val webpBytes = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".toByteArray(Charsets.US_ASCII)

        assertEquals("image/png" to "png", VideoWebMediaClient.detectSupportedRasterImage(pngBytes))
        assertEquals("image/jpeg" to "jpg", VideoWebMediaClient.detectSupportedRasterImage(jpgBytes))
        assertEquals("image/webp" to "webp", VideoWebMediaClient.detectSupportedRasterImage(webpBytes))

        assertNull(VideoWebMediaClient.detectSupportedRasterImage("<!DOCTYPE html><html><body>err</body></html>".toByteArray()))
        assertNull(VideoWebMediaClient.detectSupportedRasterImage("<svg xmlns='http://www.w3.org/2000/svg'></svg>".toByteArray()))
        assertNull(VideoWebMediaClient.detectSupportedRasterImage("<?xml version='1.0'?><root/>".toByteArray()))
        assertNull(VideoWebMediaClient.detectSupportedRasterImage(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)))
    }

    @Test
    fun parseWikimediaSearchResponse_filtersInvalidMimesTinyThumbsStripsHtmlAndRanksPortraitFirst() {
        val mockResponse = JSONObject()
            .put(
                "query",
                JSONObject().put(
                    "pages",
                    JSONObject()
                        .put(
                            "1",
                            JSONObject()
                                .put("title", "File:Vector_Logo.svg")
                                .put(
                                    "imageinfo",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("mime", "image/svg+xml")
                                            .put("url", "https://upload.wikimedia.org/logo.svg")
                                            .put("width", 1000)
                                            .put("height", 1000)
                                    )
                                )
                        )
                        .put(
                            "2",
                            JSONObject()
                                .put("title", "File:Tiny_Icon.png")
                                .put(
                                    "imageinfo",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("mime", "image/png")
                                            .put("url", "https://upload.wikimedia.org/tiny.png")
                                            .put("width", 120)
                                            .put("height", 120)
                                    )
                                )
                        )
                        .put(
                            "3",
                            JSONObject()
                                .put("title", "File:Wide_Stage.jpg")
                                .put(
                                    "imageinfo",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("mime", "image/jpeg")
                                            .put("url", "https://upload.wikimedia.org/wide.jpg")
                                            .put("thumburl", "https://upload.wikimedia.org/wide_1280.jpg")
                                            .put("thumbwidth", 1280)
                                            .put("thumbheight", 720)
                                            .put("descriptionurl", "https://commons.wikimedia.org/wiki/File:Wide_Stage.jpg")
                                            .put(
                                                "extmetadata",
                                                JSONObject()
                                                    .put("LicenseShortName", JSONObject().put("value", "CC BY 4.0"))
                                                    .put("Artist", JSONObject().put("value", "<a href='https://x.test'>Jane Doe</a>"))
                                            )
                                    )
                                )
                        )
                        .put(
                            "4",
                            JSONObject()
                                .put("title", "File:Vertical_Speaker.png")
                                .put(
                                    "imageinfo",
                                    JSONArray().put(
                                        JSONObject()
                                            .put("mime", "image/png")
                                            .put("url", "https://upload.wikimedia.org/portrait.png")
                                            .put("thumburl", "https://upload.wikimedia.org/portrait_900.png")
                                            .put("thumbwidth", 900)
                                            .put("thumbheight", 1200)
                                            .put("descriptionurl", "https://commons.wikimedia.org/wiki/File:Vertical_Speaker.png")
                                            .put(
                                                "extmetadata",
                                                JSONObject()
                                                    .put("LicenseShortName", JSONObject().put("value", "<b>Public Domain</b>"))
                                                    .put("Artist", JSONObject().put("value", "<span>White House</span>"))
                                            )
                                    )
                                )
                        )
                )
            )
            .toString()

        val results = VideoWebMediaClient.parseWikimediaSearchResponse(
            rawJson = mockResponse,
            orientation = "PORTRAIT",
            limit = 5
        )
        assertEquals(2, results.size)
        assertEquals("Vertical_Speaker.png", results[0].title)
        assertEquals("PORTRAIT", results[0].orientation)
        assertEquals("Public Domain", results[0].license)
        assertEquals("White House (Public Domain)", results[0].attribution)

        assertEquals("Wide_Stage.jpg", results[1].title)
        assertEquals("LANDSCAPE", results[1].orientation)
        assertEquals("Jane Doe (CC BY 4.0)", results[1].attribution)
    }

    @Test
    fun directorMacros_arrowPhotoRevealAndLogoVsCompareExpandProperly() {
        val arrowJson = JSONObject()
            .put("macro", "arrow_photo_reveal")
            .put("start_ms", 1_000L)
            .put("end_ms", 4_200L)
            .put("asset_id", "trump_speech_img")
            .put("caption", "سخنرانی ۱۲ آبان")
        val arrowRes = VideoEditMacros.applyMacro(arrowJson)
        assertNotNull(arrowRes)
        assertEquals(1, arrowRes!!.imageOverlays.size)
        val photo = arrowRes.imageOverlays[0]
        assertEquals(ImageFramePreset.PORTRAIT_4_5, photo.framePreset)
        assertEquals(ImageFitMode.CENTER_CROP, photo.fitMode)
        assertTrue(photo.kenBurnsEnabled)
        assertEquals("trump_speech_img", photo.assetId)
        assertEquals(1, arrowRes.shapes.size)
        assertEquals(DrawOnShapeType.ARROW_CURVED, arrowRes.shapes[0].shapeType)
        assertEquals(1, arrowRes.callouts.size)
        assertEquals(CalloutFrameStyle.SOURCE_CITATION.name, arrowRes.callouts[0].style)
        assertEquals(2, arrowRes.sfx.size)

        val vsJson = JSONObject()
            .put("macro", "logo_vs_compare")
            .put("start_ms", 5_000L)
            .put("end_ms", 8_500L)
            .put("left_asset_id", "chatgpt_logo")
            .put("right_asset_id", "claude_logo")
            .put("left_label", "ChatGPT")
            .put("right_label", "Claude")
        val vsRes = VideoEditMacros.applyMacro(vsJson)
        assertNotNull(vsRes)
        assertEquals(2, vsRes!!.imageOverlays.size)
        assertTrue(vsRes.imageOverlays.all { it.framePreset == ImageFramePreset.ICON_BADGE })
        assertTrue(vsRes.imageOverlays.all { it.fitMode == ImageFitMode.FIT_CENTER })
        assertTrue(vsRes.imageOverlays.all { it.paddingFraction > 0.0f })
        assertEquals(3, vsRes.callouts.size)
        assertEquals("VS", vsRes.callouts[0].text)
        assertEquals("ChatGPT", vsRes.callouts[1].text)
        assertEquals("Claude", vsRes.callouts[2].text)
        assertEquals(1, vsRes.vfx.size)
        assertEquals(VfxEffectType.SPARKLE_BURST, vsRes.vfx[0].effectType)
        assertEquals(2, vsRes.sfx.size)
    }
}

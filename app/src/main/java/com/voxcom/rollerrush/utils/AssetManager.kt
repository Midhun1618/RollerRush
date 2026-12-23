package com.voxcom.rollerrush.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.voxcom.rollerrush.data.CharacterData
import com.voxcom.rollerrush.data.SkinCatalog
import com.voxcom.rollerrush.entities.ObstacleType
import com.voxcom.rollerrush.player.PlayerSprites
import com.voxcom.rollerrush.player.Rig
import java.io.IOException
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import com.voxcom.rollerrush.data.ShopCatalog

/**
 * Loads / generates every bitmap ONCE.
 *
 * For each asset we first look in  assets/<folder>/<name>.png  (see assets/README.txt).
 * If the file is missing a placeholder is drawn procedurally, so the game runs with no artwork.
 * Nothing here is ever called from onDraw: bitmaps are created at load time and re-used.
 */
class AssetManager(private val context: Context) {

    private var loaded = false

    private lateinit var obstacleBitmaps: Array<Bitmap>
    lateinit var coinBitmap: Bitmap
        private set
    lateinit var rushRubyBitmap: Bitmap
        private set
    lateinit var farBackground: Bitmap
        private set
    lateinit var foregroundBackground: Bitmap
        private set
    lateinit var midBackground: Bitmap
        private set
    lateinit var groundTile: Bitmap
        private set
    lateinit var introBackground: Bitmap
        private set
    lateinit var rushRubyGlowBitmap: Bitmap
        private set
    // Decorative roadside scenery — visual only, no collision.
    lateinit var roadsideOldGrill: Bitmap
        private set

    lateinit var roadsideGrill: Bitmap
        private set

    lateinit var roadsideDamagedGrill: Bitmap
        private set

    lateinit var roadsideShrub: Bitmap
        private set

    lateinit var roadsideShop: Bitmap
        private set

    lateinit var mysteryBubbleBitmap: Bitmap
        private set
    lateinit var reviveBubbleBitmap: Bitmap
        private set
    lateinit var reviveThunderFrames: Array<Bitmap>
        private set
    lateinit var landingSmokeBitmap: Bitmap
        private set
    lateinit var mysteryBurstFrames: Array<Bitmap>
        private set
    lateinit var pigeonIdleFrames: Array<Bitmap>
        private set
    lateinit var roadsideFence: Bitmap
        private set

    lateinit var roadsideTree: Bitmap
        private set

    lateinit var pigeonFlyingFrames: Array<Bitmap>
        private set
    private lateinit var speedBoostEffectFrames: Array<Bitmap>
    lateinit var closeCallBitmap: Bitmap
        private set

    private var speedBoostEffectLoaded = false

    lateinit var containerBitmaps: Array<Bitmap>
        private set

    fun containerBitmap(index: Int): Bitmap {
        return containerBitmaps[index.coerceIn(0, 5)]
    }

    fun speedBoostEffectFrame(index: Int): Bitmap {
        return speedBoostEffectFrames[
            index.coerceAtLeast(0) % speedBoostEffectFrames.size
        ]
    }
    lateinit var speedBoostFrames: Array<Bitmap>
        private set

    lateinit var speedBoostParticle: Bitmap
        private set

    fun obstacleBitmap(type: ObstacleType): Bitmap = obstacleBitmaps[type.ordinal]

    /** Idempotent and thread-safe: call from Splash (background thread) and defensively from GameActivity. */
    @Synchronized
    fun ensureLoaded() {
        if (loaded) return
        val s = Constants.BITMAP_SCALE

        containerBitmaps = Array(6) { index ->
            make(
                "containers/container${index + 1}.webp",
                1627,
                384
            ) { _, _, _ ->
                // Transparent fallback if the container image is missing.
            }
        }

        obstacleBitmaps = arrayOf(
            obstacle("obstacles/short_cone.webp", 22f, 26f) { c, w, h -> drawCrate(c, w, h) },
            obstacle("obstacles/long_cone.webp", 20f, 58f) { c, w, h -> drawPillar(c, w, h) },
            obstacle("obstacles/rolling_tyre.webp", 24f, 24f) { c, w, h -> drawSpiky(c, w, h) },
            obstacle("obstacles/block.webp", 38f, 24f) { c, w, h -> drawOverhead(c, w, h) },
            obstacle("obstacles/shopping_cart.webp", Constants.SHOPPING_CART_WIDTH, Constants.SHOPPING_CART_HEIGHT) { c, w, h -> drawShoppingCartFallback(c, w, h) },
            obstacle("obstacles/barricade.webp", Constants.BARRICADE_WIDTH, Constants.BARRICADE_HEIGHT) { c, w, h -> drawBarricadeFallback(c, w, h) }

        )
        coinBitmap = make("coins/rush_coin.webp", (Constants.COIN_RADIUS * 2 * s).toInt(), (Constants.COIN_RADIUS * 2 * s).toInt()) { c, w, h ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.rgb(255, 193, 7); c.drawOval(0f, 0f, w, h, p)
            p.color = Color.rgb(255, 224, 102); c.drawOval(w * 0.15f, h * 0.15f, w * 0.85f, h * 0.85f, p)
            p.color = Color.rgb(255, 193, 7); c.drawRect(w * 0.44f, h * 0.28f, w * 0.56f, h * 0.72f, p)
        }
        rushRubyBitmap = make(
            "coins/rush_ruby.webp",
            (Constants.COIN_RADIUS * 2.6f * Constants.BITMAP_SCALE).toInt(),
            (Constants.COIN_RADIUS * 2.6f * Constants.BITMAP_SCALE).toInt()
        ) { canvas, width, height ->
            val diamondPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(220, 20, 60)
            }

            val diamond = Path().apply {
                moveTo(width * 0.5f, height * 0.04f)
                lineTo(width * 0.96f, height * 0.38f)
                lineTo(width * 0.5f, height * 0.96f)
                lineTo(width * 0.04f, height * 0.38f)
                close()
            }

            canvas.drawPath(diamond, diamondPaint)

            val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 170, 190)
            }

            val highlight = Path().apply {
                moveTo(width * 0.5f, height * 0.12f)
                lineTo(width * 0.76f, height * 0.38f)
                lineTo(width * 0.5f, height * 0.48f)
                lineTo(width * 0.28f, height * 0.38f)
                close()
            }

            canvas.drawPath(highlight, highlightPaint)
        }

        closeCallBitmap = make(
            "effects/too_close_tag.webp",
            (240f * Constants.BITMAP_SCALE).toInt(),
            (135f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        landingSmokeBitmap = make(
            "effects/dust_cloud.png",
            135,
            135
        ) { _, _, _ -> }

        mysteryBubbleBitmap = make(
            "collectibles/mystery_bubble.webp",
            (54f * Constants.BITMAP_SCALE).toInt(),
            (54f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        // Revive scene artwork. The source files are transparent WebP images.
        reviveBubbleBitmap = make(
            "effects/revive_bubble.webp",
            (220f * Constants.BITMAP_SCALE).toInt(),
            (220f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        // All three thunder assets share a portrait aspect ratio (1080 x 1350).
        reviveThunderFrames = Array(3) { index ->
            make(
                "effects/revive_thunder_${index + 1}.webp",
                (120f * Constants.BITMAP_SCALE).toInt(),
                (150f * Constants.BITMAP_SCALE).toInt()
            ) { _, _, _ -> }
        }
        // Mystery reward burst animation frames.
        val mysteryBurstSize =
            (128f * Constants.BITMAP_SCALE).toInt().coerceAtLeast(1)

        mysteryBurstFrames = Array(4) { index ->
            make(
                "collectibles/mystery_overlay${index + 1}.webp",
                mysteryBurstSize,
                mysteryBurstSize
            ) { _, _, _ ->
                // Transparent fallback if an image is missing.
            }
        }

        rushRubyGlowBitmap = make(
            "coins/rush_ruby_glow.webp",
            (Constants.COIN_RADIUS * 6.5f * Constants.BITMAP_SCALE).toInt(),
            (Constants.COIN_RADIUS * 6.5f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ ->
            // Transparent fallback if the lighting image is missing.
        }
        // Transparent roadside scenery.
// Sizes are in game-world units multiplied by BITMAP_SCALE.

        roadsideDamagedGrill = make(
            "background/roadside/old_damaged_grill.webp",
            (150f * Constants.BITMAP_SCALE).toInt(),
            (68f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        roadsideGrill = make(
            "background/roadside/grill.webp",
            (115f * Constants.BITMAP_SCALE).toInt(),
            (58f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        roadsideShrub = make(
            "background/roadside/shrub.webp",
            (55f * Constants.BITMAP_SCALE).toInt(),
            (42f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        roadsideOldGrill = make(
            "background/roadside/shrub1.webp",
            (62f * Constants.BITMAP_SCALE).toInt(),
            (46f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        roadsideFence = make(
            "background/roadside/wooden_fence3.webp",
            (160f * Constants.BITMAP_SCALE).toInt(),
            (52f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        roadsideTree = make(
            "background/roadside/tree1.webp",
            (250f * Constants.BITMAP_SCALE).toInt(),
            (150f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        roadsideShop = make(
            "background/roadside/grill.webp",
            (150f * Constants.BITMAP_SCALE).toInt(),
            (112f * Constants.BITMAP_SCALE).toInt()
        ) { _, _, _ -> }

        val bg = 2
        farBackground = make("background/far_bg.webp", TILE_W * bg, 200 * bg) { c, w, h -> drawHills(c, w, h) }
        midBackground = make("background/mid_bg.webp", TILE_W * bg, 140 * bg) { c, w, h -> drawBuildings(c, w, h) }
        groundTile = make("background/ground_bg.webp", 280 * 3, Constants.GROUND_THICKNESS.toInt() * 3) { c, w, h -> drawGround(c, w, h) }

        introBackground = make(
            "background/building_intro_latest.png",
            Constants.INTRO_BACKGROUND_WORLD_WIDTH.toInt(),
            Constants.INTRO_BACKGROUND_WORLD_HEIGHT.toInt()
        ) { c, w, h -> drawIntroFallback(c, w, h) }

        val boostW =
            (40f * Constants.BITMAP_SCALE).toInt()

        val boostH =
            (40f * Constants.BITMAP_SCALE).toInt()

        speedBoostFrames = arrayOf(
            make(
                "powerups/volt_booster1.webp",
                boostW,
                boostH
            ) { c, w, h ->
                drawSpeedBoostFallback(c, w, h)
            },

            make(
                "powerups/volt_booster2.webp",
                boostW,
                boostH
            ) { c, w, h ->
                drawSpeedBoostFallback(c, w, h)
            },

            make(
                "powerups/volt_booster3.webp",
                boostW,
                boostH
            ) { c, w, h ->
                drawSpeedBoostFallback(c, w, h)
            },
            make(
                "powerups/volt_booster4.webp",
                boostW,
                boostH
            ) { c, w, h ->
                drawSpeedBoostFallback(c, w, h)
            }
        )

        speedBoostParticle = make(
            "powerups/volt_particle.png",
            (25f * Constants.BITMAP_SCALE).toInt(),
            (25f * Constants.BITMAP_SCALE).toInt()
        ) { c, w, h ->
            // Fallback only if the PNG is missing.
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.color = Color.CYAN
            c.drawCircle(
                w / 2f,
                h / 2f,
                w * 0.35f,
                p
            )
        }
        farBackground = make(
            "background/far_bg.webp",
            TILE_W * 2,
            200 * 2
        ) { c, w, h ->
            drawHills(c, w, h)
        }

        midBackground = make(
            "background/mid_bg.webp",
            TILE_W * 2,
            140 * 2
        ) { c, w, h ->
            drawBuildings(c, w, h)
        }
        foregroundBackground = make(
            "background/foreground_bg.webp",
            TILE_W * 2,
            100 * 2
        ) { c, w, h ->
            // Fallback if the image is missing.
            drawHills(c, w, h)
        }
        // ------------------------------------------------------------
// PIGEON ANIMATIONS
// ------------------------------------------------------------

        val pigeonSize = (58f * Constants.BITMAP_SCALE).toInt()

        pigeonIdleFrames = arrayOf(
            make(
                "background/pigeons/pigeon_idle.webp",
                pigeonSize,
                pigeonSize
            ) { _, _, _ -> },

            make(
                "background/pigeons/pigeon_idle2.webp",
                pigeonSize,
                pigeonSize
            ) { _, _, _ -> },

            make(
                "background/pigeons/pigeon_idle3.webp",
                pigeonSize,
                pigeonSize
            ) { _, _, _ -> }
        )

        pigeonFlyingFrames = Array(4) { index ->
            make(
                "background/pigeons/pigeon_flying${index + 1}.webp",
                pigeonSize,
                pigeonSize
            ) { _, _, _ -> }
        }


        loaded = true
    }

    /** Builds the 15 bitmaps of a skater from the selected skins. Call when a game / preview starts, not per frame. */
    fun createPlayerSprites(ch: CharacterData): PlayerSprites {
        val skin = SkinCatalog.colorFor(ch.headSkin)
        val hair = SkinCatalog.colorFor(ch.hairSkin)
        val shirt = SkinCatalog.colorFor(ch.torsoSkin)
        val pants = SkinCatalog.colorFor(ch.legSkin)
        val skate = SkinCatalog.colorFor(ch.skateSkin)

        loadSpeedBoostEffects(ch.skateSkin)

        fun part(id: String, part: String, wU: Float, hU: Float, draw: (Canvas, Float, Float) -> Unit): Bitmap =
            make("player/$part.png", (wU * Constants.BITMAP_SCALE).toInt(), (hU * Constants.BITMAP_SCALE).toInt(), draw)

        fun limb(id: String, name: String, len: Float, thick: Float, color: Int) =
            part(id, name, thick, len + thick) { c, w, h -> roundRect(c, 0f, 0f, w, h, w / 2f, color) }

        fun handBmp(id: String, color: Int) = part(id, "hand", Rig.HAND_SIZE, Rig.HAND_SIZE) { c, w, h ->
            paint(color).let { c.drawOval(0f, 0f, w, h, it) }
        }


        fun skateBmp(): Bitmap {
            val file = ShopCatalog.skate(ch.skateSkin)
                ?.assetName
                ?.takeIf { it.isNotBlank() }

            if (file != null) {
                loadFromAssets(
                    "shop/skates/$file",
                    (Rig.SKATE_W * Constants.BITMAP_SCALE).toInt(),
                    (Rig.SKATE_H * Constants.BITMAP_SCALE).toInt()
                )?.let { return it }
            }

            return part(
                ch.skateSkin,
                "skate",
                Rig.SKATE_W,
                Rig.SKATE_H
            ) { c, w, h ->
                drawSkate(c, w, h, skate)
            }
        }

        fun skateFarBmp(): Bitmap = skateBmp()


        // Load the particle PNG belonging to the selected skate.
        // If it is missing, generate a visible energy particle instead.
        val particleFile = ShopCatalog.skate(ch.skateSkin)
            ?.particleName
            ?.takeIf { it.isNotBlank() }
            ?: "particle_cross_rider.png"

        val particleColor = when (ch.skateSkin) {
            "skate_ice" -> Color.rgb(100, 225, 255)
            "skate_sunset_rush" -> Color.rgb(255, 115, 65)
            "skate_pixel_pop" -> Color.rgb(255, 65, 220)
            "skate_night_shift" -> Color.rgb(175, 185, 220)
            "skate_aero" -> Color.rgb(65, 170, 255)
            "skate_nitro_edge" -> Color.rgb(255, 75, 45)
            "skate_sonic_wave" -> Color.rgb(80, 255, 230)
            "skate_gold_standard" -> Color.rgb(255, 195, 55)
            "skate_drift_king" -> Color.rgb(190, 205, 220)
            "skate_cross_rider" -> Color.rgb(255, 140, 45)
            "skate_volt" -> Color.rgb(100, 255, 70)
            "skate_street_tox" -> Color.rgb(80, 255, 100)
            "skate_inferno" -> Color.rgb(255, 65, 25)
            "skate_thunderbolt" -> Color.rgb(255, 235, 90)
            "skate_titanium_x" -> Color.rgb(160, 210, 230)
            "skate_neon_phantom" -> Color.rgb(210, 70, 255)
            "skate_skull_ride" -> Color.rgb(200, 240, 255)
            "skate_cosmic_drift" -> Color.rgb(165, 100, 255)
            "skate_solar_flare" -> Color.rgb(255, 150, 35)
            "skate_void_reaper" -> Color.rgb(235, 35, 80)
            "skate_infinity" -> Color.rgb(120, 255, 220)
            else -> Color.rgb(255, 65, 85)
        }

        val skateParticleBitmap = make(
            "powerups/skate_particles/$particleFile",
            128,
            128
        ) { canvas, width, height ->
            // Fallback artwork used automatically when the selected PNG is absent.
            val cx = width / 2f
            val cy = height / 2f

            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = particleColor
                alpha = 45
            }
            canvas.drawCircle(cx, cy, width * 0.43f, glowPaint)

            glowPaint.alpha = 100
            canvas.drawCircle(cx, cy, width * 0.27f, glowPaint)

            val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                alpha = 235
            }

            val spark = Path().apply {
                moveTo(cx, height * 0.06f)
                lineTo(width * 0.61f, height * 0.40f)
                lineTo(width * 0.94f, cy)
                lineTo(width * 0.61f, height * 0.60f)
                lineTo(cx, height * 0.94f)
                lineTo(width * 0.39f, height * 0.60f)
                lineTo(width * 0.06f, cy)
                lineTo(width * 0.39f, height * 0.40f)
                close()
            }
            canvas.drawPath(spark, corePaint)
        }



        val far = 0.72f // far-side limbs are darker to suggest depth
        return PlayerSprites(
            head = part(ch.headSkin, "head", Rig.HEAD_W, Rig.HEAD_H) { c, w, h -> drawHead(c, w, h, skin) },
            hair = part(ch.hairSkin, "hair", Rig.HAIR_W, Rig.HAIR_H) { c, w, h -> roundRect(c, 0f, 0f, w, h, h * 0.45f, hair) },
            torso = part(ch.torsoSkin, "torso", Rig.TORSO_W, Rig.TORSO_H) { c, w, h -> roundRect(c, 0f, 0f, w, h - 2f * Constants.BITMAP_SCALE, w * 0.3f, shirt) },
            upperArm = limb(ch.torsoSkin, "arm", Rig.UPPER_ARM_LEN, Rig.UPPER_ARM_THICK, shirt),
            forearm = limb(ch.headSkin, "forearm", Rig.FOREARM_LEN, Rig.FOREARM_THICK, skin),
            hand = handBmp(ch.headSkin, skin),
            thigh = limb(ch.legSkin, "thigh", Rig.THIGH_LEN, Rig.THIGH_THICK, pants),
            shin = limb(ch.legSkin, "shin", Rig.SHIN_LEN, Rig.SHIN_THICK, pants),
            skate = skateBmp(),
            upperArmFar = limb(ch.torsoSkin, "arm_far", Rig.UPPER_ARM_LEN, Rig.UPPER_ARM_THICK, darken(shirt, far)),
            forearmFar = limb(ch.headSkin, "forearm_far", Rig.FOREARM_LEN, Rig.FOREARM_THICK, darken(skin, far)),
            handFar = handBmp(ch.headSkin, darken(skin, far)),
            thighFar = limb(ch.legSkin, "thigh_far", Rig.THIGH_LEN, Rig.THIGH_THICK, darken(pants, far)),
            shinFar = limb(ch.legSkin, "shin_far", Rig.SHIN_LEN, Rig.SHIN_THICK, darken(pants, far)),
            skateFar = skateFarBmp(),
            skateParticle = skateParticleBitmap
        )
    }
    private fun loadSpeedBoostEffects(skateSkin: String) {

        val folder = when (skateSkin) {
            "skate_basic",
            "skate_default" -> "red"

            "skate_ice" -> "ice"

            "skate_aero",
            "skate_2" -> "aero"

            "skate_inferno" -> "inferno"

            "skate_volt" -> "volt"

            else -> "red"
        }

        val effectW = 100f
        val effectH = 100f

        speedBoostEffectFrames = Array(4) { index ->
            make(
                "powerups/effects/$folder/effect${index + 1}.png",
                (effectW * Constants.BITMAP_SCALE).toInt(),
                (effectH * Constants.BITMAP_SCALE).toInt()
            ) { c, w, h ->
            }
        }

        speedBoostEffectLoaded = true
    }

    fun release() {
        if (!loaded) return

        obstacleBitmaps.forEach { it.recycle() }

        listOf(
            coinBitmap,
            rushRubyBitmap,
            farBackground,
            midBackground,
            groundTile,
            landingSmokeBitmap,
            introBackground,
            reviveBubbleBitmap
        ).forEach { bitmap ->
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }

        if (speedBoostEffectLoaded) {
            speedBoostEffectFrames.forEach {
                if (!it.isRecycled) {
                    it.recycle()
                }
            }
            speedBoostEffectLoaded = false
        }

        if (::mysteryBurstFrames.isInitialized) {
            mysteryBurstFrames.forEach { bitmap ->
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }

        if (::reviveThunderFrames.isInitialized) {
            reviveThunderFrames.forEach { bitmap ->
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
        if (::pigeonIdleFrames.isInitialized) {
            pigeonIdleFrames.forEach {
                if (!it.isRecycled) it.recycle()
            }
        }

        if (::pigeonFlyingFrames.isInitialized) {
            pigeonFlyingFrames.forEach {
                if (!it.isRecycled) it.recycle()
            }
        }
        if (::containerBitmaps.isInitialized) {
            containerBitmaps.forEach {
                if (!it.isRecycled) {
                    it.recycle()
                }
            }
        }
        if (::closeCallBitmap.isInitialized && !closeCallBitmap.isRecycled) {
            closeCallBitmap.recycle()
        }

        loaded = false

        speedBoostFrames.forEach {
            if (!it.isRecycled) {
                it.recycle()
            }
        }

        if (!speedBoostParticle.isRecycled) {
            speedBoostParticle.recycle()
        }

        if (::mysteryBubbleBitmap.isInitialized &&
            !mysteryBubbleBitmap.isRecycled
        ) {
            mysteryBubbleBitmap.recycle()
        }


    }

    private fun drawSpeedBoostFallback(
        c: Canvas,
        w: Float,
        h: Float
    ) {
        val p = paint(Color.rgb(40, 200, 255))

        c.drawCircle(
            w / 2f,
            h / 2f,
            w * 0.35f,
            p
        )

        p.color = Color.WHITE

        val path = Path()

        path.moveTo(
            w * 0.58f,
            h * 0.15f
        )

        path.lineTo(
            w * 0.35f,
            h * 0.52f
        )

        path.lineTo(
            w * 0.50f,
            h * 0.52f
        )

        path.lineTo(
            w * 0.42f,
            h * 0.85f
        )

        path.lineTo(
            w * 0.70f,
            h * 0.43f
        )

        path.lineTo(
            w * 0.54f,
            h * 0.43f
        )

        path.close()

        c.drawPath(path, p)
    }

    // ------------------------------------------------------------------ helpers
    private fun obstacle(path: String, wU: Float, hU: Float, draw: (Canvas, Float, Float) -> Unit): Bitmap =
        make(path, (wU * Constants.BITMAP_SCALE).toInt(), (hU * Constants.BITMAP_SCALE).toInt(), draw)

    /** Try file in assets/, else draw the placeholder. */
    private fun make(path: String, w: Int, h: Int, draw: (Canvas, Float, Float) -> Unit): Bitmap {
        loadFromAssets(path, w, h)?.let { return it }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), w.toFloat(), h.toFloat())
        return bmp
    }

    private fun loadFromAssets(path: String, w: Int, h: Int): Bitmap? = try {
        context.assets.open(path).use { stream ->
            BitmapFactory.decodeStream(stream)?.let {
                if (it.width == w && it.height == h) it else Bitmap.createScaledBitmap(it, w, h, true).also { _ -> it.recycle() }
            }
        }
    } catch (e: IOException) { null }

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun roundRect(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, color: Int) {
        c.drawRoundRect(RectF(l, t, r, b), rad, rad, paint(color))
    }

    private fun darken(color: Int, f: Float) =
        Color.rgb((Color.red(color) * f).toInt(), (Color.green(color) * f).toInt(), (Color.blue(color) * f).toInt())

    private fun drawIntroFallback(c: Canvas, w: Float, h: Float) {
        c.drawRect(0f, 0f, w, h, paint(Color.rgb(110, 198, 255)))
        c.drawRect(0f, h * 0.62f, w, h, paint(Color.rgb(74, 78, 105)))
        c.drawRect(0f, h * 0.60f, w, h * 0.63f, paint(Color.rgb(154, 140, 152)))
    }

    // ------------------------------------------------------- placeholder drawing
    private fun drawHead(c: Canvas, w: Float, h: Float, skin: Int) {
        c.drawOval(0f, 0f, w, h, paint(skin))
        c.drawCircle(w * 0.72f, h * 0.42f, w * 0.07f, paint(Color.BLACK)) // eye: shows facing direction (right)
    }

    private fun drawSkate(c: Canvas, w: Float, h: Float, color: Int) {
        roundRect(c, 0f, 0f, w, h * 0.55f, h * 0.15f, color)                 // boot
        val dark = paint(Color.rgb(40, 40, 40))
        c.drawRect(w * 0.05f, h * 0.55f, w * 0.95f, h * 0.65f, dark)          // plate
        for (cx in floatArrayOf(0.2f, 0.5f, 0.8f)) c.drawCircle(w * cx, h * 0.80f, h * 0.2f, dark) // wheels
    }

    private fun drawCrate(c: Canvas, w: Float, h: Float) {
        c.drawRect(0f, 0f, w, h, paint(Color.rgb(160, 110, 60)))
        val p = paint(Color.rgb(100, 65, 30)).apply { style = Paint.Style.STROKE; strokeWidth = w * 0.08f }
        c.drawRect(w * 0.04f, h * 0.04f, w * 0.96f, h * 0.96f, p)
        c.drawLine(0f, 0f, w, h, p); c.drawLine(w, 0f, 0f, h, p)
    }

    private fun drawPillar(c: Canvas, w: Float, h: Float) {
        c.drawRect(0f, 0f, w, h, paint(Color.rgb(90, 100, 120)))
        val stripe = paint(Color.rgb(255, 214, 10))
        var y = h * 0.1f
        while (y < h) { c.drawRect(0f, y, w, y + h * 0.06f, stripe); y += h * 0.16f }
    }

    private fun drawOverhead(c: Canvas, w: Float, h: Float) {
        c.drawRoundRect(RectF(0f, h * 0.20f, w, h * 0.80f), h * 0.20f, h * 0.20f,
            paint(Color.rgb(220, 55, 55)))
        val stripe = paint(Color.rgb(255, 214, 10))
        var x = -h
        while (x < w) {
            c.save()
            c.rotate(-28f, x + h * 0.5f, h * 0.5f)
            c.drawRect(x, h * 0.38f, x + h * 0.30f, h * 0.62f, stripe)
            c.restore()
            x += h * 0.75f
        }
    }

    private fun drawSpiky(c: Canvas, w: Float, h: Float) {
        val p = paint(Color.rgb(214, 40, 40))
        val path = Path()
        val spikes = 8
        for (i in 0 until spikes * 2) {
            val ang = i * PI.toFloat() / spikes
            val r = if (i % 2 == 0) 0.5f else 0.32f
            val x = w / 2f + kotlin.math.cos(ang) * w * r
            val y = h / 2f + sin(ang) * h * r
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close(); c.drawPath(path, p)
        c.drawCircle(w / 2f, h / 2f, w * 0.15f, paint(Color.WHITE))
    }

    private fun drawHills(c: Canvas, w: Float, h: Float) {
        // Integer number of sine periods across the tile => the edges match => seamless tiling.
        val p = paint(Color.rgb(157, 180, 192))
        val twoPi = 2f * PI.toFloat()
        for (x in 0 until w.toInt()) {
            val t = x / w
            val top = h - (0.45f * h + 0.2f * h * sin(twoPi * 2f * t) + 0.12f * h * sin(twoPi * 5f * t + 1f))
            c.drawRect(x.toFloat(), top, x + 1f, h, p)
        }
    }

    private fun drawBuildings(c: Canvas, w: Float, h: Float) {
        val rng = Random(7)
        val body = paint(Color.rgb(92, 107, 115))
        val win = paint(Color.rgb(200, 210, 150))
        var x = 0f
        while (x < w) {
            val bw = minOf((60f + rng.nextFloat() * 50f) * 2f, w - x)
            val bh = (50f + rng.nextFloat() * 80f) * 2f
            c.drawRect(x, h - bh, x + bw, h, body)
            var wy = h - bh + 12f
            while (wy < h - 16f) { var wx = x + 10f; while (wx < x + bw - 14f) { c.drawRect(wx, wy, wx + 8f, wy + 10f, win); wx += 22f }; wy += 26f }
            x += bw + 4f
        }
    }

    private fun drawGround(c: Canvas, w: Float, h: Float) {
        c.drawRect(0f, 0f, w, h, paint(Color.rgb(74, 78, 105)))
        c.drawRect(0f, 0f, w, h * 0.1f, paint(Color.rgb(154, 140, 152)))            // kerb
        c.drawRect(w * 0.16f, h * 0.5f, w * 0.5f, h * 0.55f, paint(Color.rgb(201, 173, 167))) // lane dash
    }

    private fun drawShoppingCartFallback(c: Canvas, w: Float, h: Float) {
        val frame = paint(Color.rgb(105, 108, 112)).apply {
            style = Paint.Style.STROKE
            strokeWidth = (w * 0.045f).coerceAtLeast(2f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val basket = Path().apply {
            moveTo(w * 0.08f, h * 0.12f)
            lineTo(w * 0.68f, h * 0.12f)
            lineTo(w * 0.58f, h * 0.57f)
            lineTo(w * 0.18f, h * 0.57f)
            close()
        }
        c.drawPath(basket, frame)
        for (i in 1..5) {
            val x = w * (0.08f + i * 0.095f)
            c.drawLine(x, h * 0.16f, x - w * 0.04f, h * 0.52f, frame)
        }
        c.drawLine(w * 0.18f, h * 0.31f, w * 0.63f, h * 0.31f, frame)
        c.drawLine(w * 0.18f, h * 0.45f, w * 0.60f, h * 0.45f, frame)
        c.drawLine(w * 0.58f, h * 0.57f, w * 0.43f, h * 0.80f, frame)
        c.drawLine(w * 0.43f, h * 0.80f, w * 0.76f, h * 0.80f, frame)
        val wheelPaint = paint(Color.rgb(145, 48, 79))
        c.drawCircle(w * 0.40f, h * 0.88f, h * 0.10f, wheelPaint)
        c.drawCircle(w * 0.78f, h * 0.88f, h * 0.10f, wheelPaint)
    }

    private fun drawBarricadeFallback(c: Canvas, w: Float, h: Float) {
        val legPaint = paint(Color.rgb(130, 105, 94))
        c.drawRect(w * 0.08f, h * 0.10f, w * 0.22f, h, legPaint)
        c.drawRect(w * 0.78f, h * 0.10f, w * 0.92f, h, legPaint)
        val beam = RectF(w * 0.12f, h * 0.02f, w * 0.88f, h * 0.25f)
        c.drawRect(beam, paint(Color.rgb(245, 235, 220)))
        val stripePaint = paint(Color.rgb(255, 120, 24))
        val stripeWidth = beam.height() * 0.72f
        var x = beam.left - stripeWidth
        while (x < beam.right) {
            val stripe = Path().apply {
                moveTo(x, beam.bottom)
                lineTo(x + stripeWidth, beam.bottom)
                lineTo(x + stripeWidth * 1.55f, beam.top)
                lineTo(x + stripeWidth * 0.55f, beam.top)
                close()
            }
            c.drawPath(stripe, stripePaint)
            x += stripeWidth * 1.5f
        }
    }



    companion object { const val TILE_W = 1000 }
}

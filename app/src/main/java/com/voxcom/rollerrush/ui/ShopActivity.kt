package com.voxcom.rollerrush.ui

import android.animation.ObjectAnimator
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.content.res.AppCompatResources
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.LinearSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.voxcom.rollerrush.R
import com.voxcom.rollerrush.RollerRushApp
import com.voxcom.rollerrush.audio.GameSoundEffects
import com.voxcom.rollerrush.data.GamePreferences
import com.voxcom.rollerrush.data.InventoryData
import com.voxcom.rollerrush.data.PlayerData
import com.voxcom.rollerrush.data.ShopCatalog
import com.voxcom.rollerrush.data.ShopItem
import com.voxcom.rollerrush.data.SkateRarity
import com.voxcom.rollerrush.data.SkateStats
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import android.view.Gravity
import android.widget.FrameLayout

class ShopActivity : AppCompatActivity() {

    private lateinit var playerData: PlayerData
    private lateinit var inventory: InventoryData
    private lateinit var coinsLabel: TextView
    private lateinit var rubiesLabel: TextView
    private lateinit var recycler: RecyclerView
    private lateinit var carouselManager: CarouselLayoutManager

    private val snapHelper = LinearSnapHelper()
    private val adapter = SkateAdapter()

    private val sounds by lazy { GameSoundEffects(applicationContext) }

    private enum class Category { ALL, STARTER, PRO, APEX, MYTHIC }

    private var selectedCategory = Category.ALL

    private var lastWidth = 0
    private var lastHeight = 0
    private var pendingInitialScroll = true

    // Some catalog items temporarily reuse similar existing skate artwork.
    private val drawableByItemId = mapOf(
        "skate_basic" to "skate1",
        "skate_ice" to "skate2",
        "skate_aero" to "skate3",
        "skate_inferno" to "skate4",
        "skate_volt" to "skate5",
        "skate_sunset_rush" to "skate_sunset_rush",
        "skate_pixel_pop" to "skate_pixel_pop",
        "skate_night_shift" to "skate_night_shif",
        "skate_nitro_edge" to "skate_nitro_edge",
        "skate_sonic_wave" to "skate_sonic_wave",
        "skate_gold_standard" to "skate_gold_standard",
        "skate_drift_king" to "skate_cross_rider",
        "skate_cross_rider" to "skate_cross_rider",
        "skate_street_tox" to "skate_street_tox",
        "skate_thunderbolt" to "skate_thunderbolt",
        "skate_titanium_x" to "skate_titanium",
        "skate_neon_phantom" to "skate_phantom_neo",
        "skate_skull_ride" to "skate_skull_ride",
        "skate_cosmic_drift" to "skate_cosmic_drift",
        "skate_solar_flare" to "skate_solar_flare",
        "skate_void_reaper" to "skate_void_reaper",
        "skate_infinity" to "skate_infinity",
        "skate_mystic_redline" to "skate_mystic_redline",
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_shop)

        val preferences = GamePreferences(this)
        playerData = PlayerData(preferences)
        inventory = InventoryData(preferences)

        coinsLabel = findViewById(R.id.tvShopCoins)
        rubiesLabel = findViewById(R.id.tvShopRubies)
        recycler = findViewById(R.id.shopRecycler)

        findViewById<View>(R.id.btnShopBack).setOnClickListener { returnToHome() }
        findViewById<View>(R.id.btnAll).setOnClickListener { selectCategory(Category.ALL) }
        findViewById<View>(R.id.btnStarter).setOnClickListener { selectCategory(Category.STARTER) }
        findViewById<View>(R.id.btnPro).setOnClickListener { selectCategory(Category.PRO) }
        findViewById<View>(R.id.btnApex).setOnClickListener { selectCategory(Category.APEX) }
        findViewById<View>(R.id.btnMythic).setOnClickListener { selectCategory(Category.MYTHIC) }

        setupCarousel()
        updateCurrency()
        updateCategoryButtons()
    }

    // ---------------------------------------------------------------------
    // Carousel
    // ---------------------------------------------------------------------

    private fun setupCarousel() {
        carouselManager = CarouselLayoutManager(this)
        recycler.layoutManager = carouselManager
        recycler.adapter = adapter
        recycler.itemAnimator = null
        snapHelper.attachToRecyclerView(recycler)

        // Re-measure card sizes whenever the available area changes
        // (rotation, split-screen, different device sizes, etc.).
        recycler.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (recycler.width != lastWidth || recycler.height != lastHeight) {
                recycler.post { applySizing() }
            }
        }

        adapter.submit(itemsFor(selectedCategory))
    }

    private fun applySizing() {
        val w = recycler.width
        val h = recycler.height
        if (w == 0 || h == 0) return

        lastWidth = w
        lastHeight = h

        val margin = dp(8)

        // Card width is limited by both the height and the width available.
        val maxCardHeight = h - dp(8)
        var cardW = min(
            (maxCardHeight * CARD_ASPECT).toInt(),
            (w * 0.46f).toInt()
        ).coerceAtLeast(dp(110))
        val cardH = min((cardW / CARD_ASPECT).toInt(), h)
        cardW = (cardH * CARD_ASPECT).toInt()

        val sidePadding = ((w - cardW) / 2 - margin).coerceAtLeast(0)
        val verticalPadding = ((h - cardH) / 2).coerceAtLeast(0)

        recycler.setPadding(sidePadding, verticalPadding, sidePadding, verticalPadding)
        adapter.setSize(cardW, cardH, margin)

        if (pendingInitialScroll) {
            pendingInitialScroll = false
            val equippedIndex = adapter.indexOfId(playerData.equippedSkateId).coerceAtLeast(0)
            centerOnIndex(equippedIndex)
        } else {
            val current = currentCenterPosition().coerceAtLeast(0)
            centerOnIndex(current)
        }
    }

    private fun currentCenterPosition(): Int {
        val view = snapHelper.findSnapView(carouselManager) ?: return RecyclerView.NO_POSITION
        return recycler.getChildAdapterPosition(view)
    }

    private fun centerOnIndex(index: Int) {
        if (adapter.itemCount == 0) return
        carouselManager.scrollToPositionWithOffset(index.coerceIn(0, adapter.itemCount - 1), 0)
        recycler.post {
            val snapView = snapHelper.findSnapView(carouselManager) ?: return@post
            val distance = snapHelper.calculateDistanceToFinalSnap(carouselManager, snapView)
            if (distance != null && distance[0] != 0) {
                recycler.scrollBy(distance[0], 0)
            }
            carouselManager.applyScale()
        }
    }

    private fun centerOnView(view: View) {
        val distance = snapHelper.calculateDistanceToFinalSnap(carouselManager, view) ?: return
        if (distance[0] != 0) recycler.smoothScrollBy(distance[0], 0)
    }

    private fun itemsFor(category: Category): List<ShopItem> = when (category) {
        Category.ALL -> ShopCatalog.allSkates()
        Category.STARTER -> ShopCatalog.skatesByRarity(SkateRarity.SPEED)
        Category.PRO -> ShopCatalog.skatesByRarity(SkateRarity.PRO)
        Category.APEX -> ShopCatalog.skatesByRarity(SkateRarity.APEX)
        Category.MYTHIC -> ShopCatalog.skatesByRarity(SkateRarity.MYTHIC)
    }

    // ---------------------------------------------------------------------
    // Navigation / categories / currency
    // ---------------------------------------------------------------------

    private fun returnToHome() {
        val intent = Intent(this, MainMenuActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
        finish()
    }

    private fun selectCategory(category: Category) {
        selectedCategory = category
        updateCategoryButtons()
        adapter.submit(itemsFor(category))
        centerOnIndex(0)
    }

    private fun updateCategoryButtons() {
        setCategoryButton(R.id.btnAll, selectedCategory == Category.ALL)
        setCategoryButton(R.id.btnStarter, selectedCategory == Category.STARTER)
        setCategoryButton(R.id.btnPro, selectedCategory == Category.PRO)
        setCategoryButton(R.id.btnApex, selectedCategory == Category.APEX)
        setCategoryButton(R.id.btnMythic, selectedCategory == Category.MYTHIC)
    }

    private fun setCategoryButton(id: Int, selected: Boolean) {
        val button = findViewById<Button>(id)
        button.setTextColor(if (selected) Color.rgb(17, 24, 39) else Color.WHITE)
        button.backgroundTintList = ColorStateList.valueOf(
            if (selected) Color.rgb(255, 208, 68) else Color.rgb(38, 53, 77)
        )
    }

    private fun updateCurrency() {
        coinsLabel.text = NumberFormat.getNumberInstance(Locale.US)
            .format(playerData.coins)

        rubiesLabel.text = NumberFormat.getNumberInstance(Locale.US)
            .format(playerData.rushRubies)
    }

    // ---------------------------------------------------------------------
    // Adapter (uses res/layout/item_skate_card.xml)
    // ---------------------------------------------------------------------

    private inner class SkateAdapter : RecyclerView.Adapter<SkateAdapter.VH>() {

        private var list: List<ShopItem> = emptyList()
        private var cardWidth = 0
        private var cardHeight = 0
        private var cardMargin = 0

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val card: View = view.findViewById(R.id.skateCard)
            val artworkFrame: View = view.findViewById(R.id.skateArtworkFrame)
            val image: ImageView = view.findViewById(R.id.skateImage)
            val statusImage: ImageView = view.findViewById(R.id.ivStatus)
            val overall: TextView = view.findViewById(R.id.tvOverall)
            val rarity: TextView = view.findViewById(R.id.tvRarity)
            val name: TextView = view.findViewById(R.id.tvSkateName)
            val price: TextView = view.findViewById(R.id.tvSkatePrice)
        }
        fun submit(items: List<ShopItem>) {
            list = items
            notifyDataSetChanged()
        }

        fun refresh() = notifyDataSetChanged()

        fun setSize(width: Int, height: Int, margin: Int) {
            cardWidth = width
            cardHeight = height
            cardMargin = margin
            notifyDataSetChanged()
        }

        fun indexOfId(id: String): Int = list.indexOfFirst { it.id == id }

        override fun getItemCount(): Int = if (cardWidth == 0) 0 else list.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_skate_card, parent, false)
            return VH(view)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = list[position]
            val stats = SkateStats.forSkate(item.id)

            // Card size is calculated in applySizing() so it adapts to the screen.
            holder.itemView.layoutParams = RecyclerView.LayoutParams(cardWidth, cardHeight).apply {
                marginStart = cardMargin
                marginEnd = cardMargin
            }

            holder.card.contentDescription =
                "${item.name}, overall ${stats.overallRating} out of 100"

            holder.overall.text = stats.overallRating.toString()

            holder.artworkFrame.background = rarityCardBackground(item.rarity)
                ?: roundedBackground(
                    Color.rgb(35, 55, 80),
                    dp(11),
                    rarityColor(item.rarity)
                )

            holder.image.setImageResource(skateDrawableResource(item))

            holder.overall.text = "${stats.overallRating}"
            holder.rarity.text = rarityLabel(item.rarity)
            holder.name.text = item.name.uppercase(Locale.getDefault())

            val owned = inventory.owns(item.id)
            val equipped = playerData.equippedSkateId == item.id
            val levelLocked = !owned && (item.rushCubeExclusive || playerData.level < item.unlockLevel)
            val locked = !owned && (levelLocked || item.price > 0)

            // ---- Status image ----
            // Locked: big lock centered over the skate, skate dimmed.
            // Unlocked: small icon in the bottom corner so the skate stays visible.
            val statusParams = holder.statusImage.layoutParams as FrameLayout.LayoutParams
            if (locked) {
                val size = (cardWidth * 0.40f).toInt()
                statusParams.width = size
                statusParams.height = size
                statusParams.gravity = Gravity.CENTER
                statusParams.setMargins(0, 0, 0, 0)
                holder.statusImage.setImageResource(R.drawable.locked)
                holder.image.alpha = if (levelLocked) 0.30f else 0.55f
            } else {
                val size = (cardWidth * 0.18f).toInt()
                statusParams.width = size
                statusParams.height = size
                statusParams.gravity = Gravity.BOTTOM or Gravity.END
                statusParams.setMargins(0, 0, dp(6), dp(6))
                holder.statusImage.setImageResource(R.drawable.unlocked)
                holder.image.alpha = 1f
            }
            holder.statusImage.layoutParams = statusParams

            // ---- Text line under the name ----
            holder.price.text = when {
                equipped -> "EQUIPPED"
                owned -> "OWNED"
                item.rushCubeExclusive && !owned -> "RUSH CUBE EXCLUSIVE"
                levelLocked -> "UNLOCKS AT LEVEL ${item.unlockLevel}"
                item.price == 0 -> "FREE"
                else -> String.format(Locale.US, "%,d COINS", item.price)
            }

            holder.price.setTextColor(
                when {
                    equipped -> Color.rgb(255, 220, 105)
                    owned -> Color.rgb(112, 238, 177)
                    levelLocked -> Color.rgb(180, 190, 205)
                    else -> Color.rgb(255, 211, 75)
                }
            )

            holder.card.background = resourceDrawable(
                if (equipped) "shop_equipped_item_card_bg" else "shop_item_card_bg"
            ) ?: roundedBackground(
                Color.rgb(28, 42, 63),
                dp(14),
                if (equipped) Color.rgb(255, 211, 75) else Color.argb(100, 255, 255, 255)
            )

            // Tap the centered card to open it; tap a side card to bring it to the center.
            holder.itemView.setOnClickListener { view ->
                val pos = holder.bindingAdapterPosition
                if (pos == RecyclerView.NO_POSITION) return@setOnClickListener

                if (pos == currentCenterPosition()) {
                    showProductDialog(list[pos])
                } else {
                    centerOnView(view)
                }
            }
        }
    }

    // ---------------------------------------------------------------------
    // Product dialog (overlay)
    // ---------------------------------------------------------------------

    private fun showProductDialog(item: ShopItem) {
        val stats = SkateStats.forSkate(item.id)

        val infoOverlay = findViewById<ViewGroup>(R.id.skateinfo)
        val skatePanel = findViewById<View>(R.id.linearLayout6)
        val infoName = findViewById<TextView>(R.id.InfoName)
        val infoDesc = findViewById<TextView>(R.id.InfoDesc)
        val infoImage = infoOverlay.findViewById<ImageView>(R.id.skateImage)
        val infoPrice = findViewById<TextView>(R.id.InfoPrice)

        val speedProgress = findViewById<ProgressBar>(R.id.infoSpeedProgress)
        val jumpProgress = findViewById<ProgressBar>(R.id.infoJumpProgress)
        val controlProgress = findViewById<ProgressBar>(R.id.infoControlProgress)
        val speedValue = findViewById<TextView>(R.id.infoSpeedValue)
        val jumpValue = findViewById<TextView>(R.id.infoJumpValue)
        val controlValue = findViewById<TextView>(R.id.infoControlValue)

        val actionButton = findViewById<Button>(R.id.infoActionButton)
        val closeButton = findViewById<Button>(R.id.btnInfoClose)

        val owned = inventory.owns(item.id)
        val equipped = playerData.equippedSkateId == item.id
        val levelLocked = !owned && (item.rushCubeExclusive || playerData.level < item.unlockLevel)

        infoName.text = item.name.uppercase(Locale.getDefault())
        infoDesc.text = item.description
        infoImage.setImageResource(skateDrawableResource(item))

        speedProgress.progress = stats.speedRating
        jumpProgress.progress = stats.jumpRating
        controlProgress.progress = stats.controlRating

        speedValue.text = stats.speedRating.toString()
        jumpValue.text = stats.jumpRating.toString()
        controlValue.text = stats.controlRating.toString()

        infoPrice.text = when {
            equipped -> "EQUIPPED"
            owned -> "OWNED"
            item.rushCubeExclusive && !owned -> "RUSH CUBE EXCLUSIVE"
            levelLocked -> "LEVEL ${item.unlockLevel}"
            item.price == 0 -> "FREE"
            else -> String.format(Locale.US, "%,d", item.price)
        }

        actionButton.text = when {
            equipped -> "EQUIPPED"
            owned -> "EQUIP"
            levelLocked -> "LOCKED"
            item.price == 0 -> "CLAIM"
            else -> "BUY"
        }
        actionButton.isEnabled = !equipped && !levelLocked

        infoOverlay.visibility = View.VISIBLE

        closeButton.setOnClickListener { hideSkateInfo() }
        infoOverlay.setOnClickListener { hideSkateInfo() }
        // Taps inside the panel must not close the overlay.
        skatePanel.setOnClickListener { }

        actionButton.setOnClickListener {
                if (!inventory.owns(item.id)) {

                    if (item.rushCubeExclusive) {
                        RollerRushNotification.show(
                            this,
                            "MYSTIC REDLINE can only be unlocked from the 7th-day Rush Cube.",
                            RollerRushNotification.Type.WARNING
                        )
                        return@setOnClickListener
                    }

                    if (playerData.level < item.unlockLevel) {
                        RollerRushNotification.show(
                            this,
                            "Reach Level ${item.unlockLevel} to unlock this skate.",
                            RollerRushNotification.Type.WARNING
                        )
                        return@setOnClickListener
                    }

                    // Keep the existing purchase logic below this point.


                if (item.price > 0 && !playerData.spendCoins(item.price)) {
                    shakeBuyButton(actionButton)
                    vibrateForInsufficientCoins()

                    RollerRushNotification.show(
                        this,
                        "Not enough coins! Keep skating to earn more.",
                        RollerRushNotification.Type.WARNING
                    )

                    updateCurrency()
                    return@setOnClickListener
                }

                inventory.unlock(item.id)
                sounds.playSkatePurchased()
            }

            playerData.equippedSkateId = item.id

            updateCurrency()
            adapter.refresh()
            hideSkateInfo()
        }
    }

    private fun shakeBuyButton(button: View) {
        ObjectAnimator.ofFloat(
            button,
            View.TRANSLATION_X,
            0f,
            dp(8).toFloat(),
            -dp(8).toFloat(),
            dp(6).toFloat(),
            -dp(6).toFloat(),
            dp(3).toFloat(),
            -dp(3).toFloat(),
            0f
        ).apply {
            duration = 320
            start()
        }
    }

    @Suppress("DEPRECATION")
    private fun vibrateForInsufficientCoins() {
        val durationMs = 90L

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibrator = getSystemService(VibratorManager::class.java)?.defaultVibrator
            vibrator?.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        } else {
            val vibrator = getSystemService(Vibrator::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                vibrator?.vibrate(durationMs)
            }
        }
    }

    private fun hideSkateInfo() {
        findViewById<View>(R.id.skateinfo).visibility = View.GONE
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        val skateInfo = findViewById<View>(R.id.skateinfo)

        if (skateInfo.visibility == View.VISIBLE) {
            hideSkateInfo()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private fun skateDrawableResource(item: ShopItem): Int {
        val name = drawableByItemId[item.id]
            ?: item.assetName
                .substringAfterLast('/')
                .substringBeforeLast('.')

        val id = resources.getIdentifier(name, "drawable", packageName)
        return if (id != 0) id else R.drawable.skate1
    }

    private fun rarityCardBackground(rarity: SkateRarity): Drawable? {
        val name = when (rarity) {
            SkateRarity.SPEED -> "speed_card_bg"
            SkateRarity.PRO -> "pro_card_bg"
            SkateRarity.APEX -> "apex_card_bg"
            SkateRarity.MYTHIC -> "mythic_card_bg"
        }
        return resourceDrawable(name)
    }

    private fun resourceDrawable(name: String): Drawable? {
        val id = resources.getIdentifier(name, "drawable", packageName)
        return if (id != 0) AppCompatResources.getDrawable(this, id) else null
    }

    private fun rarityLabel(rarity: SkateRarity): String = when (rarity) {
        SkateRarity.SPEED -> "STARTER"
        SkateRarity.PRO -> "PRO"
        SkateRarity.APEX -> "APEX"
        SkateRarity.MYTHIC -> "MYTHIC"
    }

    private fun rarityColor(rarity: SkateRarity): Int = when (rarity) {
        SkateRarity.SPEED -> Color.rgb(92, 202, 235)
        SkateRarity.PRO -> Color.rgb(104, 224, 165)
        SkateRarity.APEX -> Color.rgb(255, 173, 76)
        SkateRarity.MYTHIC -> Color.rgb(210, 135, 255)
    }

    private fun roundedBackground(
        fillColor: Int,
        cornerRadius: Int,
        strokeColor: Int
    ): GradientDrawable = GradientDrawable().apply {
        setColor(fillColor)
        setCornerRadius(cornerRadius.toFloat())
        setStroke(dp(1), strokeColor)
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics
    ).toInt()

    // ---------------------------------------------------------------------
    // Lifecycle
    // ---------------------------------------------------------------------

    override fun onResume() {
        super.onResume()

        if (::playerData.isInitialized) {
            updateCurrency()
            adapter.refresh()
        }
    }

    override fun onDestroy() {
        sounds.release()
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        (application as RollerRushApp).bgmManager.playLobby()
    }

    private companion object {
        const val CARD_ASPECT = 0.70f
    }
}

private class CarouselLayoutManager(context: Context) :
    LinearLayoutManager(context, HORIZONTAL, false) {

    private val minScale = 0.76f
    private val minAlpha = 0.55f

    override fun onLayoutCompleted(state: RecyclerView.State?) {
        super.onLayoutCompleted(state)
        applyScale()
    }

    override fun scrollHorizontallyBy(
        dx: Int,
        recycler: RecyclerView.Recycler?,
        state: RecyclerView.State?
    ): Int {
        val scrolled = super.scrollHorizontallyBy(dx, recycler, state)
        applyScale()
        return scrolled
    }

    fun applyScale() {
        val center = width / 2f

        for (i in 0 until childCount) {
            val child = getChildAt(i) ?: continue
            val childCenter = (getDecoratedLeft(child) + getDecoratedRight(child)) / 2f
            val fraction = (abs(center - childCenter) / child.width.coerceAtLeast(1).toFloat())
                .coerceIn(0f, 1f)

            val scale = 1f - (1f - minScale) * fraction
            child.scaleX = scale
            child.scaleY = scale
            child.alpha = 1f - (1f - minAlpha) * fraction
        }
    }
}
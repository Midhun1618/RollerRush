
package com.voxcom.rollerrush.data

enum class ShopItemType {
    SKATE,
    CHARACTER
}

enum class SkateRarity {
    SPEED,
    PRO,
    APEX,
    MYTHIC
}

data class ShopItem(
    val id: String,
    val name: String,
    val price: Int,
    val type: ShopItemType,
    val assetName: String = "",
    val particleName: String = "",
    val description: String = "",
    val rarity: SkateRarity = SkateRarity.SPEED,
    val unlockLevel: Int = 1,
    val rushCubeExclusive: Boolean = false
)

object ShopCatalog {

    val items: List<ShopItem> = listOf(
        // STARTER / SPEED SERIES
        ShopItem(
            "skate_basic", "Red Street", 0, ShopItemType.SKATE,
            "skate1.png",
            particleName = "particle_redstreet.png",
            description = "Your original street setup.",
            rarity = SkateRarity.SPEED,
            unlockLevel = 1
        ),
        ShopItem(
            "skate_ice", "Ice Glide", 500, ShopItemType.SKATE,
            "skate2.png",
            particleName = "particle_ice.png",
            description = "Smooth and cold.",
            rarity = SkateRarity.SPEED,
            unlockLevel = 2
        ),
        ShopItem(
            "skate_sunset_rush", "Sunset Rush", 1000, ShopItemType.SKATE,
            "skate_sunset_rush.webp",
            particleName = "particle_sunset_rush.png",
            description = "Bright colors and racing energy.",
            rarity = SkateRarity.SPEED,
            unlockLevel = 3
        ),
        ShopItem(
            "skate_pixel_pop", "Pixel Pop", 1500, ShopItemType.SKATE,
            "skate_pixel_pop.webp",
            particleName = "particle_pixel_pop.png",
            description = "An arcade-inspired design.",
            rarity = SkateRarity.SPEED,
            unlockLevel = 3
        ),
        ShopItem(
            "skate_night_shift", "Night Shift", 1800, ShopItemType.SKATE,
            "skate_night_shift.webp",
            particleName = "particle_night_shift.png",
            description = "A stealthy black-and-silver style.",
            rarity = SkateRarity.SPEED,
            unlockLevel = 4
        ),

        // PRO SERIES
        ShopItem(
            "skate_aero", "Aero Blue", 3000, ShopItemType.SKATE,
            "skate3.png",
            particleName = "particle_aero.png",
            description = "Lightweight racing setup.",
            rarity = SkateRarity.PRO,
            unlockLevel = 4
        ),
        ShopItem(
            "skate_nitro_edge", "Nitro Edge", 3100, ShopItemType.SKATE,
            "skate_nitro_edge.webp",
            particleName = "particle_nitro_edge.png",
            description = "Motorsport-inspired racing style.",
            rarity = SkateRarity.PRO,
            unlockLevel = 5
        ),
        ShopItem(
            "skate_sonic_wave", "Sonic Wave", 4500, ShopItemType.SKATE,
            "skate_sonic_wave.webp",
            particleName = "particle_sonic_wave.png",
            description = "A streamlined speed design.",
            rarity = SkateRarity.PRO,
            unlockLevel = 5
        ),
        ShopItem(
            "skate_gold_standard", "Gold Standard", 4600, ShopItemType.SKATE,
            "skate_gold_standard.webp",
            particleName = "particle_gold_standard.png",
            description = "Premium metallic detailing.",
            rarity = SkateRarity.PRO,
            unlockLevel = 6
        ),
        ShopItem(
            "skate_drift_king", "Drift King", 4200, ShopItemType.SKATE,
            "skate_drift_king.webp",
            particleName = "particle_drift_king.png",
            description = "Made for a drifting-inspired look.",
            rarity = SkateRarity.PRO,
            unlockLevel = 6
        ),
        ShopItem(
            "skate_cross_rider", "Cross Rider", 4200, ShopItemType.SKATE,
            "skate_cross_rider.webp",
            particleName = "particle_cross_rider.png",
            description = "A bold street-racing design.",
            rarity = SkateRarity.PRO,
            unlockLevel = 6
        ),

        // APEX SERIES
        ShopItem(
            "skate_volt", "Volt Runner", 5500, ShopItemType.SKATE,
            "skate5.png",
            particleName = "particle_volt.png",
            description = "Electric racing wheels.",
            rarity = SkateRarity.APEX,
            unlockLevel = 7
        ),
        ShopItem(
            "skate_street_tox", "Street Tox", 5300, ShopItemType.SKATE,
            "skate_street_tox.webp",
            particleName = "particle_street_tox.png",
            description = "An aggressive urban skate style.",
            rarity = SkateRarity.APEX,
            unlockLevel = 8
        ),
        ShopItem(
            "skate_inferno", "Inferno", 5800, ShopItemType.SKATE,
            "skate4.png",
            particleName = "particle_inferno.png",
            description = "Built for aggressive runs.",
            rarity = SkateRarity.APEX,
            unlockLevel = 7
        ),
        ShopItem(
            "skate_thunderbolt", "Thunderbolt", 5950, ShopItemType.SKATE,
            "skate_thunderbolt.webp",
            particleName = "particle_thunderbolt.png",
            description = "An electric lightning design.",
            rarity = SkateRarity.APEX,
            unlockLevel = 8
        ),
        ShopItem(
            "skate_titanium_x", "Titanium X", 7500, ShopItemType.SKATE,
            "skate_titanium.webp",
            particleName = "particle_titanium_x.png",
            description = "A high-tech metallic finish.",
            rarity = SkateRarity.APEX,
            unlockLevel = 8
        ),
        ShopItem(
            "skate_neon_phantom", "Neon Phantom", 8500, ShopItemType.SKATE,
            "skate_phantom_neon.webp",
            particleName = "particle_neon_phantom.png",
            description = "A mysterious neon racing style.",
            rarity = SkateRarity.APEX,
            unlockLevel = 9
        ),

        // MYTHIC SERIES
        ShopItem(
            "skate_skull_ride", "Skull Ride", 10000, ShopItemType.SKATE,
            "skate_skull_ride.webp",
            particleName = "particle_skull_ride.png",
            description = "A dark design built to stand out.",
            rarity = SkateRarity.MYTHIC,
            unlockLevel = 9
        ),
        ShopItem(
            "skate_cosmic_drift", "Cosmic Drift", 13000, ShopItemType.SKATE,
            "skate_cosmic_drift.webp",
            particleName = "particle_cosmic_drift.png",
            description = "A galaxy-inspired legendary design.",
            rarity = SkateRarity.MYTHIC,
            unlockLevel = 10
        ),
        ShopItem(
            "skate_solar_flare", "Solar Flare", 18500, ShopItemType.SKATE,
            "skate_solar_flare.webp",
            particleName = "particle_solar_flare.png",
            description = "A radiant celestial design.",
            rarity = SkateRarity.MYTHIC,
            unlockLevel = 10
        ),
        ShopItem(
            "skate_void_reaper", "Void Reaper", 17500, ShopItemType.SKATE,
            "skate_void_reaper.webp",
            particleName = "particle_void_reaper.png",
            description = "A dark, crimson energy style.",
            rarity = SkateRarity.MYTHIC,
            unlockLevel = 10
        ),
        ShopItem(
            "skate_infinity", "Infinity", 25000, ShopItemType.SKATE,
            "skate_infinity.webp",
            particleName = "particle_infinity.png",
            description = "A holographic rainbow finish.",
            rarity = SkateRarity.MYTHIC,
            unlockLevel = 10
        ),
        ShopItem(
            "skate_mystic_redline",
            "MYSTIC REDLINE",
            0,
            ShopItemType.SKATE,
            "skate_redline_mythic.webp",
            particleName = "particle_mystic_redline.png",
            description = "A Rush Cube-exclusive Mythic skate. Crimson energy. Carbon-black armor. Beyond the limits.",
            rarity = SkateRarity.MYTHIC,
            unlockLevel = 1,
            rushCubeExclusive = true
        ),

        // CHARACTERS
        ShopItem("char_basic", "Basic Character", 0, ShopItemType.CHARACTER),
        ShopItem("char_skin_2", "Character Skin 2", 50, ShopItemType.CHARACTER)
    )

    fun skate(id: String): ShopItem? =
        items.firstOrNull { it.id == id && it.type == ShopItemType.SKATE }

    fun item(id: String): ShopItem? =
        items.firstOrNull { it.id == id }

    fun skatesByRarity(rarity: SkateRarity): List<ShopItem> =
        items.filter { it.type == ShopItemType.SKATE && it.rarity == rarity }

    fun allSkates(): List<ShopItem> =
        items.filter { it.type == ShopItemType.SKATE }
}

class InventoryData(private val prefs: GamePreferences) {

    fun owns(id: String): Boolean {
        if (id in DEFAULT_OWNED) return true
        if (ShopCatalog.item(id) == null) return false
        return id in prefs.getStringSet(KEY_OWNED)
    }

    fun unlock(id: String) {
        require(ShopCatalog.item(id) != null) {
            "Unknown shop item ID: $id"
        }

        if (owns(id)) return

        prefs.putStringSet(
            KEY_OWNED,
            prefs.getStringSet(KEY_OWNED) + id
        )
    }

    fun ownedItems(): Set<String> =
        DEFAULT_OWNED + prefs.getStringSet(KEY_OWNED)

    /** Existing owners keep their items; new purchases must meet the level gate. */
    fun isLevelUnlocked(id: String, playerLevel: Int): Boolean {
        if (owns(id)) return true

        val item = ShopCatalog.item(id) ?: return false
        return playerLevel >= item.unlockLevel
    }

    private companion object {
        const val KEY_OWNED = "inventory_owned"
        val DEFAULT_OWNED = setOf("skate_basic", "char_basic")
    }
}

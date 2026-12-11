package com.example.wordmind.keyboard

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.wordmind.ime.KeyboardThemePalette
import java.util.Locale

enum class EmojiCategory(val label: String, val icon: String) {
    RECENT("Recent", "🕒"),
    SMILEYS("Smileys", "😀"),
    GESTURES("Gestures", "👋"),
    HEARTS("Hearts", "❤️"),
    NATURE("Nature", "🌿"),
    FOOD("Food", "🍕"),
    TRAVEL("Travel", "🚀"),
    OBJECTS("Objects", "💡")
}

data class EmojiItem(
    val glyph: String,
    val keywords: String,
    val category: EmojiCategory
)

/**
 * Complete offline Emoji keyboard with category tabs, persistent recently-used emojis,
 * inline live emoji search (without stealing host app focus), and one-tap insertion.
 */
class EmojiKeyboard(
    context: Context,
    private val layoutManager: KeyboardLayoutManager,
    private val listener: KeyboardActionListener
) : LinearLayout(context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_EMOJI, Context.MODE_PRIVATE)

    private var selectedCategory: EmojiCategory = EmojiCategory.SMILEYS
    private var isSearchActive: Boolean = false
    private var searchQuery: String = ""
    private var currentPalette: KeyboardThemePalette = KeyboardThemePalette.dark()
    private var currentHeightScale: Float = 1.0f

    init {
        orientation = VERTICAL
        if (loadRecentEmojis().isNotEmpty()) {
            selectedCategory = EmojiCategory.RECENT
        }
    }

    fun render(palette: KeyboardThemePalette, heightScale: Float) {
        currentPalette = palette
        currentHeightScale = heightScale
        rebuild()
    }

    fun setSearchQuery(query: String) {
        searchQuery = query.lowercase(Locale.US)
        isSearchActive = true
        rebuild()
    }

    fun recordEmojiUsed(glyph: String) {
        val current = loadRecentEmojis().toMutableList()
        current.remove(glyph)
        current.add(0, glyph)
        val trimmed = current.take(24)
        prefs.edit().putString(KEY_RECENT, trimmed.joinToString("\u0001")).apply()
    }

    fun loadRecentEmojis(): List<String> {
        val raw = prefs.getString(KEY_RECENT, "").orEmpty()
        if (raw.isEmpty()) return emptyList()
        return raw.split("\u0001").filter { it.isNotBlank() }
    }

    fun filterEmojis(query: String): List<EmojiItem> {
        val q = query.trim().lowercase(Locale.US)
        if (q.isEmpty()) return CATALOG
        return CATALOG.filter { it.keywords.contains(q) || it.glyph == q }
    }

    private fun rebuild() {
        removeAllViews()
        val palette = currentPalette
        val dp4 = KeyboardViewStyler.dp(context, 4f)
        val dp8 = KeyboardViewStyler.dp(context, 8f)
        val totalHeightPx = (layoutManager.computeKeyHeightPx(context, currentHeightScale) * 4.4f).toInt()

        // Top search bar
        val searchRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp4, 0, dp4, dp4)
        }

        val searchBox = TextView(context).apply {
            text = when {
                isSearchActive && searchQuery.isEmpty() -> "Type to search emojis… (tap to close)"
                isSearchActive -> "Search: $searchQuery"
                else -> "🔍  Search emojis…"
            }
            tag = "wm_emoji_search_bar"
            contentDescription = "Search emojis"
            setTextColor(if (isSearchActive) palette.accentText else palette.keySecondaryText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = KeyboardViewStyler.dp(context, 40f)
            setPadding(dp8, dp4, dp8, dp4)
            background = KeyboardViewStyler.keyBackground(
                context,
                palette,
                if (isSearchActive) palette.accentFill else palette.keyAltFill,
                if (isSearchActive) palette.accent else palette.keyBorder,
                radiusDp = 12f
            )
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                isSearchActive = !isSearchActive
                if (!isSearchActive) searchQuery = ""
                rebuild()
            }
        }
        searchRow.addView(searchBox)

        if (isSearchActive && searchQuery.isNotEmpty()) {
            val clearBtn = TextView(context).apply {
                text = "Clear"
                tag = "wm_emoji_search_clear"
                contentDescription = "Clear emoji search"
                setTextColor(palette.accent)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                gravity = Gravity.CENTER
                minimumHeight = KeyboardViewStyler.dp(context, 40f)
                setPadding(dp8, dp4, dp8, dp4)
                setOnClickListener {
                    searchQuery = ""
                    rebuild()
                }
            }
            searchRow.addView(clearBtn)
        }
        addView(searchRow)

        val emojisToShow: List<String> = if (isSearchActive) {
            filterEmojis(searchQuery).map { it.glyph }
        } else if (selectedCategory == EmojiCategory.RECENT) {
            val recents = loadRecentEmojis()
            if (recents.isEmpty()) CATALOG.filter { it.category == EmojiCategory.SMILEYS }.map { it.glyph }
            else recents
        } else {
            CATALOG.filter { it.category == selectedCategory }.map { it.glyph }
        }

        if (isSearchActive) {
            // Horizontal strip of matched emojis + compact inline QWERTY for searching
            val resultStrip = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KeyboardViewStyler.dp(context, 54f))
            }
            val resultRow = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            if (emojisToShow.isEmpty()) {
                resultRow.addView(
                    TextView(context).apply {
                        text = "No matching emojis"
                        setTextColor(palette.keySecondaryText)
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        setPadding(dp8, dp4, dp8, dp4)
                    }
                )
            } else {
                emojisToShow.take(40).forEachIndexed { idx, glyph ->
                    resultRow.addView(buildEmojiCell(glyph, palette, idx, stripMode = true))
                }
            }
            resultStrip.addView(resultRow)
            addView(resultStrip)
            addView(buildInlineSearchMiniQwerty(palette))
        } else {
            // Scrollable emoji grid
            val scroll = ScrollView(context).apply {
                layoutParams = LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    (totalHeightPx - KeyboardViewStyler.dp(context, 92f)).coerceAtLeast(KeyboardViewStyler.dp(context, 130f))
                )
            }
            val grid = GridLayout(context).apply {
                columnCount = 7
                useDefaultMargins = false
                setPadding(dp4, dp4, dp4, dp4)
            }
            emojisToShow.forEachIndexed { idx, glyph ->
                grid.addView(
                    buildEmojiCell(glyph, palette, idx, stripMode = false).apply {
                        layoutParams = GridLayout.LayoutParams().apply {
                            width = 0
                            height = KeyboardViewStyler.dp(context, 46f)
                            columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                        }
                    }
                )
            }
            scroll.addView(grid)
            addView(scroll)

            // Bottom category bar + ABC + Backspace
            val bottomBar = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp4, dp4, dp4, 0)
            }

            bottomBar.addView(
                buildNavButton("ABC", palette, "wm_emoji_abc", "Letters", 1.3f) {
                    listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                    listener.onSwitchMode(KeyboardMode.ALPHABET)
                }
            )

            EmojiCategory.entries.forEach { cat ->
                val active = cat == selectedCategory
                bottomBar.addView(
                    buildCategoryTab(cat, active, palette)
                )
            }

            bottomBar.addView(
                buildNavButton("⌫", palette, "wm_emoji_backspace", "Backspace", 1.2f) {
                    listener.onKeyFeedback(KeyFeedbackType.DELETE)
                    listener.onBackspace()
                }
            )
            addView(bottomBar)
        }
    }

    private fun buildEmojiCell(
        glyph: String,
        palette: KeyboardThemePalette,
        index: Int,
        stripMode: Boolean
    ): TextView {
        return TextView(context).apply {
            text = glyph
            tag = "wm_emoji_item_$index"
            contentDescription = "Emoji $glyph"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            gravity = Gravity.CENTER
            minimumHeight = KeyboardViewStyler.dp(context, 46f)
            if (stripMode) {
                val pad = KeyboardViewStyler.dp(context, 10f)
                setPadding(pad, 0, pad, 0)
            }
            background = KeyboardViewStyler.keyBackground(
                context,
                palette,
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
                radiusDp = 8f
            )
            setOnClickListener {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                recordEmojiUsed(glyph)
                listener.onEmojiSelected(glyph)
            }
        }
    }

    private fun buildCategoryTab(
        cat: EmojiCategory,
        active: Boolean,
        palette: KeyboardThemePalette
    ): TextView {
        return TextView(context).apply {
            text = cat.icon
            tag = "wm_emoji_cat_${cat.name.lowercase(Locale.US)}"
            contentDescription = "${cat.label} emojis"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            gravity = Gravity.CENTER
            minimumHeight = KeyboardViewStyler.dp(context, 44f)
            background = if (active) {
                KeyboardViewStyler.keyBackground(context, palette, palette.accentFill, palette.accent)
            } else {
                KeyboardViewStyler.keyBackground(
                    context,
                    palette,
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT
                )
            }
            layoutParams = LayoutParams(0, KeyboardViewStyler.dp(context, 44f), 1f)
            setOnClickListener {
                listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                selectedCategory = cat
                rebuild()
            }
        }
    }

    private fun buildNavButton(
        label: String,
        palette: KeyboardThemePalette,
        tagName: String,
        desc: String,
        weight: Float,
        onTap: () -> Unit
    ): TextView {
        return TextView(context).apply {
            text = label
            tag = tagName
            contentDescription = desc
            setTextColor(palette.keyText)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            gravity = Gravity.CENTER
            minimumHeight = KeyboardViewStyler.dp(context, 44f)
            background = KeyboardViewStyler.keyBackground(context, palette, palette.keyAltFill)
            layoutParams = LayoutParams(0, KeyboardViewStyler.dp(context, 44f), weight).apply {
                val m = KeyboardViewStyler.dp(context, 2f)
                marginStart = m
                marginEnd = m
            }
            setOnClickListener { onTap() }
        }
    }

    private fun buildInlineSearchMiniQwerty(palette: KeyboardThemePalette): View {
        val container = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(0, KeyboardViewStyler.dp(context, 4f), 0, 0)
        }
        val keyH = KeyboardViewStyler.dp(context, 38f)
        val rows = listOf(
            listOf("q", "w", "e", "r", "t", "y", "u", "i", "o", "p"),
            listOf("a", "s", "d", "f", "g", "h", "j", "k", "l"),
            listOf("z", "x", "c", "v", "b", "n", "m", "⌫", "Done")
        )
        rows.forEachIndexed { rIdx, keys ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = KeyboardViewStyler.dp(context, 4f)
                }
            }
            if (rIdx == 1) {
                val inset = KeyboardViewStyler.dp(context, 12f)
                row.setPadding(inset, 0, inset, 0)
            }
            keys.forEach { k ->
                val isSpecial = k == "⌫" || k == "Done"
                val btn = TextView(context).apply {
                    text = k
                    tag = when (k) {
                        "⌫" -> "wm_emoji_search_del"
                        "Done" -> "wm_emoji_search_done"
                        else -> "wm_emoji_search_key_$k"
                    }
                    contentDescription = k
                    setTextColor(if (k == "Done") palette.accent else palette.keyText)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (k == "Done") 12f else 15f)
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    gravity = Gravity.CENTER
                    background = KeyboardViewStyler.keyBackground(
                        context,
                        palette,
                        if (isSpecial) palette.keyAltFill else palette.keyFill
                    )
                    layoutParams = LayoutParams(0, keyH, if (k == "Done") 1.4f else 1f).apply {
                        val m = KeyboardViewStyler.dp(context, 2f)
                        marginStart = m
                        marginEnd = m
                    }
                    setOnClickListener {
                        listener.onKeyFeedback(KeyFeedbackType.STANDARD)
                        when (k) {
                            "⌫" -> {
                                if (searchQuery.isNotEmpty()) {
                                    searchQuery = searchQuery.dropLast(1)
                                    rebuild()
                                }
                            }
                            "Done" -> {
                                isSearchActive = false
                                searchQuery = ""
                                rebuild()
                            }
                            else -> {
                                searchQuery += k
                                rebuild()
                            }
                        }
                    }
                }
                row.addView(btn)
            }
            container.addView(row)
        }
        return container
    }

    companion object {
        private const val PREFS_EMOJI = "wordmind_emojis"
        private const val KEY_RECENT = "recent_emojis"

        val CATALOG: List<EmojiItem> = listOf(
            // Smileys
            EmojiItem("😀", "smile happy grin face", EmojiCategory.SMILEYS),
            EmojiItem("😃", "smile happy big grin", EmojiCategory.SMILEYS),
            EmojiItem("😄", "laugh happy smile joy", EmojiCategory.SMILEYS),
            EmojiItem("😁", "grin beam happy", EmojiCategory.SMILEYS),
            EmojiItem("😂", "laugh cry lol funny tears joy", EmojiCategory.SMILEYS),
            EmojiItem("🤣", "rofl laugh funny lol floor", EmojiCategory.SMILEYS),
            EmojiItem("😊", "blush happy warm smile", EmojiCategory.SMILEYS),
            EmojiItem("😇", "angel innocent halo", EmojiCategory.SMILEYS),
            EmojiItem("🙂", "slight smile ok", EmojiCategory.SMILEYS),
            EmojiItem("😉", "wink flirt joke", EmojiCategory.SMILEYS),
            EmojiItem("😍", "love heart eyes crush", EmojiCategory.SMILEYS),
            EmojiItem("🥰", "love hearts adore cute", EmojiCategory.SMILEYS),
            EmojiItem("😘", "kiss love blow", EmojiCategory.SMILEYS),
            EmojiItem("😋", "yum delicious food", EmojiCategory.SMILEYS),
            EmojiItem("😎", "cool sunglasses chill", EmojiCategory.SMILEYS),
            EmojiItem("🤩", "star struck wow excited", EmojiCategory.SMILEYS),
            EmojiItem("🥳", "party celebrate birthday", EmojiCategory.SMILEYS),
            EmojiItem("🤔", "think hmm wonder curious", EmojiCategory.SMILEYS),
            EmojiItem("🤨", "skeptic eyebrow doubt", EmojiCategory.SMILEYS),
            EmojiItem("😐", "neutral poker face", EmojiCategory.SMILEYS),
            EmojiItem("😑", "expressionless done", EmojiCategory.SMILEYS),
            EmojiItem("🙄", "eyeroll annoyed", EmojiCategory.SMILEYS),
            EmojiItem("😏", "smirk sly", EmojiCategory.SMILEYS),
            EmojiItem("😴", "sleep tired zzz nap", EmojiCategory.SMILEYS),
            EmojiItem("😌", "relieved calm peace", EmojiCategory.SMILEYS),
            EmojiItem("😔", "sad pensive down", EmojiCategory.SMILEYS),
            EmojiItem("😢", "sad cry tear", EmojiCategory.SMILEYS),
            EmojiItem("😭", "cry sob sad upset", EmojiCategory.SMILEYS),
            EmojiItem("😤", "angry huff mad", EmojiCategory.SMILEYS),
            EmojiItem("😡", "angry furious rage mad", EmojiCategory.SMILEYS),
            EmojiItem("🤯", "mind blown shocked wow", EmojiCategory.SMILEYS),
            EmojiItem("😱", "scream shock scared omg", EmojiCategory.SMILEYS),
            EmojiItem("🥺", "plead puppy eyes please", EmojiCategory.SMILEYS),
            EmojiItem("😬", "grimace awkward oops", EmojiCategory.SMILEYS),
            EmojiItem("🫡", "salute respect yes sir", EmojiCategory.SMILEYS),

            // Gestures
            EmojiItem("👋", "wave hello hi bye", EmojiCategory.GESTURES),
            EmojiItem("🤚", "hand stop raised", EmojiCategory.GESTURES),
            EmojiItem("✋", "high five stop hand", EmojiCategory.GESTURES),
            EmojiItem("👌", "ok perfect nice", EmojiCategory.GESTURES),
            EmojiItem("✌️", "peace victory two", EmojiCategory.GESTURES),
            EmojiItem("🤞", "fingers crossed luck hope", EmojiCategory.GESTURES),
            EmojiItem("🤟", "love you rock", EmojiCategory.GESTURES),
            EmojiItem("🤘", "rock metal horns", EmojiCategory.GESTURES),
            EmojiItem("🤙", "call me shaka chill", EmojiCategory.GESTURES),
            EmojiItem("👍", "thumbs up yes good like ok", EmojiCategory.GESTURES),
            EmojiItem("👎", "thumbs down no bad dislike", EmojiCategory.GESTURES),
            EmojiItem("👏", "clap applause congrats bravo", EmojiCategory.GESTURES),
            EmojiItem("🙌", "celebrate praise hands up", EmojiCategory.GESTURES),
            EmojiItem("🫶", "heart hands love", EmojiCategory.GESTURES),
            EmojiItem("🤝", "handshake deal agree", EmojiCategory.GESTURES),
            EmojiItem("🙏", "please pray thanks namaste", EmojiCategory.GESTURES),
            EmojiItem("💪", "muscle strong gym flex", EmojiCategory.GESTURES),
            EmojiItem("👉", "point right", EmojiCategory.GESTURES),
            EmojiItem("👈", "point left", EmojiCategory.GESTURES),
            EmojiItem("👆", "point up", EmojiCategory.GESTURES),
            EmojiItem("👇", "point down", EmojiCategory.GESTURES),

            // Hearts & Symbols
            EmojiItem("❤️", "red heart love", EmojiCategory.HEARTS),
            EmojiItem("🧡", "orange heart love", EmojiCategory.HEARTS),
            EmojiItem("💛", "yellow heart love", EmojiCategory.HEARTS),
            EmojiItem("💚", "green heart love", EmojiCategory.HEARTS),
            EmojiItem("💙", "blue heart love", EmojiCategory.HEARTS),
            EmojiItem("💜", "purple heart love", EmojiCategory.HEARTS),
            EmojiItem("🖤", "black heart dark", EmojiCategory.HEARTS),
            EmojiItem("🤍", "white heart pure", EmojiCategory.HEARTS),
            EmojiItem("💔", "broken heart sad", EmojiCategory.HEARTS),
            EmojiItem("❤️‍🔥", "heart fire passion", EmojiCategory.HEARTS),
            EmojiItem("💖", "sparkling heart love", EmojiCategory.HEARTS),
            EmojiItem("🔥", "fire lit hot awesome", EmojiCategory.HEARTS),
            EmojiItem("✨", "sparkles magic shine", EmojiCategory.HEARTS),
            EmojiItem("⭐", "star favorite", EmojiCategory.HEARTS),
            EmojiItem("🌟", "glowing star", EmojiCategory.HEARTS),
            EmojiItem("⚡", "lightning fast bolt energy", EmojiCategory.HEARTS),
            EmojiItem("💯", "100 percent perfect", EmojiCategory.HEARTS),
            EmojiItem("✅", "check done yes correct", EmojiCategory.HEARTS),
            EmojiItem("❌", "cross wrong no cancel", EmojiCategory.HEARTS),
            EmojiItem("⚠️", "warning alert caution", EmojiCategory.HEARTS),
            EmojiItem("🎉", "party confetti celebrate", EmojiCategory.HEARTS),
            EmojiItem("🏆", "trophy winner champion", EmojiCategory.HEARTS),

            // Nature
            EmojiItem("🐶", "dog puppy pet", EmojiCategory.NATURE),
            EmojiItem("🐱", "cat kitty pet", EmojiCategory.NATURE),
            EmojiItem("🦊", "fox animal", EmojiCategory.NATURE),
            EmojiItem("🐻", "bear animal", EmojiCategory.NATURE),
            EmojiItem("🐼", "panda bear", EmojiCategory.NATURE),
            EmojiItem("🦁", "lion king", EmojiCategory.NATURE),
            EmojiItem("🦋", "butterfly insect", EmojiCategory.NATURE),
            EmojiItem("🌸", "cherry blossom flower", EmojiCategory.NATURE),
            EmojiItem("🌹", "rose flower love", EmojiCategory.NATURE),
            EmojiItem("🌻", "sunflower flower", EmojiCategory.NATURE),
            EmojiItem("🌿", "leaf herb nature green", EmojiCategory.NATURE),
            EmojiItem("🌲", "tree pine forest", EmojiCategory.NATURE),
            EmojiItem("☀️", "sun sunny weather hot", EmojiCategory.NATURE),
            EmojiItem("🌙", "moon night sleep", EmojiCategory.NATURE),
            EmojiItem("🌈", "rainbow weather", EmojiCategory.NATURE),
            EmojiItem("☔", "rain umbrella weather", EmojiCategory.NATURE),
            EmojiItem("❄️", "snow cold winter", EmojiCategory.NATURE),
            EmojiItem("🌊", "wave ocean water sea", EmojiCategory.NATURE),

            // Food
            EmojiItem("🍎", "apple fruit red", EmojiCategory.FOOD),
            EmojiItem("🍌", "banana fruit", EmojiCategory.FOOD),
            EmojiItem("🍓", "strawberry berry fruit", EmojiCategory.FOOD),
            EmojiItem("🥑", "avocado green", EmojiCategory.FOOD),
            EmojiItem("🍕", "pizza slice food", EmojiCategory.FOOD),
            EmojiItem("🍔", "burger food lunch", EmojiCategory.FOOD),
            EmojiItem("🍟", "fries food", EmojiCategory.FOOD),
            EmojiItem("🌮", "taco food", EmojiCategory.FOOD),
            EmojiItem("🍜", "ramen noodles soup", EmojiCategory.FOOD),
            EmojiItem("🍣", "sushi food", EmojiCategory.FOOD),
            EmojiItem("🍩", "donut sweet dessert", EmojiCategory.FOOD),
            EmojiItem("🎂", "cake birthday party", EmojiCategory.FOOD),
            EmojiItem("☕", "coffee cafe morning tea", EmojiCategory.FOOD),
            EmojiItem("🍵", "tea matcha drink", EmojiCategory.FOOD),
            EmojiItem("🍺", "beer drink cheers", EmojiCategory.FOOD),

            // Travel & Activities
            EmojiItem("🚗", "car drive auto", EmojiCategory.TRAVEL),
            EmojiItem("🚕", "taxi cab", EmojiCategory.TRAVEL),
            EmojiItem("🚌", "bus transit", EmojiCategory.TRAVEL),
            EmojiItem("🚆", "train metro", EmojiCategory.TRAVEL),
            EmojiItem("✈️", "plane airplane flight travel", EmojiCategory.TRAVEL),
            EmojiItem("🚀", "rocket launch space fast", EmojiCategory.TRAVEL),
            EmojiItem("🚲", "bike bicycle", EmojiCategory.TRAVEL),
            EmojiItem("🏠", "house home", EmojiCategory.TRAVEL),
            EmojiItem("🏢", "office building work", EmojiCategory.TRAVEL),
            EmojiItem("🌍", "earth world globe", EmojiCategory.TRAVEL),
            EmojiItem("⚽", "soccer football sport", EmojiCategory.TRAVEL),
            EmojiItem("🏀", "basketball sport", EmojiCategory.TRAVEL),
            EmojiItem("🎮", "game gaming controller", EmojiCategory.TRAVEL),
            EmojiItem("🎧", "music headphones listen", EmojiCategory.TRAVEL),
            EmojiItem("🎸", "guitar music", EmojiCategory.TRAVEL),

            // Objects
            EmojiItem("📱", "phone mobile smartphone", EmojiCategory.OBJECTS),
            EmojiItem("💻", "laptop computer work", EmojiCategory.OBJECTS),
            EmojiItem("⌨️", "keyboard typing", EmojiCategory.OBJECTS),
            EmojiItem("📷", "camera photo picture", EmojiCategory.OBJECTS),
            EmojiItem("💡", "idea bulb light", EmojiCategory.OBJECTS),
            EmojiItem("🔋", "battery power", EmojiCategory.OBJECTS),
            EmojiItem("🔑", "key lock", EmojiCategory.OBJECTS),
            EmojiItem("🔒", "lock secure privacy", EmojiCategory.OBJECTS),
            EmojiItem("📝", "note memo write", EmojiCategory.OBJECTS),
            EmojiItem("📚", "books study read", EmojiCategory.OBJECTS),
            EmojiItem("⏰", "alarm clock time", EmojiCategory.OBJECTS),
            EmojiItem("📅", "calendar date schedule", EmojiCategory.OBJECTS),
            EmojiItem("💰", "money cash bag", EmojiCategory.OBJECTS),
            EmojiItem("🎁", "gift present box", EmojiCategory.OBJECTS),
            EmojiItem("🔔", "bell notification alert", EmojiCategory.OBJECTS)
        )
    }
}

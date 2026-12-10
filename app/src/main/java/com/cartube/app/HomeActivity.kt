package com.cartube.app

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * Home screen: header with the CarTube app icon and an update button,
 * followed by a grid of OTT services with brand-colored gradient badges.
 *
 * Performance notes:
 * - Tile views are recycled via convertView (no re-inflation per scroll).
 * - Badge drawables are cached per brand color (GradientDrawable creation
 *   on every getView() is a known jank source).
 * - Density scaling is computed once, not per-tile.
 */
class HomeActivity : AppCompatActivity() {

    private val tileBackground: GradientDrawable by lazy {
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(0xFF161616.toInt())
            setStroke(dp(1), 0xFF2A2A2A.toInt())
        }
    }

    private val badgeCache = HashMap<Int, GradientDrawable>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UpdateChecker.checkOnLaunch(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(20), dp(24), dp(20), dp(16))
        }

        // ---- Header row: app icon + title on the left, update button right ----
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(24))
        }

        header.addView(makeAppIcon(), LinearLayout.LayoutParams(dp(52), dp(52)))

        val titleBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }
        titleBlock.addView(TextView(this).apply {
            text = "CarTube"
            textSize = 26f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        })
        titleBlock.addView(TextView(this).apply {
            text = "Your OTT hub in the car"
            textSize = 13f
            setTextColor(0xFF9E9E9E.toInt())
        })
        header.addView(
            titleBlock,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .also { it.marginStart = dp(12) }
        )

        // Update button: circular refresh button in the top-right corner.
        val updateBtn = TextView(this).apply {
            text = "⟳"
            textSize = 20f
            setTextColor(0xFF4FC3F7.toInt())
            gravity = Gravity.CENTER
            background = circleBackground(0xFF1E1E1E.toInt())
            isClickable = true
            isFocusable = true
        }
        updateBtn.setOnClickListener { showUpdateCheckDialog() }
        header.addView(updateBtn, LinearLayout.LayoutParams(dp(40), dp(40)))

        root.addView(header)

        val gridView = GridView(this).apply {
            numColumns = 3
            horizontalSpacing = dp(14)
            verticalSpacing = dp(16)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        }
        gridView.adapter = ServiceAdapter()
        root.addView(
            gridView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        // Version footer.
        val versionFooter = TextView(this).apply {
            text = "v${appVersionName()}"
            textSize = 12f
            setTextColor(0xFF616161.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(versionFooter)

        setContentView(root)
    }

    private fun showUpdateCheckDialog() {
        Toast.makeText(this, "Checking for updates…", Toast.LENGTH_SHORT).show()
        UpdateChecker.checkManually(this) { result ->
            android.app.AlertDialog.Builder(this)
                .setTitle("Update check")
                .setMessage(result)
                .setPositiveButton("OK", null)
                .show()
        }
    }

    private fun appVersionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
        "?"
    }

    // ---------- app icon (drawn, no image assets needed) ----------
    private fun makeAppIcon(): View {
        val frame = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
                setColor(0xFFCC0000.toInt())
            }
        }
        val triangle = View(this).apply {
            background = playTriangleDrawable()
        }
        frame.addView(
            triangle,
            FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER)
        )
        return frame
    }

    /** Simple white play-triangle drawable. */
    private fun playTriangleDrawable(): android.graphics.drawable.Drawable {
        val w = dp(12).toFloat()
        val h = dp(14).toFloat()
        val path = android.graphics.Path().apply {
            moveTo(0f, 0f)
            lineTo(0f, h)
            lineTo(w, h / 2f)
            close()
        }
        return android.graphics.drawable.ShapeDrawable(
            android.graphics.drawable.shapes.PathShape(path, 1f, 1f)
        ).apply { paint.color = Color.WHITE }
    }

    private inner class ServiceAdapter : BaseAdapter() {
        override fun getCount(): Int = OttCatalog.services.size
        override fun getItem(position: Int): Any = OttCatalog.services[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val service = OttCatalog.services[position]
            val tile = convertView as? LinearLayout ?: createTile()
            val badge = tile.getChildAt(0) as FrameLayout
            val label = tile.getChildAt(1) as TextView

            badge.background = badgeDrawableFor(parseColor(service.colorHex))
            (badge.getChildAt(0) as TextView).text = service.name.first().toString()
            label.text = service.name
            tile.tag = service
            return tile
        }
    }

    private fun parseColor(hex: String): Int = try {
        Color.parseColor(hex)
    } catch (_: Exception) {
        0xFF1E1E1E.toInt()
    }

    private fun createTile(): LinearLayout {
        val tile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(18), dp(10), dp(18))
            background = tileBackground
            isClickable = true
            isFocusable = true
        }

        val badgeText = TextView(this).apply {
            textSize = 24f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val badge = FrameLayout(this).apply {
            addView(
                badgeText,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        tile.addView(badge, LinearLayout.LayoutParams(dp(64), dp(56)))

        val label = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFFE0E0E0.toInt())
            gravity = Gravity.CENTER
            maxLines = 1
        }
        tile.addView(
            label,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = dp(10) }
        )

        tile.setOnClickListener { view ->
            val service = view.tag as OttService
            PlayerActivity.start(this, service.url)
        }
        return tile
    }

    /** Cached gradient badge drawable per brand color. */
    private fun badgeDrawableFor(color: Int): android.graphics.drawable.Drawable {
        return badgeCache.getOrPut(color) {
            GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(lighten(color, 0.25f), color)
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(14).toFloat()
            }
        }
    }

    private fun circleBackground(color: Int): android.graphics.drawable.Drawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private fun lighten(color: Int, fraction: Float): Int {
        val r = Color.red(color)
        val g = Color.green(color)
        val b = Color.blue(color)
        return Color.rgb(
            (r + (255 - r) * fraction).toInt().coerceAtMost(255),
            (g + (255 - g) * fraction).toInt().coerceAtMost(255),
            (b + (255 - b) * fraction).toInt().coerceAtMost(255)
        )
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

package com.cartube.app

import android.content.Intent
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
import androidx.appcompat.app.AppCompatActivity

/**
 * Home screen: a grid of supported OTT services. Each tile shows an
 * app-icon-style badge in the service's brand color with its initial
 * (YouTube gets its classic play-button look). Tapping a tile opens the
 * full-screen WebView player (PlayerActivity) with that service's URL.
 */
class HomeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UpdateChecker.checkOnLaunch(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(dp(24), dp(32), dp(24), dp(24))
        }

        val title = TextView(this).apply {
            text = "CarTube"
            textSize = 32f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(title)

        val subtitle = TextView(this).apply {
            text = "Pick a streaming service"
            textSize = 15f
            setTextColor(0xFF9E9E9E.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(20))
        }
        root.addView(subtitle)

        // Manual update check + visible version for diagnostics.
        val checkUpdates = TextView(this).apply {
            text = "Check for updates"
            textSize = 13f
            setTextColor(0xFF4FC3F7.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(4))
            isClickable = true
            isFocusable = true
        }
        checkUpdates.setOnClickListener {
            android.widget.Toast.makeText(
                this, "Checking for updates…", android.widget.Toast.LENGTH_SHORT
            ).show()
            UpdateChecker.checkManually(this) { result ->
                android.app.AlertDialog.Builder(this)
                    .setTitle("Update check")
                    .setMessage(result)
                    .setPositiveButton("OK", null)
                    .show()
            }
        }
        root.addView(
            checkUpdates,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val gridView = GridView(this).apply {
            numColumns = 3
            horizontalSpacing = dp(14)
            verticalSpacing = dp(14)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
        }
        gridView.adapter = ServiceAdapter()
        root.addView(
            gridView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        setContentView(root)
    }

    private inner class ServiceAdapter : BaseAdapter() {
        override fun getCount(): Int = OttCatalog.services.size
        override fun getItem(position: Int): Any = OttCatalog.services[position]
        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val service = OttCatalog.services[position]
            val tile = convertView as? LinearLayout ?: createTile()
            val badge = tile.getChildAt(0) as FrameLayout
            val badgeText = badge.getChildAt(0) as TextView
            val label = tile.getChildAt(1) as TextView

            // Badge: brand-colored rounded square with the service initial.
            badge.background = badgeBackground(parseColor(service.colorHex))
            badgeText.text = service.name.first().toString()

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
            setPadding(dp(8), dp(16), dp(8), dp(16))
            background = backgroundOf(0xFF1E1E1E.toInt())
            isClickable = true
            isFocusable = true
        }

        // App-icon-style badge: rounded square in the brand color with initial.
        val badgeText = TextView(this).apply {
            textSize = 26f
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
        tile.addView(
            badge,
            LinearLayout.LayoutParams(dp(64), dp(56))
        )

        val label = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 1
        }
        tile.addView(
            label,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).also { it.topMargin = dp(8) }
        )

        tile.setOnClickListener { view ->
            val service = view.tag as OttService
            PlayerActivity.start(this, service.url)
        }
        return tile
    }

    private fun badgeBackground(color: Int): android.graphics.drawable.Drawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(12).toFloat()
            setColor(color)
        }
    }

    private fun backgroundOf(color: Int): android.graphics.drawable.Drawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(14).toFloat()
            setColor(color)
            setStroke(dp(1), 0xFF333333.toInt())
        }
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}

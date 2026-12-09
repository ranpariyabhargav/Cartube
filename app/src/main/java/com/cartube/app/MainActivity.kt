package com.cartube.app

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

/**
 * Simple launcher activity so the app can also be opened directly from the
 * phone (useful for testing before connecting to the car).
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PlayerActivity.start(this, "https://www.youtube.com/tv")
        finish()
    }
}

package com.stanley.testapp

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.animation.DecelerateInterpolator
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.firebase.auth.FirebaseAuth

class SplashActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private val goNext = Runnable {
        val user = FirebaseAuth.getInstance().currentUser
        val next =
            if (user != null) MainActivity::class.java else LoginActivity::class.java
        startActivity(Intent(this, next))
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener { it.remove() }
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val insetsController = WindowInsetsControllerCompat(window, window.decorView)
        insetsController.hide(WindowInsetsCompat.Type.statusBars())
        insetsController.hide(WindowInsetsCompat.Type.navigationBars())
        insetsController.isAppearanceLightStatusBars = false
        insetsController.isAppearanceLightNavigationBars = false
        insetsController.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        setContentView(R.layout.activity_splash)
        showSplashContent()
        handler.postDelayed(goNext, 1700L)
    }

    /**
     * First paint matches the system splash (no fade-from-zero, which reads as a second screen).
     */
    private fun showSplashContent() {
        val card = findViewById<MaterialCardView>(R.id.splash_logo_card)
        val wordmark = findViewById<TextView>(R.id.splash_brand_wordmark)
        val tagline = findViewById<TextView>(R.id.splash_tagline)
        val progress = findViewById<LinearProgressIndicator>(R.id.splash_progress)

        card.alpha = 1f
        card.scaleX = 1f
        card.scaleY = 1f
        card.translationY = 0f
        wordmark.alpha = 1f
        wordmark.translationY = 0f
        tagline.alpha = 1f
        tagline.translationY = 0f
        progress.alpha = 0.35f
        progress.animate()
            .alpha(1f)
            .setDuration(380L)
            .setInterpolator(DecelerateInterpolator(1.2f))
            .start()
    }

    override fun onDestroy() {
        handler.removeCallbacks(goNext)
        super.onDestroy()
    }
}

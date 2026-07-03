package com.fieldforce.vigilantforce

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.fieldforce.vigilantforce.databinding.ActivitySplashBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@SuppressLint("CustomSplashScreen")
class SplashActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySplashBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySplashBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Force Main Thread Execution Scope for animations and routing
        lifecycleScope.launch(Dispatchers.Main) {
            // Animate Logo and Text
            binding.imgLogo.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(1500)
                .start()

            binding.textAppName.animate()
                .alpha(1f)
                .setDuration(1500)
                .start()

            // Artificial delay to allow animation to complete
            delay(1600)

            // Verify activity state before executing transition
            if (!isFinishing && !isDestroyed) {
                navigateToNext()
            }
        }
    }

    private fun navigateToNext() {
        val intent = Intent(this@SplashActivity, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}

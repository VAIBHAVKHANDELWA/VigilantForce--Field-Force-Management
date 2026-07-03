package com.fieldforce.vigilantforce

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.fieldforce.vigilantforce.databinding.ActivityMainBinding
import com.fieldforce.vigilantforce.ui.admin.AdminDashboardFragment
import com.fieldforce.vigilantforce.ui.admin.AdminReportsFragment
import com.fieldforce.vigilantforce.ui.admin.AdminStoresFragment
import com.fieldforce.vigilantforce.ui.salesman.SalesmanDashboardFragment
import com.fieldforce.vigilantforce.ui.salesman.SalesmanCashFragment
import com.fieldforce.vigilantforce.ui.salesman.SalesmanProfileFragment
import com.fieldforce.vigilantforce.ui.salesman.AddMerchantActivity
import androidx.core.view.GravityCompat
import android.widget.TextView
import com.fieldforce.vigilantforce.ui.admin.AllocateStoresFragment
import com.fieldforce.vigilantforce.ui.admin.VerifyPaymentsFragment
import com.fieldforce.vigilantforce.ui.salesman.LogPaymentFragment
import com.fieldforce.vigilantforce.utils.UserSessionManager
import com.fieldforce.vigilantforce.sync.DataSyncWorker
import androidx.work.*
import com.google.android.material.snackbar.Snackbar
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var sessionManager: UserSessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // 1. GLOBAL SYSTEM STATUS BAR ENHANCEMENT
        // Explicitly force the app content to sit comfortably below the physical system notification bar.
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, true)

        sessionManager = UserSessionManager(this)

        // 1. Immediate Security Check
        if (!sessionManager.isLoggedIn()) {
            val intent = Intent(this, LoginActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)

        try {
            setupNavigation()
            setupDrawerNavigation()
            setupProfileAvatar()
            scheduleDataSync()
        } catch (e: Exception) {
            showError("System Error: ${e.message}")
        }
    }

    private fun setupDrawerNavigation() {
        val role = sessionManager.getUserRole()
        val menu = binding.navigationView.menu
        
        if (role == UserSessionManager.ROLE_SALESMAN) {
            menu.setGroupVisible(R.id.group_admin, false)
            menu.setGroupVisible(R.id.group_salesman, true)
            menu.findItem(R.id.menu_staff_management).isVisible = false
        } else {
            menu.setGroupVisible(R.id.group_admin, true)
            menu.setGroupVisible(R.id.group_salesman, false)
            menu.findItem(R.id.menu_staff_management).isVisible = true
        }

        binding.toolbar.setNavigationOnClickListener {
            binding.drawerLayout.openDrawer(GravityCompat.START)
        }

        val headerView = binding.navigationView.getHeaderView(0)
        val tvName = headerView.findViewById<TextView>(R.id.tvNavHeaderName)
        val tvEmail = headerView.findViewById<TextView>(R.id.tvNavHeaderEmail)
        
        tvName.text = sessionManager.getUserName() ?: "User"
        tvEmail.text = sessionManager.getPhoneNumber() ?: ""

        binding.navigationView.setNavigationItemSelectedListener { item ->
            when (item.itemId) {
                // Admin Actions
                R.id.nav_merchant_directory -> {
                    replaceFragment(AdminStoresFragment())
                }
                R.id.nav_onboard_merchant -> {
                    startActivity(Intent(this, AddMerchantActivity::class.java))
                }
                R.id.nav_manage_staff_drawer -> {
                    replaceFragment(com.fieldforce.vigilantforce.ui.admin.ManageStaffFragment())
                }
                
                // Salesman Actions
                R.id.nav_route_tasks -> {
                    replaceFragment(SalesmanDashboardFragment())
                }
                R.id.nav_cash_drawer -> {
                    replaceFragment(SalesmanCashFragment())
                }
                R.id.nav_performance_profile -> {
                    replaceFragment(SalesmanProfileFragment())
                }
            }
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            true
        }
    }

    private fun setupProfileAvatar() {
        val userName = sessionManager.getUserName() ?: sessionManager.getPhoneNumber() ?: "User"
        val initial = userName.take(1).uppercase()
        binding.tvProfileInitial.text = initial

        binding.layoutAvatarContainer.setOnClickListener { view ->
            showProfilePopup(view)
        }
    }

    private fun showProfilePopup(anchor: android.view.View) {
        val popup = androidx.appcompat.widget.PopupMenu(this, anchor)
        
        // 1. Add Informational Header (User Handle)
        val userName = sessionManager.getUserName() ?: sessionManager.getPhoneNumber() ?: "Active Session"
        popup.menu.add(android.view.Menu.NONE, 0, 0, userName).isEnabled = false
        
        // 2. Add Sign Out Action with Red Styling
        val signOutTitle = android.text.SpannableString("Sign Out of Device Session").apply {
            setSpan(
                android.text.style.ForegroundColorSpan(android.graphics.Color.RED),
                0, length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            setSpan(
                android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                0, length, android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        popup.menu.add(android.view.Menu.NONE, 1, 1, signOutTitle)
        
        // Custom styling for Sign Out (Material 3 standard uses plain text, but we can use Spannable if needed)
        // For simplicity and compatibility, we'll use the listener to handle the red theme if possible or just standard action.
        
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    performLogout()
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun performLogout() {
        // 1. Clear Local Session
        sessionManager.logout()

        // 2. Conditional Firebase Logout
        if (!AppConfig.MOCK_NETWORK_MODE) {
            try {
                com.google.firebase.auth.FirebaseAuth.getInstance().signOut()
            } catch (e: Exception) {
                // Ignore if Firebase not initialized
            }
        }

        // 3. Absolute Security Reset Navigation
        val intent = Intent(this, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun setupNavigation() {
        val role = sessionManager.getUserRole()

        // 2. Programmatic Runtime Menu Configuration
        when (role) {
            UserSessionManager.ROLE_ADMIN -> {
                binding.bottomNavigationView.inflateMenu(R.menu.bottom_nav_admin)
                // Set initial fragment
                replaceFragment(AdminDashboardFragment())
            }
            UserSessionManager.ROLE_SALESMAN -> {
                binding.bottomNavigationView.inflateMenu(R.menu.bottom_nav_salesman)
                // Set initial fragment
                replaceFragment(SalesmanDashboardFragment())
            }
            else -> {
                // Fallback or Logout
                sessionManager.logout()
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
                return
            }
        }

        // 3. Strict Selection Listener Switching Mechanism
        binding.bottomNavigationView.setOnItemSelectedListener { item ->
            val fragment: Fragment? = when (item.itemId) {
                // Admin Destinations
                R.id.nav_admin_dashboard -> AdminDashboardFragment()
                R.id.nav_allocate_stores -> AllocateStoresFragment()
                R.id.nav_payment_verify -> VerifyPaymentsFragment()
                R.id.nav_manage_staff -> com.fieldforce.vigilantforce.ui.admin.ManageStaffFragment()
                R.id.nav_admin_reports -> AdminReportsFragment()

                // Salesman Destinations
                R.id.nav_salesman_tasks -> SalesmanDashboardFragment()
                R.id.nav_log_payment -> LogPaymentFragment()
                R.id.nav_salesman_profile -> SalesmanProfileFragment()

                else -> null
            }

            fragment?.let {
                replaceFragment(it)
                true
            } ?: false
        }
    }

    /**
     * Smooth Fragment replacement with custom fade animations.
     */
    private fun replaceFragment(fragment: Fragment) {
        try {
            supportFragmentManager.beginTransaction()
                .setCustomAnimations(
                    android.R.anim.fade_in,
                    android.R.anim.fade_out
                )
                .replace(R.id.nav_host_fragment, fragment)
                .commit()
        } catch (e: Exception) {
            showError("Navigation Error: ${e.message}")
        }
    }

    private fun scheduleDataSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        val syncRequest = PeriodicWorkRequestBuilder<DataSyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(constraints)
            .addTag("VigilantForceSync")
            .build()

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "OfflineDataSync",
            ExistingPeriodicWorkPolicy.KEEP,
            syncRequest
        )
    }

    private fun showError(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
            .setAction("Dismiss") {}
            .show()
    }
}
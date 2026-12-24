package com.nizamsumara.qrnest

import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.nizamsumara.qrnest.features.generate.input.InputFormViewModel
import kotlinx.coroutines.CompletableDeferred

class MainActivity : AppCompatActivity() {
    private val launchWindowHandoff = CompletableDeferred<Unit>()
    private var systemSplashExiting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_QRNEST)
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashView ->
                systemSplashExiting = true
                splashView.animate()
                    .alpha(0f)
                    .setDuration(140L)
                    .withEndAction {
                        splashView.remove()
                        launchWindowHandoff.complete(Unit)
                    }
                    .start()
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || savedInstanceState != null) {
            launchWindowHandoff.complete(Unit)
        }
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        setUpBottomNavigation()
    }

    override fun onEnterAnimationComplete() {
        super.onEnterAnimationComplete()
        // Android only delivers a splash exit callback if it showed a splash window.
        if (!systemSplashExiting) launchWindowHandoff.complete(Unit)
    }

    internal suspend fun awaitLaunchWindowHandoff() {
        launchWindowHandoff.await()
    }

    private fun setUpBottomNavigation() {
        val navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHost.navController
        val barContainer = findViewById<ViewGroup>(R.id.bottom_navigation_container)
        val bottomBar = findViewById<BottomNavigationView>(R.id.bottom_navigation)
        bottomBar.isItemActiveIndicatorEnabled = false
        val root = findViewById<ViewGroup>(R.id.main)
        val defaultBackground = root.background
        val content = findViewById<View>(R.id.nav_host_fragment)
        val systemBarController = WindowCompat.getInsetsController(window, root)
        val defaultLightStatusBar = systemBarController.isAppearanceLightStatusBars
        val ivoryBackground = ContextCompat.getColor(this, R.color.brand_warm_ivory)
        val defaultLightNavigationBar = systemBarController.isAppearanceLightNavigationBars
        val navigationInsetBackground = ContextCompat.getColor(this, R.color.white).toDrawable()
        val ivoryContent = ivoryBackground.toDrawable()
        var navigationInsetBottom = 0

        // Paint the inset behind the system handle without moving the tappable bar into it.
        root.overlay.add(navigationInsetBackground)
        fun updateNavigationInsetBackground() {
            val bottom = if (barContainer.isVisible) navigationInsetBottom else 0
            val top = (root.height - bottom).coerceAtLeast(0)
            navigationInsetBackground.setBounds(0, top, root.width, root.height)
            root.invalidate()
        }
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            updateNavigationInsetBackground()
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val destination = navController.currentDestination?.id
            val bottom = if (destination == R.id.input_form_fragment || destination == R.id.design_studio_fragment ||
                destination == R.id.history_edit_form || destination == R.id.history_edit_studio
            ) {
                maxOf(systemBars.bottom, insets.getInsets(WindowInsetsCompat.Type.ime()).bottom)
            } else {
                systemBars.bottom
            }
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, bottom)
            navigationInsetBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            updateNavigationInsetBackground()
            insets
        }

        // The root already applies system bar insets to its entire content.
        ViewCompat.setOnApplyWindowInsetsListener(bottomBar) { _, insets -> insets }

        val generateTab = bottomBar.findViewById<View>(R.id.choose_qr_type_fragment)
        val selectionDot = findViewById<View>(R.id.bottom_navigation_selection)

        bottomBar.setOnItemSelectedListener { item ->
            openBottomDestination(navController, item.itemId)
            // Selection follows the destination, including after Back and card taps.
            false
        }
        bottomBar.setOnItemReselectedListener { item ->
            openBottomDestination(navController, item.itemId)
        }
        findViewById<View>(R.id.raised_scan_button).setOnClickListener {
            openBottomDestination(navController, R.id.scanner_fragment)
        }

        navController.addOnDestinationChangedListener { _, destination, _ ->
            val selectedItem = when (destination.id) {
                R.id.home_fragment,
                R.id.choose_qr_type_fragment,
                R.id.input_form_fragment,
                R.id.qr_preview_fragment -> R.id.choose_qr_type_fragment
                R.id.scanner_fragment -> R.id.scanner_fragment
                R.id.info_fragment -> R.id.info_fragment
                else -> null
            }
            val isGenerateDestination = selectedItem == R.id.choose_qr_type_fragment
            val usesIvoryBackground = selectedItem != null || destination.id == R.id.splash_fragment
            if (usesIvoryBackground) {
                root.setBackgroundColor(ivoryBackground)
            } else {
                root.background = defaultBackground
            }
            content.background = if (usesIvoryBackground) null else ivoryContent
            systemBarController.isAppearanceLightStatusBars =
                usesIvoryBackground || defaultLightStatusBar
            barContainer.isVisible = selectedItem != null
            ViewCompat.requestApplyInsets(root)
            systemBarController.isAppearanceLightNavigationBars =
                barContainer.isVisible || defaultLightNavigationBar
            updateNavigationInsetBackground()
            findViewById<View>(R.id.raised_scan_button).isSelected = selectedItem == R.id.scanner_fragment
            selectedItem?.let { tabId ->
                bottomBar.menu.findItem(tabId).isChecked = true

                barContainer.doOnPreDraw {
                    val tab = bottomBar.findViewById<View>(tabId) ?: return@doOnPreDraw
                    val tabBounds = Rect(0, 0, tab.width, tab.height)
                    barContainer.offsetDescendantRectToMyCoords(tab, tabBounds)
                    val dotCenter = selectionDot.left + selectionDot.width / 2f
                    selectionDot.translationX = tabBounds.exactCenterX() - dotCenter
                    selectionDot.isVisible = true
                }
            }

            // Generate is selected on these screens and must still be actionable.
            if (isGenerateDestination && destination.id != R.id.choose_qr_type_fragment) {
                ViewCompat.replaceAccessibilityAction(
                    generateTab,
                    ACTION_CLICK,
                    getString(R.string.choose_qr_type_title),
                ) { _, _ ->
                    openBottomDestination(navController, R.id.choose_qr_type_fragment)
                    true
                }
            } else {
                ViewCompat.removeAccessibilityAction(generateTab, ACTION_CLICK.id)
            }
        }
    }

    private fun openBottomDestination(navController: NavController, destinationId: Int) {
        val currentDestinationId = navController.currentDestination?.id
        if (currentDestinationId == destinationId) return

        val inFormOrPreview = currentDestinationId == R.id.input_form_fragment ||
            currentDestinationId == R.id.qr_preview_fragment
        if (currentDestinationId == R.id.choose_qr_type_fragment || inFormOrPreview) {
            val draftOwner = navController.getBackStackEntry(R.id.choose_qr_type_fragment)
            ViewModelProvider(draftOwner).get(InputFormViewModel::class.java).clear()
        }

        navController.navigate(destinationId, null, navOptions {
            launchSingleTop = true
            if (destinationId != R.id.scanner_fragment) {
                popUpTo(R.id.home_fragment)
            } else if (inFormOrPreview) {
                popUpTo(R.id.choose_qr_type_fragment)
            }
        })
    }
}

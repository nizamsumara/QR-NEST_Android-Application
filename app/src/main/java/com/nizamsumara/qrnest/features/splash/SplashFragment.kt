package com.nizamsumara.qrnest.features.splash

import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.core.view.doOnPreDraw
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.fragment.findNavController
import com.nizamsumara.qrnest.MainActivity
import com.nizamsumara.qrnest.R
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

class SplashFragment : Fragment(R.layout.fragment_splash) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val nav = findNavController()
        val entry = nav.currentBackStackEntry?.takeIf { it.destination.id == R.id.splash_fragment } ?: return
        val owner = viewLifecycleOwner
        val activity = requireActivity() as MainActivity

        owner.lifecycleScope.launch {
            activity.awaitLaunchWindowHandoff()

            val brandedFrame = CompletableDeferred<Unit>()
            view.doOnPreDraw {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && view.isHardwareAccelerated) {
                    view.viewTreeObserver.registerFrameCommitCallback { brandedFrame.complete(Unit) }
                } else {
                    view.postOnAnimation { brandedFrame.complete(Unit) }
                }
            }
            view.invalidate()
            brandedFrame.await()

            owner.lifecycle.withResumed {
                nav.finishSplash(entry)
            }
        }
    }
}

internal fun NavController.finishSplash(entry: NavBackStackEntry) {
    // Frame completion can arrive after navigation has already advanced the graph.
    if (currentBackStackEntry === entry && entry.destination.id == R.id.splash_fragment) {
        navigate(R.id.action_splash_to_home)
    }
}

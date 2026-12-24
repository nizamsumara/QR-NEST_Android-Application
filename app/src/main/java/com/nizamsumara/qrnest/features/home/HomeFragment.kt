package com.nizamsumara.qrnest.features.home

import android.os.Bundle
import android.view.View
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.nizamsumara.qrnest.R

class HomeFragment : Fragment(R.layout.fragment_home) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        bindCard(view.findViewById(R.id.home_generate_card), R.id.choose_qr_type_fragment)
        bindCard(view.findViewById(R.id.home_scan_card), R.id.scanner_fragment)
    }

    private fun bindCard(card: View, destinationId: Int) {
        ViewCompat.setScreenReaderFocusable(card, true)
        card.setOnClickListener {
            val navController = findNavController()
            if (navController.currentDestination?.id == R.id.home_fragment) {
                navController.navigate(destinationId)
            }
        }
    }
}

package com.nizamsumara.qrnest.features.generate.choose

import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.data.models.QrType

class ChooseQrTypeFragment : Fragment(R.layout.fragment_choose_qr_type) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<View>(R.id.choose_qr_type_back).setOnClickListener {
            findNavController().popBackStack()
        }

        val grid = view.findViewById<LinearLayout>(R.id.qr_type_grid)
        val gap = resources.getDimensionPixelSize(R.dimen.qr_type_grid_gap)
        for ((rowIndex, types) in QrType.entries.chunked(3).withIndex()) {
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            grid.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
                topMargin = if (rowIndex == 0) 0 else gap
            })

            for ((columnIndex, type) in types.withIndex()) {
                val card = layoutInflater.inflate(R.layout.item_qr_type, row, false)
                row.addView(card, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                    marginStart = if (columnIndex == 0) 0 else gap
                })
                card.findViewById<ImageView>(R.id.qr_type_icon).setImageResource(type.iconRes)
                card.findViewById<TextView>(R.id.qr_type_label).setText(type.labelRes)
                ViewCompat.setScreenReaderFocusable(card, true)
                card.setOnClickListener {
                    val navController = findNavController()
                    if (navController.currentDestination?.id == R.id.choose_qr_type_fragment) {
                        val arguments = Bundle().apply {
                            putSerializable(QrType.NAV_ARGUMENT, type)
                        }
                        navController.navigate(R.id.action_choose_qr_type_to_input_form, arguments)
                    }
                }
            }
        }
    }
}

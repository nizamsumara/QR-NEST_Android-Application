package com.nizamsumara.qrnest.features.info

import android.content.pm.PackageManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.nizamsumara.qrnest.R

class InfoFragment : Fragment(R.layout.fragment_info) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        view.findViewById<View>(R.id.info_created_history).setOnClickListener {
            val nav = findNavController()
            if (nav.currentDestination?.id == R.id.info_fragment) {
                nav.navigate(R.id.action_info_to_history)
            }
        }
        view.findViewById<View>(R.id.info_developer_linkedin).setOnClickListener {
            openDeveloperAction(DeveloperProfileIntents.linkedIn())
        }
        view.findViewById<View>(R.id.info_developer_github).setOnClickListener {
            openDeveloperAction(DeveloperProfileIntents.github())
        }
        view.findViewById<View>(R.id.info_developer_email).setOnClickListener {
            openDeveloperAction(DeveloperProfileIntents.email())
        }
        val version = installedVersion()?.takeIf(String::isNotBlank)
        view.findViewById<TextView>(R.id.info_brand_version).text = versionLabel(version)
        val footerVersion = version?.let {
            if (it.matches(Regex("""\d+\.\d+"""))) "$it.0" else it
        }
        view.findViewById<TextView>(R.id.info_app_version).text = versionLabel(footerVersion)
    }

    private fun openDeveloperAction(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                requireContext(),
                R.string.info_external_app_unavailable,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun versionLabel(version: String?): String = if (version == null) {
        getString(R.string.info_version_unavailable)
    } else {
        getString(R.string.info_version, version)
    }

    @Suppress("DEPRECATION")
    private fun installedVersion(): String? {
        val context = requireContext()
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}

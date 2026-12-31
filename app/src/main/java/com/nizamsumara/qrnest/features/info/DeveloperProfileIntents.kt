package com.nizamsumara.qrnest.features.info

import android.content.Intent
import android.net.Uri

internal object DeveloperProfileIntents {
    fun linkedIn(): Intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://www.linkedin.com/in/nizam-sumara"),
    )

    fun github(): Intent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://github.com/nizamsumara"),
    )

    fun email(): Intent = Intent(
        Intent.ACTION_SENDTO,
        Uri.parse("mailto:sumaranizam0773@gmail.com"),
    )
}

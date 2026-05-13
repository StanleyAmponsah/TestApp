package com.stanley.testapp

import android.view.View
import android.view.ViewGroup
import androidx.annotation.IdRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

internal fun AppCompatActivity.applyAuthBrandWindowInsets(
    @IdRes brandHeaderId: Int = R.id.auth_brand_top_left,
    @IdRes scrollId: Int = R.id.auth_scroll_container,
) {
    val brandBase = resources.getDimensionPixelSize(R.dimen.auth_brand_top_left_margin_top)
    val clearBase = resources.getDimensionPixelSize(R.dimen.auth_content_clearance_below_brand)
    val brand = findViewById<View>(brandHeaderId)
    val scroll = findViewById<View>(scrollId)
    ViewCompat.setOnApplyWindowInsetsListener(brand) { v, insets ->
        val top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
        val lp = v.layoutParams as ViewGroup.MarginLayoutParams
        lp.topMargin = brandBase + top
        v.layoutParams = lp
        scroll.setPadding(
            scroll.paddingLeft,
            clearBase + top,
            scroll.paddingRight,
            scroll.paddingBottom,
        )
        insets
    }
    ViewCompat.requestApplyInsets(brand)
}

package com.casa.alacomida

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Capturas del ícono y los widgets, como se verían en la pantalla de inicio. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xxhdpi")
class WidgetShotTest {
    @Test fun iconoYWidgets() {
        Lang.set(org.robolectric.RuntimeEnvironment.getApplication(), "es")
        val act = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        val d = act.resources.displayMetrics.density
        fun px(dp: Int) = (dp * d).toInt()
        val root = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#3A4A6B"))
            setPadding(px(24), px(24), px(24), px(24))
        }
        fun row(vararg v: Pair<View, Int>) = LinearLayout(act).apply {
            orientation = LinearLayout.HORIZONTAL
            v.forEach { (view, w) -> addView(view, LinearLayout.LayoutParams(px(w), px(72)).apply { marginEnd = px(20) }) }
            root.addView(this, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = px(24) })
        }
        val icon = ImageView(act).apply { setImageResource(R.mipmap.ic_launcher) }
        val icon2 = ImageView(act).apply { setImageResource(R.mipmap.ic_launcher); clipToOutline = true; outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, o: android.graphics.Outline) { o.setOval(0, 0, view.width, view.height) }
        } }
        row(icon to 72, icon2 to 72)
        val small = LayoutInflater.from(act).inflate(R.layout.widget_cook, FrameLayout(act), false)
        val duo = LayoutInflater.from(act).inflate(R.layout.widget_duo, FrameLayout(act), false)
        row(small to 72)
        row(duo to 160)
        act.setContentView(root)
        root.captureRoboImage("../screenshots/14-icono-y-widgets.png")
    }
}

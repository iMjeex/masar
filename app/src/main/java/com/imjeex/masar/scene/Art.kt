package com.imjeex.masar.scene

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import com.imjeex.masar.R

/** The paintings, opened once. */
class Art private constructor(ctx: Context) {
    private val res = ctx.resources
    private fun open(id: Int): Bitmap = BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })!!
    private fun flip(b: Bitmap): Bitmap = Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { setScale(-1f, 1f) }, true)

    val landDay = open(R.drawable.land_day); val landNight = open(R.drawable.land_night); val mask = open(R.drawable.land_mask)
    val landRain by lazy { open(R.drawable.land_rain) }
    val sun = open(R.drawable.sun); val moon = open(R.drawable.moon)
    val clouds = listOf(R.drawable.cloud_a, R.drawable.cloud_b, R.drawable.cloud_c).map(::open)
    val mists = listOf(R.drawable.mist_a, R.drawable.mist_b).map(::open)
    val plants: Map<Plant, Bitmap> = Plant.entries.associateWith { open(it.art) }
    /** Half as big as painted, so they stay smooth when drawn small. Facing right: wings up, half, level, down, gliding, standing, pecking, looking back. */
    val birds = listOf(R.drawable.bird_up, R.drawable.bird_mid, R.drawable.bird_level, R.drawable.bird_down, R.drawable.bird_glide, R.drawable.bird_stand, R.drawable.bird_peck, R.drawable.bird_back).map { id -> open(id).let { Bitmap.createScaledBitmap(it, it.width / 2, it.height / 2, true) } }
    val birdsLeft = birds.map(::flip)
    /** The cats and the doves, facing right, painted twice as big as they are drawn. */
    val cats = listOf(R.drawable.cat_mum_a, R.drawable.cat_mum_b, R.drawable.cat_ginger_a, R.drawable.cat_ginger_b, R.drawable.cat_grey_a, R.drawable.cat_grey_b, R.drawable.cat_white, R.drawable.cat_black, R.drawable.cat_tabby, R.drawable.cat_siamese).map(::open)
    val catsLeft = cats.map(::flip)
    /** Standing, pecking, stepping, wings up, level, down. */
    val doves = listOf(R.drawable.dove_stand, R.drawable.dove_peck, R.drawable.dove_walk, R.drawable.dove_up, R.drawable.dove_level, R.drawable.dove_down).map(::open)
    val dovesLeft = doves.map(::flip)
    val candle = open(R.drawable.candle); val flame = open(R.drawable.flame)
    /** The same, made small in halves: a large picture drawn small has rough edges. */
    val candleSmall = half(half(candle)); val flameSmall = half(flame)
    private fun half(b: Bitmap) = Bitmap.createScaledBitmap(b, b.width / 2, b.height / 2, true)
    /** A soft round spot, tinted where it is used: shadows on the ground, light around a flame. */
    val spot: Bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also { b ->
        Canvas(b).drawCircle(64f, 64f, 64f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(64f, 64f, 64f, intArrayOf(Color.WHITE, Color.argb(120, 255, 255, 255), Color.argb(36, 255, 255, 255), Color.TRANSPARENT), floatArrayOf(0f, .35f, .68f, 1f), Shader.TileMode.CLAMP)
        })
    }

    companion object {
        @Volatile private var one: Art? = null
        /** Slow the first time: call it away from the screen's thread. */
        fun get(ctx: Context): Art = one ?: synchronized(this) { one ?: Art(ctx.applicationContext).also { one = it } }
        val ready: Art? get() = one
    }
}

/** [give]: how readily the wind bends it. */
enum class Plant(val art: Int, val give: Float) {
    SLIM(R.drawable.plant_juniper_slim, .8f), ROUND(R.drawable.plant_juniper_round, .7f), SIDR(R.drawable.plant_sidr, .8f), SMALL(R.drawable.plant_juniper_small, .8f),
    GRASS(R.drawable.plant_grass_tall, 1.7f), WHEAT(R.drawable.plant_wheat, 1.8f), SHORT(R.drawable.plant_grass_short, 1.3f), FERN(R.drawable.plant_fern, 1.2f),
    PINK(R.drawable.plant_pink, 1.6f), PEACH(R.drawable.plant_peach, 1.6f), DAISY(R.drawable.plant_daisy, 1.6f), LAVENDER(R.drawable.plant_lavender, 1.6f),
}

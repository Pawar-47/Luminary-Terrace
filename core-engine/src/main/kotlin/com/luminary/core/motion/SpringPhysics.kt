package com.luminary.core.motion

import kotlin.math.PI
import kotlin.math.exp

/**
 * A critically damped spring with an exact closed-form step. It never overshoots
 * and is stable at any frame time, so tile detents and camera settles read cleanly
 * at 60 and 120 Hz.
 */
class SpringValue(
    value: Float = 0f,
    frequencyHz: Float = 7f,
    target: Float = value
) {
    var value: Float = value
        private set
    var target: Float = target
    var velocity: Float = 0f
        private set

    private val omega: Float = (2.0 * PI * frequencyHz.coerceAtLeast(0.1f)).toFloat()

    fun snapTo(newValue: Float) {
        value = newValue
        velocity = 0f
    }

    fun setTarget(newTarget: Float) {
        target = newTarget
    }

    fun update(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(0f, 0.05f)
        if (dt <= 0f) return
        val delta = value - target
        val decay = exp(-omega * dt)
        val updatedValue = target + (delta + (velocity + omega * delta) * dt) * decay
        val updatedVelocity = (velocity - omega * (velocity + omega * delta) * dt) * decay
        value = updatedValue
        velocity = updatedVelocity
        if (kotlin.math.abs(value - target) < 1e-5f && kotlin.math.abs(velocity) < 1e-5f) {
            value = target
            velocity = 0f
        }
    }
}

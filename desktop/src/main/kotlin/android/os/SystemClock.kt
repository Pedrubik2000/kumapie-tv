package android.os

object SystemClock {
    fun uptimeMillis(): Long = System.nanoTime() / 1_000_000
}

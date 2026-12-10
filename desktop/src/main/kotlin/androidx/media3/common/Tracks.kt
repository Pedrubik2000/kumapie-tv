package androidx.media3.common

object C {
    const val TRACK_TYPE_TEXT = 3
    const val TIME_UNSET = Long.MIN_VALUE + 1
    const val SELECTION_FLAG_FORCED = 2
}

class Format(val language: String?, val label: String?, val selectionFlags: Int)

class TrackSelectionOverride(val group: Any, val index: Int)

class Tracks(val groups: List<Group>) {
    val isEmpty get() = groups.isEmpty()

    class Group(val type: Int, private val formats: List<Format>) {
        val length get() = formats.size
        val mediaTrackGroup: Any get() = this
        fun getTrackFormat(i: Int) = formats[i]
        fun isTrackSelected(i: Int) = true
    }
}

class TrackSelectionParameters {
    fun buildUpon() = Builder()

    class Builder {
        fun setTrackTypeDisabled(type: Int, off: Boolean) = this
        fun setPreferredTextLanguages(vararg languages: String) = this
        fun setSelectUndeterminedTextLanguage(on: Boolean) = this
        fun setOverrideForType(o: TrackSelectionOverride) = this
        fun build() = TrackSelectionParameters()
    }
}

package androidx.media3.common.text

class Cue(val text: CharSequence?, val lineType: Int, val line: Float) {
    companion object {
        const val LINE_TYPE_FRACTION = 0
        const val DIMEN_UNSET = Float.MIN_VALUE
    }
}

class CueGroup(val cues: List<Cue>, val presentationTimeUs: Long)

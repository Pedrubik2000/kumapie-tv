package androidx.work

class WorkManager {
    fun enqueueUniqueWork(name: String, policy: ExistingWorkPolicy, request: OneTimeWorkRequest) {}

    companion object {
        fun getInstance(context: android.content.Context) = WorkManager()
    }
}

enum class ExistingWorkPolicy { KEEP }

enum class NetworkType { CONNECTED }

class Constraints {
    class Builder {
        fun setRequiredNetworkType(type: NetworkType) = this
        fun build() = Constraints()
    }
}

class OneTimeWorkRequest {
    class Builder {
        fun setConstraints(c: Constraints) = this
        fun build() = OneTimeWorkRequest()
    }
}

inline fun <reified W : Any> OneTimeWorkRequestBuilder() = OneTimeWorkRequest.Builder()

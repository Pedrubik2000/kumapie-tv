package io.github.pedrubik2000.kumapie.lang

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import io.github.pedrubik2000.kumapie.i18n.tr
import kumahub.srs.SyncProtocol
import kumahub.srs.hub.HubServer

object SyncListener {
    private var server: HubServer? = null
    private var registration: NsdManager.RegistrationListener? = null
    @Volatile private var pairable = false

    val running: Boolean @Synchronized get() = server != null

    @Synchronized fun start(context: Context, announce: Boolean = true) {
        val app = context.applicationContext
        if (announce) pairable = true
        val s = server ?: runCatching { open(app, DeviceSync.PORT).also { it.start() } }.getOrElse { open(app, 0).also { it.start() } }.also {
            server = it
            ShareRoutes.add(it, app, android.provider.Settings.Global.getString(app.contentResolver, "device_name") ?: Build.MODEL.orEmpty(),
                origin = if (DictFollowJob.here(app)) { f -> DictFollow.origin(io.github.pedrubik2000.kumapie.data.Settings(app).prefs, Progress.of(app).device, f) } else null)
            Log.i("kumapie", "sync: answering on port ${it.localPort}")
        }
        if (!announce || registration != null) return
        val reg = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(i: NsdServiceInfo) {}
            override fun onRegistrationFailed(i: NsdServiceInfo, e: Int) { Log.w("kumapie", "sync: nsd $e") }
            override fun onServiceUnregistered(i: NsdServiceInfo) {}
            override fun onUnregistrationFailed(i: NsdServiceInfo, e: Int) {}
        }
        val info = NsdServiceInfo().apply { serviceName = Progress.of(app).device; serviceType = DeviceSync.SERVICE; port = s.localPort; setAttribute("app", SyncProtocol.KUMAPIE) }
        runCatching { app.getSystemService(NsdManager::class.java).registerService(info, NsdManager.PROTOCOL_DNS_SD, reg); registration = reg }
    }

    private fun open(app: Context, port: Int): HubServer {
        val store = KumapieHub.store(app)
        val refused = HubServer.Reply(403, tr("This device isn't answering other devices: turn it on there first.").toByteArray())
        return KumapieHub.newServer(app, store, port, null,
            gateRule = { if (it == "/pair" && !pairable) refused else KumapieHub.gate(app, it) },
            setupRule = { d, secrets, sig, body -> if (d != null && d == SharePeer.hub(app)) refused else KumapieHub.setup(app, store, d, secrets, sig, body) },
            mergeRule = { req -> check(SharePeer.mayMerge(app, req)) { "share only" }; KumapieHub.merge(app, store, req) })
    }

    @Synchronized fun quiet(context: Context) {
        if (DeviceSync.with(io.github.pedrubik2000.kumapie.data.Settings(context)) == null) return stop(context)
        pairable = false
        registration?.let { r -> runCatching { context.applicationContext.getSystemService(NsdManager::class.java).unregisterService(r) } }
        registration = null
    }

    @Synchronized fun stop(context: Context) {
        pairable = false
        server?.let { s -> s.stop(wait = false); if (KumapieHub.current === s) KumapieHub.current = null }
        server = null
        registration?.let { r -> runCatching { context.applicationContext.getSystemService(NsdManager::class.java).unregisterService(r) } }
        registration = null
    }
}

class SyncService : Service() {
    private var callback: ConnectivityManager.NetworkCallback? = null
    private val wifi = mutableSetOf<Network>()

    override fun onCreate() {
        super.onCreate()
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(CHANNEL) == null)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, tr("Answering your other devices"), NotificationManager.IMPORTANCE_MIN))
        val n: Notification = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(tr("Answering your other devices")).setContentText(tr("kumapie syncs them over the home Wi-Fi."))
            .setOngoing(true).setSilent(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(ID, n)
        val cm = getSystemService(ConnectivityManager::class.java)
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { synchronized(wifi) { wifi += network }; SyncListener.start(this@SyncService, announce = io.github.pedrubik2000.kumapie.data.Settings(this@SyncService).prefs.getBoolean(DeviceSync.ANSWERS, false)) }
            override fun onLost(network: Network) { if (synchronized(wifi) { wifi -= network; wifi.isEmpty() }) SyncListener.stop(this@SyncService) }
        }
        cm.registerNetworkCallback(NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), cb)
        callback = cb
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        callback?.let { runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(it) } }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "sync-answer"
        private const val ID = 7321

        fun start(context: Context) {
            val i = Intent(context, SyncService::class.java)
            runCatching { if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i) }
                .onFailure { Log.w("kumapie", "sync service: $it") }
        }

        fun stop(context: Context) { if (!DeviceSync.keepAnswering(io.github.pedrubik2000.kumapie.data.Settings(context))) context.stopService(Intent(context, SyncService::class.java)) }
    }
}

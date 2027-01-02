
package com.skybridge.networks
import android.widget.ScrollView
import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.telephony.TelephonyManager
import android.telephony.CellInfoLte
import android.telephony.CellInfoWcdma
import android.telephony.CellInfoGsm
import android.telephony.CellInfoCdma
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : Activity() {

    private lateinit var wifiManager: WifiManager
    private lateinit var connectivityManager: ConnectivityManager
    private lateinit var telephonyManager: TelephonyManager

    private lateinit var statusText: TextView
    private lateinit var resultsText: TextView
    private lateinit var scanButton: Button
    private lateinit var speedButton: Button
    private lateinit var speedText: TextView
    private lateinit var historyText: TextView
    private lateinit var targetSpeedInput: EditText
    private lateinit var performanceText: TextView
    private lateinit var radioText: TextView

    private val permissionCode = 101

    private val wifiReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == WifiManager.SCAN_RESULTS_AVAILABLE_ACTION) {
                displayNetworks()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(35, 35, 35, 35)
            setBackgroundColor(android.graphics.Color.rgb(7, 19, 33))
        }

        fun addText(value: String, size: Float, color: Int): TextView {
            return TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                setPadding(0, 15, 0, 15)
                root.addView(this)
            }
        }

        val blue = android.graphics.Color.rgb(85, 214, 255)
        val white = android.graphics.Color.WHITE

        addText("🌐 SKYBRIDGE NETWORKS", 24f, blue)
        addText("INTERNET CONNECTION MONITOR", 14f, white)

        statusText = addText("CHECKING CONNECTION...", 18f, blue)
        resultsText = addText("Checking active network...", 15f, white)

        speedButton = Button(this).apply {
            text = "START INTERNET SPEED TEST"
            root.addView(this)
        }

        speedText = addText(
            "Download: Not tested\nUpload: Not tested\nLatency: Not tested",
            16f,
            white
        )

        historyText = addText(
            "SPEED TEST HISTORY\nNo tests saved yet.",
            14f,
            white
        )

        targetSpeedInput = EditText(this).apply {
            hint = "Enter plan download speed (Mbps)"
            inputType = InputType.TYPE_CLASS_NUMBER or
                InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(white)
            setHintTextColor(0xFFAAAAAA.toInt())
            setSingleLine(true)
            root.addView(this)
        }

        val saveTargetButton = Button(this).apply {
            text = "SAVE PLAN SPEED TARGET"
            root.addView(this)
        }

        performanceText = addText(
            "NETWORK PERFORMANCE\nEnter your plan speed to begin.",
            14f,
            white
        )

        scanButton = Button(this).apply {
            text = "SCAN NEARBY WI-FI"
            root.addView(this)
        }

        addText("NEARBY WI-FI NETWORKS", 17f, blue)

        radioText = addText(
            "SKYBRIDGE RADIO INTELLIGENCE\n\n" +
                "Network Type: Checking...\n" +
                "Signal Strength: Checking...\n" +
                "Cell Information: Checking...\n" +
                "Carrier Aggregation: Checking...",
            14f,
            white
        )

        val scrollView = ScrollView(this).apply {
    isFillViewport = true
    addView(root)
}

setContentView(scrollView)

        telephonyManager = getSystemService(
            Context.TELEPHONY_SERVICE
        ) as TelephonyManager

        val preferences = getSharedPreferences(
            "speed_history",
            MODE_PRIVATE
        )

        targetSpeedInput.setText(
            preferences.getString("target_download_mbps", "") ?: ""
        )

        saveTargetButton.setOnClickListener {
            val target = targetSpeedInput.text.toString().toDoubleOrNull()

            if (target == null || target <= 0) {
                Toast.makeText(
                    this,
                    "Enter a valid plan speed.",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                preferences.edit()
                    .putString("target_download_mbps", target.toString())
                    .apply()

                updatePerformanceSummary()

                Toast.makeText(
                    this,
                    "Plan speed target saved!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        wifiManager = applicationContext.getSystemService(
            Context.WIFI_SERVICE
        ) as WifiManager

        connectivityManager = getSystemService(
            Context.CONNECTIVITY_SERVICE
        ) as ConnectivityManager

        val filter = IntentFilter(
            WifiManager.SCAN_RESULTS_AVAILABLE_ACTION
        )

        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(
                wifiReceiver,
                filter,
                Context.RECEIVER_NOT_EXPORTED
            )
        } else {
            registerReceiver(wifiReceiver, filter)
        }

        speedButton.setOnClickListener {
            runSpeedTest()
        }

        scanButton.setOnClickListener {
            if (hasLocationPermission()) {
                startWifiScan()
            } else {
                requestPermissions(
                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                    permissionCode
                )
            }
        }

        showConnectionStatus()
        showSpeedHistory()
    }

    private fun hasLocationPermission(): Boolean {
        return checkSelfPermission(
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun showConnectionStatus() {
        val network = connectivityManager.activeNetwork
        val capabilities =
            connectivityManager.getNetworkCapabilities(network)

        if (network == null || capabilities == null ||
            !capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_INTERNET
            ) ||
            !capabilities.hasCapability(
                NetworkCapabilities.NET_CAPABILITY_VALIDATED
            )
        ) {
            statusText.text = "INTERNET NOT VERIFIED"
            resultsText.text =
                "No validated internet connection detected."

            updateRadioDiagnostics()
            return
        }

        when {
            capabilities.hasTransport(
                NetworkCapabilities.TRANSPORT_CELLULAR
            ) -> {
                statusText.text = "MOBILE DATA CONNECTED"
                resultsText.text =
                    "Provider profile: Smart (selected)\n" +
                    "Connection: Cellular\nInternet: Verified"
            }

            capabilities.hasTransport(
                NetworkCapabilities.TRANSPORT_WIFI
            ) -> {
                statusText.text = "WI-FI CONNECTED"
                resultsText.text =
                    "Connection: Wi-Fi\nInternet: Verified"
            }

            else -> {
                statusText.text = "NETWORK CONNECTED"
                resultsText.text = "Internet connection verified."
            }
        }

        updateRadioDiagnostics()
    }

    private fun runSpeedTest() {
        speedButton.isEnabled = false
        speedText.text = "Testing download, upload and latency..."

        thread {
            var downloadMbps: Double? = null
            var uploadMbps: Double? = null
            var latencyMs: Long? = null
            val errors = mutableListOf<String>()

            try {
                val connection = URL(
                    "https://www.gstatic.com/generate_204"
                ).openConnection() as HttpURLConnection

                connection.connectTimeout = 10000
                connection.readTimeout = 10000

                val start = System.nanoTime()
                val responseCode = connection.responseCode

                latencyMs =
                    (System.nanoTime() - start) / 1_000_000

                connection.disconnect()

                if (responseCode !in 200..299) {
                    errors.add(
                        "Latency server returned HTTP $responseCode"
                    )
                }
            } catch (e: Exception) {
                errors.add("Latency test failed")
            }

            try {
                val connection = URL(
                    "https://speed.cloudflare.com/__down?bytes=5000000"
                ).openConnection() as HttpURLConnection

                connection.connectTimeout = 15000
                connection.readTimeout = 20000

                val start = System.nanoTime()
                var totalBytes = 0L
                val buffer = ByteArray(8192)

                connection.inputStream.use { input ->
                    while (true) {
                        val count = input.read(buffer)
                        if (count == -1) break
                        totalBytes += count
                    }
                }

                val elapsed =
                    (System.nanoTime() - start) / 1_000_000_000.0

                connection.disconnect()

                if (elapsed > 0 && totalBytes > 0) {
                    downloadMbps =
                        totalBytes * 8.0 / elapsed / 1_000_000.0
                } else {
                    errors.add("No download data received")
                }
            } catch (e: Exception) {
                errors.add("Download test failed")
            }

            try {
                val payload = ByteArray(1_000_000) {
                    (it % 251).toByte()
                }

                val connection = URL(
                    "https://speed.cloudflare.com/__up"
                ).openConnection() as HttpURLConnection

                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 15000
                connection.readTimeout = 20000

                connection.setRequestProperty(
                    "Content-Type",
                    "application/octet-stream"
                )

                connection.setFixedLengthStreamingMode(payload.size)

                val start = System.nanoTime()

                connection.outputStream.use { output ->
                    output.write(payload)
                    output.flush()
                }

                val responseCode = connection.responseCode

                val elapsed =
                    (System.nanoTime() - start) / 1_000_000_000.0

                connection.disconnect()

                if (responseCode in 200..299 && elapsed > 0) {
                    uploadMbps =
                        payload.size * 8.0 / elapsed / 1_000_000.0
                } else {
                    errors.add(
                        "Upload server returned HTTP $responseCode"
                    )
                }
            } catch (e: Exception) {
                errors.add("Upload test failed")
            }

            runOnUiThread {
                speedButton.isEnabled = true

                speedText.text =
                    "Download: " +
                    (downloadMbps?.let {
                        "%.2f".format(Locale.US, it) + " Mbps"
                    } ?: "Failed") +
                    "\nUpload: " +
                    (uploadMbps?.let {
                        "%.2f".format(Locale.US, it) + " Mbps"
                    } ?: "Failed") +
                    "\nLatency: " +
                    (latencyMs?.let { "$it ms" } ?: "Failed") +
                    "\n\nData used: approximately 6 MB"

                saveSpeedTest(
                    downloadMbps,
                    uploadMbps,
                    latencyMs
                )

                showSpeedHistory()

                if (errors.isNotEmpty()) {
                    Toast.makeText(
                        this,
                        errors.joinToString("\n"),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun saveSpeedTest(
        download: Double?,
        upload: Double?,
        latency: Long?
    ) {
        val prefs = getSharedPreferences(
            "speed_history",
            MODE_PRIVATE
        )

        val time = SimpleDateFormat(
            "MMM dd, HH:mm",
            Locale.getDefault()
        ).format(Date())

        val record =
            "$time | Down: " +
            "${download?.let { "%.2f".format(Locale.US, it) } ?: "Failed"} Mbps" +
            " | Up: " +
            "${upload?.let { "%.2f".format(Locale.US, it) } ?: "Failed"} Mbps" +
            " | Latency: " +
            "${latency?.let { "$it ms" } ?: "Failed"}"

        val oldHistory = prefs.getString("records", "") ?: ""

        val updated = (
            oldHistory.lines().filter { it.isNotBlank() } + record
        ).takeLast(10).joinToString("\n")

        prefs.edit()
            .putString("records", updated)
            .apply()
    }

    private fun showSpeedHistory() {
        val prefs = getSharedPreferences(
            "speed_history",
            MODE_PRIVATE
        )

        val history = prefs.getString("records", "") ?: ""

        historyText.text = if (history.isBlank()) {
            "SPEED TEST HISTORY\nNo tests saved yet."
        } else {
            "SPEED TEST HISTORY\n\n$history"
        }

        updatePerformanceSummary()
    }

    private fun updatePerformanceSummary() {
        val prefs = getSharedPreferences(
            "speed_history",
            MODE_PRIVATE
        )

        val history = prefs.getString("records", "") ?: ""

        val downloads = history.lines().mapNotNull { line ->
            Regex("""Down: ([0-9]+(?:[.,][0-9]+)?) Mbps""")
                .find(line)
                ?.groupValues
                ?.get(1)
                ?.replace(',', '.')
                ?.toDoubleOrNull()
        }

        val uploads = history.lines().mapNotNull { line ->
            Regex("""Up: ([0-9]+(?:[.,][0-9]+)?) Mbps""")
                .find(line)
                ?.groupValues
                ?.get(1)
                ?.replace(',', '.')
                ?.toDoubleOrNull()
        }

        val target = prefs.getString(
            "target_download_mbps",
            ""
        )?.toDoubleOrNull()

        val summary = StringBuilder()
        summary.append("NETWORK PERFORMANCE\n\n")

        summary.append(
            "Average Download: ${
                if (downloads.isNotEmpty())
                    "%.2f".format(
                        Locale.US,
                        downloads.average()
                    ) + " Mbps"
                else "No data"
            }\n"
        )

        summary.append(
            "Average Upload: ${
                if (uploads.isNotEmpty())
                    "%.2f".format(
                        Locale.US,
                        uploads.average()
                    ) + " Mbps"
                else "No data"
            }\n"
        )

        if (target != null && target > 0) {
            val threshold = target * 0.8
            val belowCount = downloads.count {
                it < threshold
            }

            summary.append(
                "\nPlan Target: ${
                    "%.2f".format(Locale.US, target)
                } Mbps\n"
            )

            summary.append(
                "80% Threshold: ${
                    "%.2f".format(Locale.US, threshold)
                } Mbps\n"
            )

            summary.append(
                "Tests below threshold: " +
                "$belowCount of ${downloads.size}\n"
            )

            if (belowCount >= 3) {
                summary.append(
                    "\nWARNING: Repeated slow download results detected."
                )
            } else {
                summary.append(
                    "\nPerformance monitoring active."
                )
            }
        } else {
            summary.append(
                "\nEnter your plan speed to activate the 80% warning."
            )
        }

        performanceText.text = summary.toString()
    }

    private fun startWifiScan() {
        val locationManager = getSystemService(
            Context.LOCATION_SERVICE
        ) as LocationManager

        if (Build.VERSION.SDK_INT >= 28 &&
            !locationManager.isLocationEnabled
        ) {
            statusText.text = "LOCATION SERVICES REQUIRED"
            resultsText.text = "Enable Location and try again."
            return
        }

        if (!wifiManager.isWifiEnabled) {
            statusText.text = "WI-FI IS TURNED OFF"
            resultsText.text =
                "Turn on Wi-Fi to scan nearby networks."
            return
        }

        try {
            statusText.text = "SCANNING WI-FI..."
            resultsText.text = "Searching for nearby networks..."

            if (!wifiManager.startScan()) {
                statusText.text = "SCAN NOT STARTED"
                resultsText.text =
                    "Android may be limiting Wi-Fi scans."
            }
        } catch (e: SecurityException) {
            statusText.text = "PERMISSION ERROR"
            resultsText.text = "Check location permission."
        }
    }

    private fun displayNetworks() {
        if (!hasLocationPermission()) return

        try {
            val networks = wifiManager.scanResults
            val output = StringBuilder()

            if (networks.isEmpty()) {
                statusText.text = "NO NETWORKS FOUND"
                resultsText.text =
                    "No Wi-Fi scan results available."
                return
            }

            networks.forEachIndexed { index, network ->
                val level = WifiManager.calculateSignalLevel(
                    network.level,
                    100
                )

                output.append("NETWORK ${index + 1}\n")
                output.append(
                    "Name: ${
                        network.SSID.ifBlank { "Hidden network" }
                    }\n"
                )
                output.append("Signal: ${network.level} dBm\n")
                output.append("Strength: $level%\n")
                output.append(
                    "Frequency: ${network.frequency} MHz\n"
                )
                output.append("-------------------------\n")
            }

            statusText.text = "${networks.size} NETWORK(S) FOUND"
            resultsText.text = output.toString()

        } catch (e: SecurityException) {
            statusText.text = "SCAN PERMISSION ERROR"
            resultsText.text = "Check app permissions."
        }
    }

    private fun getRadioNetworkType(): String {
        return when (telephonyManager.dataNetworkType) {
            TelephonyManager.NETWORK_TYPE_GPRS,
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_CDMA,
            TelephonyManager.NETWORK_TYPE_1xRTT,
            TelephonyManager.NETWORK_TYPE_IDEN -> "2G"

            TelephonyManager.NETWORK_TYPE_UMTS,
            TelephonyManager.NETWORK_TYPE_EVDO_0,
            TelephonyManager.NETWORK_TYPE_EVDO_A,
            TelephonyManager.NETWORK_TYPE_EVDO_B,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_EHRPD,
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_TD_SCDMA -> "3G"

            TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"

            TelephonyManager.NETWORK_TYPE_NR -> "5G NR"

            TelephonyManager.NETWORK_TYPE_GSM -> "2G GSM"

            else -> "Unknown / Not reported"
        }
    }

    private fun getCellularSignal(): String {
        if (!hasLocationPermission()) {
            return "Location permission required"
        }

        return try {
            val cells = telephonyManager.allCellInfo

            if (cells.isNullOrEmpty()) {
                "Signal information unavailable"
            } else {
                val signals = cells.mapNotNull { cell ->
                    when (cell) {
                        is CellInfoLte ->
                            "LTE: ${cell.cellSignalStrength.dbm} dBm"

                        is CellInfoWcdma ->
                            "3G: ${cell.cellSignalStrength.dbm} dBm"

                        is CellInfoGsm ->
                            "GSM: ${cell.cellSignalStrength.dbm} dBm"

                        is CellInfoCdma ->
                            "CDMA: ${cell.cellSignalStrength.dbm} dBm"

                        else -> null
                    }
                }

                signals.firstOrNull()
                    ?: "Signal information unavailable"
            }
        } catch (e: SecurityException) {
            "Permission required"
        } catch (e: Exception) {
            "Signal information unavailable"
        }
    }

    private fun getCellInformation(): String {
        if (!hasLocationPermission()) {
            return "Location permission required"
        }

        return try {
            val cells = telephonyManager.allCellInfo

            if (cells.isNullOrEmpty()) {
                "No cell information available"
            } else {
                cells.mapNotNull { cell ->
                    when (cell) {
                        is CellInfoLte -> {
                            val id = cell.cellIdentity.ci
                            val tac = cell.cellIdentity.tac
                            "LTE Cell ID: $id | TAC: $tac"
                        }

                        is CellInfoWcdma -> {
                            val id = cell.cellIdentity.cid
                            val lac = cell.cellIdentity.lac
                            "WCDMA Cell ID: $id | LAC: $lac"
                        }

                        is CellInfoGsm -> {
                            val id = cell.cellIdentity.cid
                            val lac = cell.cellIdentity.lac
                            "GSM Cell ID: $id | LAC: $lac"
                        }

                        is CellInfoCdma -> {
                            "CDMA Network ID: ${cell.cellIdentity.networkId}"
                        }

                        else -> null
                    }
                }.joinToString("\n").ifBlank {
                    "Cell identifiers unavailable"
                }
            }
        } catch (e: Exception) {
            "Cell information unavailable"
        }
    }

    private fun getCarrierAggregationStatus(): String {
        if (!hasLocationPermission()) {
            return "Permission required"
        }

        return try {
            val cells = telephonyManager.allCellInfo

            val lteCells = cells?.filterIsInstance<CellInfoLte>()
                ?: emptyList()

            when {
                lteCells.isEmpty() ->
                    "LTE carrier information unavailable"

                lteCells.any { it.isRegistered } &&
                    lteCells.size > 1 ->
                    "Multiple LTE cells reported; CA not confirmed"

                lteCells.any { it.isRegistered } ->
                    "LTE detected; CA status not exposed"

                else ->
                    "Carrier Aggregation status unavailable"
            }
        } catch (e: Exception) {
            "Carrier Aggregation information unavailable"
        }
    }

    private fun updateRadioDiagnostics() {
        val networkType = try {
            getRadioNetworkType()
        } catch (e: SecurityException) {
            "Permission required"
        } catch (e: Exception) {
            "Network type unavailable"
        }

        val signal = getCellularSignal()
        val cell = getCellInformation()
        val aggregation = getCarrierAggregationStatus()

        radioText.text =
            "SKYBRIDGE RADIO INTELLIGENCE\n\n" +
            "Network Generation: $networkType\n\n" +
            "Signal Strength:\n$signal\n\n" +
            "Cell Information:\n$cell\n\n" +
            "Carrier Aggregation:\n$aggregation\n\n" +
            "6G: Future technology - not currently detectable"
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == permissionCode &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            startWifiScan()
            updateRadioDiagnostics()
        } else if (requestCode == permissionCode) {
            statusText.text = "PERMISSION DENIED"
            resultsText.text =
                "Location permission is required."
            updateRadioDiagnostics()
        }
    }

    override fun onResume() {
        super.onResume()

        if (::connectivityManager.isInitialized) {
            showConnectionStatus()
        }
    }

    override fun onDestroy() {
        super.onDestroy()

        try {
            unregisterReceiver(wifiReceiver)
        } catch (e: Exception) {
            // Receiver may already be unregistered.
        }
    }
}

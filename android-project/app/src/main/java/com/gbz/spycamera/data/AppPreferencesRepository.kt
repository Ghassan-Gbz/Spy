package com.gbz.spycamera.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gbz.spycamera.domain.AppSettings
import com.gbz.spycamera.domain.CameraLens
import com.gbz.spycamera.domain.ConnectionHistoryEntry
import com.gbz.spycamera.domain.ConnectionMethod
import com.gbz.spycamera.domain.DeviceRole
import com.gbz.spycamera.domain.PairedDevice
import com.gbz.spycamera.domain.ThemeMode
import com.gbz.spycamera.domain.VideoProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.gbzDataStore: DataStore<Preferences> by preferencesDataStore(name = "gbz_spy_camera_prefs")

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_CAMERA = stringPreferencesKey("default_camera")
        val DEFAULT_PROFILE = stringPreferencesKey("default_profile")
        val DEFAULT_FPS = intPreferencesKey("default_fps")
        val PREFERRED_METHOD = stringPreferencesKey("preferred_method")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val LOW_BANDWIDTH = booleanPreferencesKey("low_bandwidth")
        val SOUND_VIBRATION = booleanPreferencesKey("sound_vibration")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ALLOW_REMOTE_SWITCH = booleanPreferencesKey("allow_remote_switch")
        val EXPLICIT_RECORDING = booleanPreferencesKey("explicit_recording")
        val PAIRED_DEVICES_JSON = stringPreferencesKey("paired_devices_json")
        val HISTORY_JSON = stringPreferencesKey("connection_history_json")
    }

    val settingsFlow: Flow<AppSettings> = context.gbzDataStore.data.map { prefs ->
        AppSettings(
            defaultCamera = runCatching {
                CameraLens.valueOf(prefs[Keys.DEFAULT_CAMERA] ?: CameraLens.REAR.name)
            }.getOrDefault(CameraLens.REAR),
            defaultProfile = runCatching {
                VideoProfile.valueOf(prefs[Keys.DEFAULT_PROFILE] ?: VideoProfile.STANDARD.name)
            }.getOrDefault(VideoProfile.STANDARD),
            defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
            preferredMethod = runCatching {
                ConnectionMethod.valueOf(prefs[Keys.PREFERRED_METHOD] ?: ConnectionMethod.WIFI_DIRECT.name)
            }.getOrDefault(ConnectionMethod.WIFI_DIRECT),
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            batterySavingMode = prefs[Keys.BATTERY_SAVER] ?: false,
            lowBandwidthMode = prefs[Keys.LOW_BANDWIDTH] ?: false,
            soundAndVibration = prefs[Keys.SOUND_VIBRATION] ?: true,
            themeMode = runCatching {
                ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
            }.getOrDefault(ThemeMode.DARK),
            allowRemoteCameraSwitch = prefs[Keys.ALLOW_REMOTE_SWITCH] ?: true,
            explicitLocalRecording = prefs[Keys.EXPLICIT_RECORDING] ?: false
        )
    }

    val pairedDevicesFlow: Flow<List<PairedDevice>> = context.gbzDataStore.data.map { prefs ->
        decodePairedDevices(prefs[Keys.PAIRED_DEVICES_JSON] ?: "[]")
    }

    val historyFlow: Flow<List<ConnectionHistoryEntry>> = context.gbzDataStore.data.map { prefs ->
        decodeHistory(prefs[Keys.HISTORY_JSON] ?: "[]")
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.gbzDataStore.edit { prefs ->
            val current = AppSettings(
                defaultCamera = runCatching { CameraLens.valueOf(prefs[Keys.DEFAULT_CAMERA] ?: CameraLens.REAR.name) }.getOrDefault(CameraLens.REAR),
                defaultProfile = runCatching { VideoProfile.valueOf(prefs[Keys.DEFAULT_PROFILE] ?: VideoProfile.STANDARD.name) }.getOrDefault(VideoProfile.STANDARD),
                defaultFps = prefs[Keys.DEFAULT_FPS] ?: 30,
                preferredMethod = runCatching { ConnectionMethod.valueOf(prefs[Keys.PREFERRED_METHOD] ?: ConnectionMethod.WIFI_DIRECT.name) }.getOrDefault(ConnectionMethod.WIFI_DIRECT),
                autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
                batterySavingMode = prefs[Keys.BATTERY_SAVER] ?: false,
                lowBandwidthMode = prefs[Keys.LOW_BANDWIDTH] ?: false,
                soundAndVibration = prefs[Keys.SOUND_VIBRATION] ?: true,
                themeMode = runCatching { ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name) }.getOrDefault(ThemeMode.DARK),
                allowRemoteCameraSwitch = prefs[Keys.ALLOW_REMOTE_SWITCH] ?: true,
                explicitLocalRecording = prefs[Keys.EXPLICIT_RECORDING] ?: false
            )
            val updated = transform(current)
            prefs[Keys.DEFAULT_CAMERA] = updated.defaultCamera.name
            prefs[Keys.DEFAULT_PROFILE] = updated.defaultProfile.name
            prefs[Keys.DEFAULT_FPS] = updated.defaultFps
            prefs[Keys.PREFERRED_METHOD] = updated.preferredMethod.name
            prefs[Keys.AUTO_RECONNECT] = updated.autoReconnect
            prefs[Keys.BATTERY_SAVER] = updated.batterySavingMode
            prefs[Keys.LOW_BANDWIDTH] = updated.lowBandwidthMode
            prefs[Keys.SOUND_VIBRATION] = updated.soundAndVibration
            prefs[Keys.THEME_MODE] = updated.themeMode.name
            prefs[Keys.ALLOW_REMOTE_SWITCH] = updated.allowRemoteCameraSwitch
            prefs[Keys.EXPLICIT_RECORDING] = updated.explicitLocalRecording
        }
    }

    suspend fun savePairedDevice(device: PairedDevice) {
        context.gbzDataStore.edit { prefs ->
            val list = decodePairedDevices(prefs[Keys.PAIRED_DEVICES_JSON] ?: "[]")
                .filterNot { it.id == device.id || it.displayName == device.displayName }
                .toMutableList()
            list.add(0, device)
            prefs[Keys.PAIRED_DEVICES_JSON] = encodePairedDevices(list.take(20))
        }
    }

    suspend fun removePairedDevice(id: String) {
        context.gbzDataStore.edit { prefs ->
            val list = decodePairedDevices(prefs[Keys.PAIRED_DEVICES_JSON] ?: "[]")
                .filterNot { it.id == id }
            prefs[Keys.PAIRED_DEVICES_JSON] = encodePairedDevices(list)
        }
    }

    suspend fun addHistoryEntry(entry: ConnectionHistoryEntry) {
        context.gbzDataStore.edit { prefs ->
            val list = decodeHistory(prefs[Keys.HISTORY_JSON] ?: "[]").toMutableList()
            list.add(0, entry)
            prefs[Keys.HISTORY_JSON] = encodeHistory(list.take(50))
        }
    }

    suspend fun clearConnectionHistory() {
        context.gbzDataStore.edit { prefs ->
            prefs[Keys.HISTORY_JSON] = "[]"
        }
    }

    private fun encodePairedDevices(devices: List<PairedDevice>): String {
        val arr = JSONArray()
        devices.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("name", d.displayName)
                put("ip", d.lastIp)
                put("port", d.lastPort)
                put("mac", d.deviceAddress)
                put("method", d.preferredMethod.name)
                put("key", d.sharedKeyHex)
                put("auto", d.autoReconnect)
                put("ts", d.lastConnectedEpochMs)
            })
        }
        return arr.toString()
    }

    private fun decodePairedDevices(raw: String): List<PairedDevice> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        PairedDevice(
                            id = o.getString("id"),
                            displayName = o.getString("name"),
                            lastIp = o.optString("ip", ""),
                            lastPort = o.optInt("port", 58220),
                            deviceAddress = o.optString("mac", ""),
                            preferredMethod = runCatching {
                                ConnectionMethod.valueOf(o.getString("method"))
                            }.getOrDefault(ConnectionMethod.WIFI_DIRECT),
                            sharedKeyHex = o.optString("key", ""),
                            autoReconnect = o.optBoolean("auto", true),
                            lastConnectedEpochMs = o.optLong("ts", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeHistory(items: List<ConnectionHistoryEntry>): String {
        val arr = JSONArray()
        items.forEach { h ->
            arr.put(JSONObject().apply {
                put("id", h.id)
                put("peer", h.peerName)
                put("role", h.role.name)
                put("method", h.method.name)
                put("ts", h.timestampMs)
                put("dur", h.durationSeconds)
                put("lat", h.averageLatencyMs)
                put("out", h.outcome)
            })
        }
        return arr.toString()
    }

    private fun decodeHistory(raw: String): List<ConnectionHistoryEntry> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ConnectionHistoryEntry(
                            id = o.optString("id", i.toString()),
                            peerName = o.getString("peer"),
                            role = runCatching { DeviceRole.valueOf(o.getString("role")) }.getOrDefault(DeviceRole.VIEWER),
                            method = runCatching { ConnectionMethod.valueOf(o.getString("method")) }.getOrDefault(ConnectionMethod.LOCAL_WIFI),
                            timestampMs = o.optLong("ts", System.currentTimeMillis()),
                            durationSeconds = o.optLong("dur", 0L),
                            averageLatencyMs = o.optLong("lat", 0L),
                            outcome = o.optString("out", "Completed")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

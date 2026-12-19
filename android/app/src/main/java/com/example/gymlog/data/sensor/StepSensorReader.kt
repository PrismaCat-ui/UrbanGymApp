package com.example.gymlog.data.sensor

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.resume

object StepSensorReader {
    private const val PREFS = "step_counter_prefs"
    private const val KEY_DATE = "baseline_date"
    private const val KEY_BASELINE = "baseline_total"
    private const val KEY_LAST = "last_total"
    private const val KEY_RAW_ACC = "raw_sensor_acc_today"
    private const val KEY_ACC_LEGACY = "accumulated_today"
    private const val KEY_MANUAL_BASE = "manual_base_today"
    private const val KEY_PERCENT = "step_percent"
    const val DEFAULT_STEP_PERCENT = 75
    const val MIN_STEP_PERCENT = 50
    const val MAX_STEP_PERCENT = 100
    const val MAX_STEPS = 100_000
    private const val READ_TIMEOUT_MS = 1500L

    private var listeningManager: SensorManager? = null
    private var listeningListener: SensorEventListener? = null

    @Volatile
    private var lastTotal: Long? = null

    val hasReading: Boolean
        get() = lastTotal != null

    fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED

    fun isAvailable(context: Context): Boolean {
        val manager = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            ?: return false
        return manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) != null
    }

    fun isListening(): Boolean = listeningListener != null

    /** Поправка к шагам датчика в процентах: 75% по умолчанию, диапазон 50–100%. Ручной ввод не масштабируется. */
    fun stepPercent(context: Context): Int = percentOf(prefs(context))

    fun setStepPercent(context: Context, percent: Int) {
        prefs(context).edit()
            .putInt(KEY_PERCENT, percent.coerceIn(MIN_STEP_PERCENT, MAX_STEP_PERCENT))
            .apply()
    }

    /** Меняет поправку и сразу пересчитывает шаги за сегодня; возвращает новое значение или null, если сегодня данных нет. */
    @Synchronized
    fun applyStepPercent(context: Context, percent: Int, today: LocalDate = LocalDate.now()): Int? {
        val p = prefs(context)
        val clamped = percent.coerceIn(MIN_STEP_PERCENT, MAX_STEP_PERCENT)
        p.edit().putInt(KEY_PERCENT, clamped).apply()
        if (p.getString(KEY_DATE, null) != today.toString()) return null
        return outputSteps(rawAcc(p), p.getInt(KEY_MANUAL_BASE, 0), clamped)
    }

    /**
     * Постоянный слушатель TYPE_STEP_COUNTER. Датчик on-change: в покое он не присылает
     * событий, поэтому разовое чтение часто заканчивается таймаутом. Пока слушатель активен,
     * каждое новое показание сразу передаётся в [onTotal].
     */
    @Synchronized
    fun startListening(context: Context, onTotal: (Long) -> Unit): Boolean {
        val app = context.applicationContext
        if (!hasPermission(app)) return false
        val manager = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return false
        val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return false
        stopListening()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val value = event.values.firstOrNull()?.toLong() ?: return
                lastTotal = value
                onTotal(value)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        val registered = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        if (registered) {
            listeningManager = manager
            listeningListener = listener
        }
        return registered
    }

    @Synchronized
    fun stopListening() {
        listeningListener?.let { listeningManager?.unregisterListener(it) }
        listeningListener = null
        listeningManager = null
        lastTotal = null
    }

    suspend fun readTodaySteps(context: Context): Int? {
        val app = context.applicationContext
        if (!isAvailable(app) || !hasPermission(app)) return null
        val total: Long = lastTotal ?: withTimeoutOrNull(READ_TIMEOUT_MS) {
            val manager = app.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                ?: return@withTimeoutOrNull null
            val sensor = manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
                ?: return@withTimeoutOrNull null
            suspendCancellableCoroutine<Float?> { cont ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        manager.unregisterListener(this)
                        if (cont.isActive) cont.resume(event.values.firstOrNull())
                    }

                    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                }
                cont.invokeOnCancellation { manager.unregisterListener(listener) }
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }?.toLong() ?: return null
        return recordSensorTotal(app, total, LocalDate.now(), countFromBoot = bootedToday())
    }

    /** true, если телефон включён сегодня: тогда счётчик с момента загрузки равен шагам за сегодня. */
    fun bootedToday(
        nowMillis: Long = System.currentTimeMillis(),
        elapsedRealtime: Long = SystemClock.elapsedRealtime(),
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val bootMillis = nowMillis - elapsedRealtime.coerceAtLeast(0L)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val bootDay = Instant.ofEpochMilli(bootMillis).atZone(zone).toLocalDate()
        return bootDay == today
    }

    /**
     * Пересчитывает накопленные за сегодня шаги по показанию счётчика TYPE_STEP_COUNTER
     * (шаги с момента загрузки устройства). Учитывает первый запуск, смену суток и перезагрузку.
     *
     * Шаги, добавленные датчиком, умножаются на поправку [stepPercent] (по умолчанию 75%),
     * ручная база [applyManualSteps] не масштабируется. Если счётчик уменьшился (перезагрузка
     * или сбой), новые шаги просто добавляются с нового значения — всё показание заново не
     * прибавляется, чтобы не задвоить счёт.
     *
     * [countFromBoot] = true, если телефон включён сегодня: все шаги счётчика уже относятся
     * к сегодняшнему дню и учитываются при первом чтении.
     */
    @Synchronized
    fun recordSensorTotal(
        context: Context,
        sensorTotal: Long,
        today: LocalDate = LocalDate.now(),
        countFromBoot: Boolean = false
    ): Int {
        val p = prefs(context)
        val todayStr = today.toString()
        val storedDate = p.getString(KEY_DATE, null)
        val safeTotal = sensorTotal.coerceAtLeast(0L)
        val percent = percentOf(p)
        if (storedDate == null) {
            // Первый запуск: без перезагрузки сегодня берём текущее показание за базу.
            val rawToday = if (countFromBoot) safeTotal.coerceAtMost(MAX_STEPS.toLong()).toInt() else 0
            p.edit()
                .putString(KEY_DATE, todayStr)
                .putLong(KEY_BASELINE, if (countFromBoot) 0L else safeTotal)
                .putLong(KEY_LAST, safeTotal)
                .putInt(KEY_RAW_ACC, rawToday)
                .putInt(KEY_MANUAL_BASE, 0)
                .apply()
            return outputSteps(rawToday, 0, percent)
        }
        if (storedDate != todayStr) {
            // Новый день: шаги, накопленные с последнего чтения, относим к новому дню.
            val prevLast = p.getLong(KEY_LAST, -1L)
            val base = if (prevLast >= 0L && safeTotal >= prevLast) prevLast else 0L
            val rawToday = (safeTotal - base).coerceAtMost(MAX_STEPS.toLong()).toInt()
            p.edit()
                .putString(KEY_DATE, todayStr)
                .putLong(KEY_BASELINE, base)
                .putLong(KEY_LAST, safeTotal)
                .putInt(KEY_RAW_ACC, rawToday)
                .putInt(KEY_MANUAL_BASE, 0)
                .apply()
            return outputSteps(rawToday, 0, percent)
        }
        val lastTotal = p.getLong(KEY_LAST, -1L)
        val manualBase = p.getInt(KEY_MANUAL_BASE, 0).coerceIn(0, MAX_STEPS)
        if (lastTotal < 0L) {
            // Шаги введены вручную до первого чтения датчика — берём счётчик за базу.
            p.edit()
                .putLong(KEY_BASELINE, safeTotal)
                .putLong(KEY_LAST, safeTotal)
                .putInt(KEY_RAW_ACC, 0)
                .putInt(KEY_MANUAL_BASE, manualBase)
                .apply()
            return outputSteps(0, manualBase, percent)
        }
        if (safeTotal < lastTotal) {
            // Счётчик сбросился (перезагрузка/сбой): продолжаем с нового значения без повторного счёта.
            p.edit()
                .putLong(KEY_BASELINE, safeTotal)
                .putLong(KEY_LAST, safeTotal)
                .apply()
            return outputSteps(rawAcc(p), manualBase, percent)
        }
        val delta = safeTotal - lastTotal
        val newRaw = (rawAcc(p).toLong() + delta).coerceAtMost(MAX_STEPS.toLong()).toInt()
        p.edit()
            .putLong(KEY_LAST, safeTotal)
            .putInt(KEY_RAW_ACC, newRaw)
            .apply()
        return outputSteps(newRaw, manualBase, percent)
    }

    /** Ручная правка шагов за сегодня: следующие шаги датчика прибавляются к введённому значению. */
    @Synchronized
    fun applyManualSteps(context: Context, steps: Int, today: LocalDate = LocalDate.now()) {
        val p = prefs(context)
        val todayStr = today.toString()
        val clamped = steps.coerceIn(0, MAX_STEPS)
        val editor = p.edit()
            .putInt(KEY_MANUAL_BASE, clamped)
            .putInt(KEY_RAW_ACC, 0)
        if (p.getString(KEY_DATE, null) != todayStr) {
            editor.putString(KEY_DATE, todayStr)
                .putLong(KEY_BASELINE, 0L)
                .putLong(KEY_LAST, -1L)
        }
        editor.apply()
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun rawAcc(p: SharedPreferences): Int {
        val value = if (p.contains(KEY_RAW_ACC)) p.getInt(KEY_RAW_ACC, 0) else p.getInt(KEY_ACC_LEGACY, 0)
        return value.coerceIn(0, MAX_STEPS)
    }

    private fun percentOf(p: SharedPreferences): Int =
        p.getInt(KEY_PERCENT, DEFAULT_STEP_PERCENT).coerceIn(MIN_STEP_PERCENT, MAX_STEP_PERCENT)

    private fun outputSteps(rawAcc: Int, manualBase: Int, percent: Int): Int {
        val scaled = (rawAcc.coerceIn(0, MAX_STEPS).toLong() * percent + 50L) / 100L
        return (manualBase.coerceIn(0, MAX_STEPS) + scaled).coerceAtMost(MAX_STEPS.toLong()).toInt()
    }
}

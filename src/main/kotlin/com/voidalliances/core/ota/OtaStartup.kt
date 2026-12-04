package com.voidalliances.core.ota

/**
 * Что известно о локальном кэше на старте игры.
 *
 * @property version версия манифеста, под который скачаны ассеты (0 — кэша нет).
 * @property declaredAssets сколько ассетов объявляет локальный манифест.
 * @property validAssets сколько из них реально лежит и совпадает по SHA-256/размеру.
 * @property apkVersion версия самого приложения (versionCode), для диагностики.
 */
data class OtaCacheSnapshot(
    val version: Int = 0,
    val declaredAssets: Int = 0,
    val validAssets: Int = 0,
    val apkVersion: Int = 0
) {
    val isEmpty: Boolean get() = version == 0 || declaredAssets == 0
    val isComplete: Boolean get() = declaredAssets > 0 && validAssets >= declaredAssets
}

/** Решение загрузочного экрана: что делать до входа в игру. */
sealed interface OtaStartupPlan {
    /** Кэш полный и актуальный — сразу в игру, без загрузки. */
    data object EnterNow : OtaStartupPlan

    /** Есть что докачать: показываем прогресс на загрузочном экране. */
    data class Download(val version: Int, val missingAssets: Int) : OtaStartupPlan

    /**
     * Сеть недоступна, но локальный кэш валиден — входим с ним, ничего не
     * сбрасывая. Это и есть фолбэк «офлайн-старт».
     */
    data class EnterWithCachedAssets(val version: Int) : OtaStartupPlan

    /** Ни сети, ни кэша — входим на встроенных ассетах APK. */
    data object EnterWithBundledAssets : OtaStartupPlan
}

/**
 * Чистая логика старта OTA, без Android API — поэтому покрывается JVM-тестами.
 *
 * Правила:
 * 1. Валидный локальный кэш никогда не сбрасывается обновлением APK: сравнение
 *    идёт по версии манифеста и хэшам, а не по версии приложения.
 * 2. Если сеть упала, но кэш полный — играем на кэше (без бесконечного экрана).
 * 3. Если в кэше не хватает файлов, качаем только недостающие.
 */
object OtaStartup {

    fun plan(
        local: OtaCacheSnapshot?,
        remote: OtaManifest?,
        networkFailed: Boolean
    ): OtaStartupPlan {
        val cache = local ?: OtaCacheSnapshot()

        if (networkFailed) {
            return when {
                cache.isComplete -> OtaStartupPlan.EnterWithCachedAssets(cache.version)
                // Частичный кэш всё равно лучше пустого: OtaAssetCache отдаёт
                // только проверенные файлы, остальные берутся из APK.
                cache.validAssets > 0 -> OtaStartupPlan.EnterWithCachedAssets(cache.version)
                else -> OtaStartupPlan.EnterWithBundledAssets
            }
        }

        if (remote == null) {
            return if (cache.isComplete) OtaStartupPlan.EnterNow else OtaStartupPlan.EnterWithBundledAssets
        }

        if (cache.isComplete && cache.version == remote.version) {
            // Та же версия и все файлы на месте — быстрый вход.
            return OtaStartupPlan.EnterNow
        }

        val missing = when {
            cache.version == remote.version -> (remote.assets.size - cache.validAssets).coerceAtLeast(0)
            else -> remote.assets.size
        }
        return OtaStartupPlan.Download(remote.version, missing)
    }

    /**
     * Нужно ли показывать загрузочный экран до старта.
     * Download — да; любой вход (с кэшем/APK/актуальным кэшем) — нет.
     */
    fun requiresLoadingScreen(plan: OtaStartupPlan): Boolean = plan is OtaStartupPlan.Download

    /**
     * Переживает ли кэш обновление APK: валидный кэш сохраняется, даже если
     * versionCode приложения изменился.
     */
    fun survivesApkUpdate(cache: OtaCacheSnapshot?, newApkVersion: Int): Boolean {
        val snapshot = cache ?: return false
        // Кэш привязан к версии манифеста, а не к versionCode APK, поэтому
        // обновление приложения не повод качать текстуры заново.
        if (snapshot.isComplete) return true
        return snapshot.validAssets > 0 && newApkVersion >= snapshot.apkVersion
    }
}

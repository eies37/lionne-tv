package com.lionne.tv.core.apps

import android.app.ActivityManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.InputDevice
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Une application installée et lançable.
 * [banner] : bannière TV 16:9 (si l'application en fournit une), [icon] : icône carrée.
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val isGame: Boolean,
    val isTvApp: Boolean,
    val banner: Bitmap?,
    val icon: Bitmap?,
)

/**
 * Accès aux applications de la TV. Les images sont réduites (bannières 320 × 180, icônes 128 × 128)
 * pour rester légères en mémoire.
 */
class AppsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager

    /** Applications lançables, applications TV d'abord repérées, triées par nom. */
    suspend fun load(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val tvActivities = query(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val tvPackages = tvActivities.map { it.activityInfo.packageName }.toSet()
        val all = (tvActivities + query(Intent.CATEGORY_LAUNCHER))
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != appContext.packageName }
        all.mapNotNull { info -> runCatching { toApp(info, info.activityInfo.packageName in tvPackages) }.getOrNull() }
            .sortedBy { it.label.lowercase() }
    }

    @Suppress("DEPRECATION") // queryIntentActivities(Intent, ResolveInfoFlags) n'existe qu'à partir d'Android 13.
    private fun query(category: String): List<ResolveInfo> =
        pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(category), 0)

    private fun toApp(info: ResolveInfo, isTvApp: Boolean): InstalledApp {
        val activity = info.activityInfo
        val application = activity.applicationInfo
        val banner = (activity.loadBanner(pm) ?: application.loadBanner(pm))
            ?.let { drawable -> runCatching { drawable.scaled(BANNER_WIDTH, BANNER_HEIGHT) }.getOrNull() }
        val icon = runCatching { info.loadIcon(pm).scaled(ICON_SIZE, ICON_SIZE) }.getOrNull()
        return InstalledApp(
            packageName = activity.packageName,
            label = info.loadLabel(pm).toString().ifBlank { activity.packageName },
            isGame = isGame(application),
            isTvApp = isTvApp,
            banner = banner,
            icon = icon,
        )
    }

    private fun Drawable.scaled(width: Int, height: Int): Bitmap = toBitmap(width, height, Bitmap.Config.ARGB_8888)

    @Suppress("DEPRECATION") // FLAG_IS_GAME : seule information disponible avant Android 8.
    private fun isGame(info: ApplicationInfo): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            info.category == ApplicationInfo.CATEGORY_GAME || (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        } else {
            (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        }

    fun isInstalled(packageName: String): Boolean = launchIntent(packageName) != null

    private fun launchIntent(packageName: String): Intent? =
        pm.getLeanbackLaunchIntentForPackage(packageName) ?: pm.getLaunchIntentForPackage(packageName)

    /** Lance une application. Renvoie `false` si elle est introuvable. */
    fun launch(context: Context, packageName: String): Boolean {
        val intent = launchIntent(packageName) ?: return false
        return start(context, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /**
     * Ouvre un service : son application si l'une de [packages] est installée, sinon l'adresse [url].
     * Renvoie `false` si rien ne peut l'ouvrir (pas de navigateur sur la TV, par exemple).
     */
    fun openService(context: Context, url: String, packages: List<String> = emptyList()): Boolean {
        packages.firstOrNull { isInstalled(it) }?.let { return launch(context, it) }
        return start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Paramètres du système Android. */
    fun openSystemSettings(context: Context): Boolean =
        start(context, Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    private fun start(context: Context, intent: Intent): Boolean = try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }

    private companion object {
        const val BANNER_WIDTH = 320
        const val BANNER_HEIGHT = 180
        const val ICON_SIZE = 128
    }
}

/** Manettes de jeu branchées ou appairées (les télécommandes et appareils virtuels sont ignorés). */
object GameControllers {
    fun connected(): List<String> =
        InputDevice.getDeviceIds().toList()
            .mapNotNull { InputDevice.getDevice(it) }
            .filter { device ->
                !device.isVirtual && (
                    device.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
                        device.sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
                    )
            }
            .map { it.name }
            .distinct()
}

/**
 * Mode « lanceur » : active ou désactive l'alias d'activité qui déclare Clairine TV
 * comme écran d'accueil possible (catégorie HOME). Désactivé par défaut.
 */
class HomeLauncherToggle(context: Context, aliasClassName: String) {
    private val appContext = context.applicationContext
    private val pm = appContext.packageManager
    private val component = ComponentName(appContext.packageName, aliasClassName)

    val isEnabled: Boolean
        get() = pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    fun setEnabled(enabled: Boolean) {
        pm.setComponentEnabledSetting(
            component,
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }

    /** Écran système de choix de l'application d'accueil, s'il existe sur cet appareil. */
    fun openHomeChooser(context: Context): Boolean = try {
        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/**
 * Ce que sait faire l'appareil. Clairine vise d'abord la Fire TV Stick (Fire OS, basé sur Android) :
 * Amazon y bloque les écrans d'accueil tiers et réserve le micro de la télécommande à Alexa.
 */
class DeviceProfile(context: Context) {
    private val appContext = context.applicationContext
    private val pm = appContext.packageManager

    /** Fire TV (Stick, Cube, téléviseurs Fire TV). */
    val isFireTv: Boolean = pm.hasSystemFeature(FIRE_TV_FEATURE)

    /** Le mode lanceur n'a de sens que hors Fire TV (Amazon impose son écran d'accueil). */
    val launcherModeAvailable: Boolean get() = !isFireTv

    /** Dictée vocale disponible (absente des Fire TV, où le micro sert à Alexa). */
    @Suppress("DEPRECATION") // queryIntentActivities(Intent, ResolveInfoFlags) n'existe qu'à partir d'Android 13.
    val voiceInputAvailable: Boolean =
        pm.queryIntentActivities(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isNotEmpty()

    private val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager

    /** Nom du modèle (« AFTKA » pour une Fire TV Stick 4K Max, par exemple). */
    val modelName: String = Build.MODEL.orEmpty().ifBlank { "Appareil inconnu" }

    /** Mémoire vive totale, en Mo (0 si inconnue). */
    val totalMemoryMb: Long = memoryInfo()?.totalMem?.div(1024L * 1024L) ?: 0L

    /**
     * Appareil peu doté en mémoire (Sticks d'entrée de gamme) : moins de 1,5 Go ou déclaré
     * « faible mémoire » par le système. Le décor y est allégé.
     */
    val isLowMemory: Boolean =
        activityManager?.isLowRamDevice == true || (totalMemoryMb in 1 until LOW_MEMORY_MB)

    /** Le système manque de mémoire en ce moment (profil Intelligent : on coupe les animations). */
    fun memoryPressure(): Boolean = memoryInfo()?.lowMemory == true

    private fun memoryInfo(): ActivityManager.MemoryInfo? =
        activityManager?.let { manager -> ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) } }

    private companion object {
        const val FIRE_TV_FEATURE = "amazon.hardware.fire_tv"
        const val LOW_MEMORY_MB = 1500L
    }
}

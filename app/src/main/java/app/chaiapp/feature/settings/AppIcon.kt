package app.chaiapp.feature.settings

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import app.chaiapp.R

/**
 * Значок приложения на выбор. Каждый это псевдоним [alias] главной активности из манифеста.
 * Имена после выпуска не менять: на них держится ярлык на телефоне. Порядок как в дизайн-коде.
 */
enum class AppIcon(val alias: String, val picture: Int, val title: Int) {
    Cat("IconCat", R.drawable.icon_art_cat, R.string.icon_cat),
    Monkey("IconMonkey", R.drawable.icon_art_monkey, R.string.icon_monkey),
    Turtle("IconTurtle", R.drawable.icon_art_turtle, R.string.icon_turtle),
    Toad("IconToad", R.drawable.icon_art_toad, R.string.icon_toad),
    Elephant("IconElephant", R.drawable.icon_art_elephant, R.string.icon_elephant),
    Rabbit("IconRabbit", R.drawable.icon_art_rabbit, R.string.icon_rabbit),
    Rooster("IconRooster", R.drawable.icon_art_rooster, R.string.icon_rooster),
    Piglet("IconPiglet", R.drawable.icon_art_piglet, R.string.icon_piglet),
}

/** Выбранный значок хранит сам Android: это единственный включённый псевдоним. */
class AppIconSwitch(private val context: Context) {
    private val packages = context.packageManager

    fun component(icon: AppIcon) = ComponentName(context.packageName, "app.chaiapp.${icon.alias}")

    /** Пока ничего не меняли, стоит кот: он включён в манифесте. */
    fun current(): AppIcon = AppIcon.entries.firstOrNull {
        packages.getComponentEnabledSetting(component(it)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    } ?: AppIcon.Cat

    /**
     * Сначала включается новый, потом выключаются остальные: без значка приложение не остаётся ни на миг.
     * Android может при этом закрыть экран приложения, о чём сказано в шторке.
     */
    fun set(icon: AppIcon) {
        if (icon == current()) return
        val states = AppIcon.entries.sortedBy { it != icon }.map {
            component(it) to if (it == icon) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Одним действием: телефон не успеет увидеть два значка
            packages.setComponentEnabledSettings(
                states.map { (component, state) -> PackageManager.ComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP) },
            )
        } else {
            states.forEach { (component, state) -> packages.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP) }
        }
    }
}

package com.obukhow.jaecoo.automatizator.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.view.ViewOutlineProvider
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.PopupWindow
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.obukhow.jaecoo.automatizator.AutomationController
import com.obukhow.jaecoo.automatizator.InterfaceScale
import com.obukhow.jaecoo.automatizator.R
import com.obukhow.jaecoo.automatizator.RunStatus
import com.obukhow.jaecoo.automatizator.Snapshot
import com.obukhow.jaecoo.automatizator.engine.RunEntry
import com.obukhow.jaecoo.automatizator.engine.RunLog
import com.obukhow.jaecoo.automatizator.model.ClimateStart
import com.obukhow.jaecoo.automatizator.model.DriverProfile
import com.obukhow.jaecoo.automatizator.model.DriverProfiles
import com.obukhow.jaecoo.automatizator.model.Compare
import com.obukhow.jaecoo.automatizator.model.LaunchApps
import com.obukhow.jaecoo.automatizator.model.SpeedRule
import com.obukhow.jaecoo.automatizator.model.Rule
import com.obukhow.jaecoo.automatizator.model.RuleCatalog
import com.obukhow.jaecoo.automatizator.model.RuleId
import com.obukhow.jaecoo.automatizator.model.Settings
import com.obukhow.jaecoo.automatizator.ui.theme.AppPalette
import java.text.DateFormat
import kotlin.math.roundToInt
import java.util.Date
import java.util.Locale

class AutomatizatorUi(
    private val activity: AppCompatActivity,
    private val onEdit: ((Settings) -> Settings) -> Unit,
    private val onSelectDriver: (Int) -> Unit,
    private val onSaveSeats: (Int) -> Unit,
    private val onBluetooth: (Int) -> Unit,
    private val onApplyNow: () -> Unit,
    private val onAddDriver: () -> Unit,
    private val onDeleteDriver: (Int) -> Unit,
    private val onRenameDriver: (Int, String) -> Unit,
    private val logs: () -> List<RunEntry>,
    private val onInterfaceScale: () -> Unit,
) {
    private val palette = AppPalette.DARK
    private val rules = linkedMapOf<RuleId, RuleWidgets>()
    private var binding = false
    private var tab = SettingsTab.GENERAL
    private var snapshot: Snapshot? = null
    private var appsRequested = false

    private lateinit var outsideView: TextView
    private lateinit var statusView: TextView
    private lateinit var useTemp: Switch
    private lateinit var remote: Switch
    private lateinit var cooldownValue: TextView
    private lateinit var cutoffValue: TextView
    private lateinit var driverButton: Button
    private lateinit var sensorsOn: Switch
    private lateinit var sensorsSpeed: TextView
    private lateinit var cameraOn: Switch
    private lateinit var cameraSpeed: TextView
    private lateinit var sensorsWithCamera: Switch
    private lateinit var climatePower: Switch
    private lateinit var climateAc: Switch
    private lateinit var climateTempOn: Switch
    private lateinit var climateTempValue: TextView
    private lateinit var climateFanOn: Switch
    private lateinit var climateFanValue: TextView
    private lateinit var panorama: Switch
    private lateinit var appsHost: LinearLayout
    private val pages = linkedMapOf<SettingsTab, View>()
    private val railRows = linkedMapOf<SettingsTab, RailRow>()

    val root: LinearLayout

    init {
        val context = activity
        root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(palette.background)
            setPadding(Widgets.dp(context, 28), Widgets.dp(context, 20), Widgets.dp(context, 28), Widgets.dp(context, 16))
        }
        root.addView(header())

        val limits = gateCard()
        useTemp = limits.useTemp
        remote = limits.remote
        cooldownValue = limits.cooldown
        cutoffValue = limits.cutoff
        val general = columnPage()
        general.addView(limits.root, Widgets.matchWidth(Widgets.dp(context, 12)))
        pages[SettingsTab.GENERAL] = scroll(general)

        val climate = climateStartPage()
        pages[SettingsTab.CLIMATE] = scroll(climate)
        pages[SettingsTab.SEATS] = scroll(ruleList(listOf(
            RuleId.DRIVER_HEAT,
            RuleId.PASSENGER_HEAT,
            RuleId.REAR_LEFT_HEAT,
            RuleId.REAR_RIGHT_HEAT,
            RuleId.DRIVER_VENT,
            RuleId.PASSENGER_VENT,
        )))
        pages[SettingsTab.WHEEL] = scroll(ruleList(listOf(RuleId.WHEEL)))
        pages[SettingsTab.GLASS] = scroll(ruleList(listOf(
            RuleId.WINDSHIELD,
            RuleId.WINDSHIELD_BLOW,
            RuleId.REAR_DEFROST,
        )))
        pages[SettingsTab.PANORAMA] = scroll(panoramaPage())
        pages[SettingsTab.PARKING] = scroll(parkingPage())
        pages[SettingsTab.APPS] = scroll(appsPage())
        pages[SettingsTab.ABOUT] = scroll(aboutPage())

        val content = columnPage()
        pages.values.forEach { page ->
            content.addView(page, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f,
            ))
        }
        val split = Widgets.h(context, Gravity.TOP)
        split.addView(rail(), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 3f).apply {
            marginEnd = Widgets.dp(context, 16)
        })
        split.addView(content, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 7f))
        root.addView(split, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f,
        ).apply { topMargin = Widgets.dp(context, 16) })
        show(SettingsTab.GENERAL)
        loadApps()
    }

    fun bind(next: Snapshot) {
        snapshot = next
        binding = true
        val context = activity
        outsideView.text = when {
            next.outsideC != null -> context.getString(R.string.outside_temp, next.outsideC)
            !next.online -> context.getString(R.string.status_offline)
            else -> context.getString(R.string.outside_unknown)
        }
        statusView.text = context.getString(statusText(next.status))
        statusView.setTextColor(if (next.status == RunStatus.APPLIED) palette.success else palette.secondaryText)

        useTemp.isChecked = next.settings.gates.useOutdoorTemp
        remote.isChecked = next.settings.gates.allowRemoteStart
        cooldownValue.text = minutes(next.settings.gates.cooldownMin)
        cutoffValue.text = minutes(next.settings.gates.cutoffMin)
        sensorsOn.isChecked = next.settings.sensors.enabled
        sensorsSpeed.text = kmh(next.settings.sensors.belowKmh)
        cameraOn.isChecked = next.settings.camera.enabled
        cameraSpeed.text = kmh(next.settings.camera.belowKmh)
        sensorsWithCamera.isChecked = next.settings.sensorsWithCamera
        val climate = next.settings.climateStart
        climatePower.isChecked = climate.power
        climateAc.isChecked = climate.ac
        climateTempOn.isChecked = climate.temperatureOn
        climateTempValue.text = "${climate.temperatureC}°"
        climateFanOn.isChecked = climate.fanOn
        climateFanValue.text = climate.fanLevel.toString()
        panorama.isChecked = next.settings.openPanorama

        val profile = AutomationController.profile(next.settings, next.session.activeDriver)
        driverButton.text = profile.name
        profile.rules.forEach { rule -> rules[rule.id]?.bind(rule) }
        binding = false
    }

    private fun header(): LinearLayout {
        val context = activity
        val row = Widgets.h(context)
        val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(TextView(context).apply {
            text = context.getString(R.string.screen_title)
            textSize = 28f
            setTextColor(palette.primaryText)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        outsideView = TextView(context).apply {
            text = context.getString(R.string.outside_unknown)
            textSize = 14f
            setTextColor(palette.secondaryText)
            setPadding(0, Widgets.dp(context, 4), 0, 0)
        }
        statusView = TextView(context).apply {
            textSize = 14f
            setTextColor(palette.secondaryText)
            setPadding(0, Widgets.dp(context, 2), 0, 0)
        }
        titles.addView(outsideView)
        titles.addView(statusView)
        row.addView(titles, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val density = context.resources.displayMetrics.density
        val comboHeight = Widgets.dp(context, 48)
        val combo = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(palette.button)
                cornerRadius = 24f * density
                setStroke((density).roundToInt().coerceAtLeast(1), palette.outline)
            }
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
        }
        driverButton = Button(context).apply {
            text = "Водитель 1"
            Widgets.stylePillButton(this, ButtonKind.SECONDARY, palette)
            background = RippleDrawable(
                ColorStateList.valueOf(palette.ripple),
                null,
                ColorDrawable(Color.WHITE),
            )
            setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_chevron_down, 0)
            compoundDrawablePadding = Widgets.dp(context, 6)
            compoundDrawableTintList = ColorStateList.valueOf(palette.primaryText)
            setOnClickListener { showDriverMenu() }
        }
        val gear = ImageView(context).apply {
            setImageResource(R.drawable.ic_tab_general)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            imageTintList = ColorStateList.valueOf(palette.primaryText)
            contentDescription = context.getString(R.string.driver_manage)
            background = RippleDrawable(
                ColorStateList.valueOf(palette.ripple),
                null,
                ColorDrawable(Color.WHITE),
            )
            setOnClickListener { showDriverManager() }
        }
        val seam = View(context).apply { setBackgroundColor(palette.outline) }
        combo.addView(driverButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            comboHeight,
        ))
        combo.addView(seam, LinearLayout.LayoutParams(
            (density).roundToInt().coerceAtLeast(1),
            comboHeight,
        ))
        combo.addView(gear, LinearLayout.LayoutParams(comboHeight, comboHeight))
        row.addView(combo, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            comboHeight,
        ).apply { marginEnd = Widgets.dp(context, 12) })
        val apply = Button(context).apply {
            text = context.getString(R.string.apply_now)
            Widgets.stylePillButton(this, ButtonKind.PRIMARY, palette)
            setOnClickListener { onApplyNow() }
        }
        row.addView(apply)
        return row
    }

    private fun interfaceScaleCard(): LinearLayout {
        val context = activity
        val card = Widgets.card(context, palette)
        val row = Widgets.h(context).apply {
            setPadding(0, Widgets.dp(context, 4), 0, Widgets.dp(context, 4))
            setOnClickListener { onInterfaceScale() }
        }
        row.addView(TextView(context).apply {
            text = context.getString(R.string.interface_size)
            textSize = 16f
            setTextColor(palette.primaryText)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(TextView(context).apply {
            text = context.getString(R.string.interface_size_value, InterfaceScale.stored(context))
            textSize = 16f
            setTextColor(palette.accent)
        })
        card.addView(row)
        card.addView(hint(context.getString(R.string.interface_size_hint)))
        return card
    }

    private fun gateCard(): GateWidgets {
        val context = activity
        val wrap = columnPage()
        val card = Widgets.card(context, palette)
        card.addView(Widgets.sectionTitle(context, context.getString(R.string.section_limits), palette))
        val use = switchRow(context.getString(R.string.use_temp)) { checked ->
            if (binding) return@switchRow
            onEdit { it.copy(gates = it.gates.copy(useOutdoorTemp = checked)) }
        }
        val remoteSwitch = switchRow(context.getString(R.string.remote_start)) { checked ->
            if (binding) return@switchRow
            onEdit { it.copy(gates = it.gates.copy(allowRemoteStart = checked)) }
        }
        card.addView(use.first)
        card.addView(hint(context.getString(R.string.use_temp_hint)))
        card.addView(remoteSwitch.first)
        wrap.addView(card, Widgets.matchWidth(Widgets.dp(context, 12)))

        val repeat = Widgets.card(context, palette)
        repeat.addView(Widgets.sectionTitle(context, context.getString(R.string.section_repeat), palette))
        val cooldown = stepper(context.getString(R.string.cooldown), 0, { snapshot?.settings?.gates?.cooldownMin ?: 0 }) { value ->
            onEdit { it.copy(gates = it.gates.copy(cooldownMin = value)) }
        }
        val cutoff = stepper(context.getString(R.string.cutoff), 0, { snapshot?.settings?.gates?.cutoffMin ?: 0 }) { value ->
            onEdit { it.copy(gates = it.gates.copy(cutoffMin = value)) }
        }
        repeat.addView(cooldown.root, Widgets.matchWidth(Widgets.dp(context, 4)))
        repeat.addView(hint(context.getString(R.string.cooldown_hint)))
        repeat.addView(cutoff.root, Widgets.matchWidth(Widgets.dp(context, 4)))
        repeat.addView(hint(context.getString(R.string.cutoff_hint)))
        wrap.addView(repeat)
        return GateWidgets(wrap, use.second, remoteSwitch.second, cooldown.value, cutoff.value)
    }

    private fun parkingPage(): LinearLayout {
        val column = columnPage()
        val sensors = speedCard(R.string.parking_sensors) { settings, rule -> settings.copy(sensors = rule) }
        sensorsOn = sensors.toggle
        sensorsSpeed = sensors.value
        val camera = speedCard(R.string.parking_camera) { settings, rule -> settings.copy(camera = rule) }
        cameraOn = camera.toggle
        cameraSpeed = camera.value
        column.addView(sensors.root, Widgets.matchWidth(Widgets.dp(activity, 12)))
        column.addView(camera.root, Widgets.matchWidth(Widgets.dp(activity, 12)))
        val companion = Widgets.card(activity, palette)
        val row = switchRow(activity.getString(R.string.sensors_with_camera)) { checked ->
            if (binding) return@switchRow
            onEdit { it.copy(sensorsWithCamera = checked) }
        }
        sensorsWithCamera = row.second
        companion.addView(row.first)
        companion.addView(hint(activity.getString(R.string.sensors_with_camera_hint)))
        column.addView(companion)
        return column
    }

    private fun speedCard(title: Int, edit: (Settings, SpeedRule) -> Settings): SpeedWidgets {
        val context = activity
        val card = Widgets.card(context, palette)
        card.addView(TextView(context).apply {
            text = context.getString(title)
            textSize = 17f
            setTextColor(palette.primaryText)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        val block = whenBlock(
            context.getString(R.string.enable_when),
            { checked ->
                if (!binding) onEdit { edit(it, currentSpeed(it, title).copy(enabled = checked)) }
            },
            context.getString(R.string.chip_speed),
            context.getString(R.string.below),
            if (title == R.string.parking_sensors) 10 else 15,
            { currentSpeed(snapshot?.settings, title).belowKmh },
            { kmh(it) },
            SpeedRule.MIN_KMH..SpeedRule.MAX_KMH,
            SpeedRule.STEP_KMH,
        ) { value ->
            onEdit { edit(it, currentSpeed(it, title).copy(belowKmh = value)) }
        }
        card.addView(block.root, Widgets.matchWidth(Widgets.dp(context, 8)))
        card.addView(hint(context.getString(R.string.speed_hint)))
        return SpeedWidgets(card, block.toggle, block.value)
    }

    private fun currentSpeed(settings: Settings?, title: Int): SpeedRule {
        val fallback = if (title == R.string.parking_sensors) SpeedRule(belowKmh = 10) else SpeedRule(belowKmh = 15)
        settings ?: return fallback
        return if (title == R.string.parking_sensors) settings.sensors else settings.camera
    }

    private fun hint(text: String): TextView =
        TextView(activity).apply {
            this.text = text
            textSize = 13f
            setTextColor(palette.secondaryText)
            setPadding(0, Widgets.dp(context, 4), 0, Widgets.dp(context, 4))
        }

    private fun ruleList(ids: List<RuleId>): LinearLayout {
        val column = columnPage()
        ids.forEach { id ->
            val widgets = ruleCard(id)
            rules[id] = widgets
            column.addView(widgets.root, Widgets.matchWidth(Widgets.dp(activity, 10)))
        }
        return column
    }

    private fun rail(): ScrollView {
        val context = activity
        val column = columnPage().apply {
            background = Widgets.rounded(palette.surface, palette.outline, 16f, resources.displayMetrics.density)
            setPadding(Widgets.dp(context, 12), Widgets.dp(context, 12), Widgets.dp(context, 12), Widgets.dp(context, 12))
        }
        SettingsTab.entries.forEachIndexed { index, item ->
            val row = railDestination(item)
            railRows[item] = row
            column.addView(row.root, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                Widgets.dp(context, 52),
            ).apply {
                if (index != SettingsTab.entries.lastIndex) bottomMargin = Widgets.dp(context, 8)
            })
        }
        return ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            addView(column, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
        }
    }

    private fun railDestination(item: SettingsTab): RailRow {
        val context = activity
        val bar = View(context)
        val icon = ImageView(context).apply {
            setImageResource(item.icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
            (drawable?.mutate() as? LayerDrawable)?.getDrawable(0)?.mutate()
        }
        val title = TextView(context).apply {
            text = context.getString(item.title)
            textSize = 16f
            maxLines = 2
            gravity = Gravity.CENTER_VERTICAL
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        val row = Widgets.h(context, Gravity.CENTER_VERTICAL).apply {
            setPadding(Widgets.dp(context, 8), 0, Widgets.dp(context, 12), 0)
            setOnClickListener { show(item) }
            addView(bar, LinearLayout.LayoutParams(Widgets.dp(context, 4), Widgets.dp(context, 34)).apply {
                marginEnd = Widgets.dp(context, 10)
            })
            addView(icon, LinearLayout.LayoutParams(Widgets.dp(context, 26), Widgets.dp(context, 26)).apply {
                marginEnd = Widgets.dp(context, 12)
            })
            addView(title, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        }
        return RailRow(row, bar, icon, title)
    }

    private fun climateStartPage(): LinearLayout {
        val context = activity
        val column = columnPage()
        val card = Widgets.card(context, palette)
        card.addView(Widgets.sectionTitle(context, context.getString(R.string.tab_climate), palette))
        card.addView(hint(context.getString(R.string.climate_start_hint)))
        val power = switchRow(context.getString(R.string.climate_power)) { checked ->
            if (binding) return@switchRow
            onEdit { it.copy(climateStart = it.climateStart.copy(power = checked)) }
        }
        val ac = switchRow(context.getString(R.string.climate_ac)) { checked ->
            if (binding) return@switchRow
            onEdit { it.copy(climateStart = it.climateStart.copy(ac = checked)) }
        }
        climatePower = power.second
        climateAc = ac.second
        card.addView(power.first)
        card.addView(ac.first)
        column.addView(card, Widgets.matchWidth(Widgets.dp(context, 12)))

        val temp = climateValueCard(
            R.string.climate_temp,
            R.string.climate_temp_hint,
            22,
            15..31,
            { snapshot?.settings?.climateStart?.temperatureC ?: 22 },
            { "$it°" },
            { climate, checked -> climate.copy(temperatureOn = checked) },
            { climate, next -> climate.copy(temperatureC = next) },
        )
        climateTempOn = temp.toggle
        climateTempValue = temp.value
        column.addView(temp.root, Widgets.matchWidth(Widgets.dp(context, 12)))

        val fan = climateValueCard(
            R.string.climate_fan,
            R.string.climate_fan_hint,
            3,
            1..7,
            { snapshot?.settings?.climateStart?.fanLevel ?: 3 },
            { it.toString() },
            { climate, checked -> climate.copy(fanOn = checked) },
            { climate, next -> climate.copy(fanLevel = next) },
        )
        climateFanOn = fan.toggle
        climateFanValue = fan.value
        column.addView(fan.root, Widgets.matchWidth(Widgets.dp(context, 12)))
        val recirc = ruleCard(RuleId.RECIRC)
        rules[RuleId.RECIRC] = recirc
        column.addView(recirc.root)
        return column
    }

    private fun climateValueCard(
        title: Int,
        explanation: Int,
        initial: Int,
        range: IntRange,
        read: () -> Int,
        format: (Int) -> String,
        toggle: (ClimateStart, Boolean) -> ClimateStart,
        value: (ClimateStart, Int) -> ClimateStart,
    ): SpeedWidgets {
        val context = activity
        val card = Widgets.card(context, palette)
        val row = switchRow(context.getString(title)) { checked ->
            if (binding) return@switchRow
            onEdit { it.copy(climateStart = toggle(it.climateStart, checked)) }
        }
        card.addView(row.first)
        val step = stepper(context.getString(R.string.climate_set), initial, read, format, range) { next ->
            onEdit { it.copy(climateStart = value(it.climateStart, next)) }
        }
        if (title == R.string.climate_temp) {
            step.root.setPadding(0, Widgets.dp(context, 12), 0, Widgets.dp(context, 12))
        }
        card.addView(step.root, Widgets.matchWidth(Widgets.dp(context, 8)))
        card.addView(hint(context.getString(explanation)))
        return SpeedWidgets(card, row.second, step.value)
    }

    private fun aboutPage(): LinearLayout {
        val context = activity
        val column = columnPage()
        val about = Widgets.card(context, palette)
        about.addView(Widgets.sectionTitle(context, context.getString(R.string.tab_about), palette))
        about.addView(TextView(context).apply {
            text = context.getString(R.string.about_body)
            textSize = 15f
            setTextColor(palette.secondaryText)
            setLineSpacing(0f, 1.25f)
        })
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
        about.addView(TextView(context).apply {
            text = context.getString(R.string.about_version, version)
            textSize = 16f
            setTextColor(palette.primaryText)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(0, Widgets.dp(context, 12), 0, Widgets.dp(context, 12))
        })
        val site = Button(context).apply {
            text = context.getString(R.string.about_site)
            Widgets.stylePillButton(this, ButtonKind.SECONDARY, palette)
            setOnClickListener { openSite() }
        }
        about.addView(site, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ))
        val showLogs = Button(context).apply {
            text = context.getString(R.string.show_logs)
            Widgets.stylePillButton(this, ButtonKind.SECONDARY, palette)
            setOnClickListener { showLogs() }
        }
        about.addView(showLogs, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = Widgets.dp(context, 10) })
        column.addView(about, Widgets.matchWidth(Widgets.dp(context, 12)))

        val thanks = Widgets.card(context, palette)
        thanks.addView(Widgets.sectionTitle(context, context.getString(R.string.thanks_title), palette))
        thanks.addView(hint(context.getString(R.string.thanks_hint)))
        val qr = ImageView(context).apply {
            setImageResource(R.drawable.qr_thanks)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = context.getString(R.string.thanks_title)
            background = GradientDrawable().apply {
                setColor(android.graphics.Color.WHITE)
                cornerRadius = 12f * resources.displayMetrics.density
            }
            val pad = Widgets.dp(context, 10)
            setPadding(pad, pad, pad, pad)
        }
        thanks.addView(qr, LinearLayout.LayoutParams(Widgets.dp(context, 196), Widgets.dp(context, 196)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = Widgets.dp(context, 8)
        })
        column.addView(thanks, Widgets.matchWidth(Widgets.dp(context, 12)))
        column.addView(interfaceScaleCard(), Widgets.matchWidth(Widgets.dp(context, 12)))
        return column
    }

    private fun openSite() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SITE))
        runCatching { activity.startActivity(intent) }
    }

    private fun showLogs() {
        val context = activity
        val entries = logs()
        val message = if (entries.isEmpty()) {
            context.getString(R.string.log_empty)
        } else {
            entries.joinToString("\n\n") { formatRun(it) }
        }
        AlertDialog.Builder(context)
            .setTitle(R.string.logs_title)
            .setMessage(message)
            .setPositiveButton(R.string.log_close, null)
            .show()
    }

    private fun formatRun(entry: RunEntry): String {
        val context = activity
        val whenText = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
            .format(Date(entry.startedAt))
        val temp = entry.outsideC?.let { context.getString(R.string.log_temp, it) }
            ?: context.getString(R.string.log_temp_unknown)
        val names = entry.events.mapNotNull { logName(it) }
        val what = if (names.isEmpty()) {
            context.getString(R.string.log_none)
        } else {
            names.joinToString(", ").replaceFirstChar { char ->
                if (char.isLowerCase()) char.titlecase(Locale.getDefault()) else char.toString()
            }
        }
        val driver = entry.driver.takeIf { it.isNotBlank() }?.let { context.getString(R.string.log_driver, it) }
        return listOfNotNull(whenText, temp, driver, what).joinToString("\n")
    }

    private fun logName(token: String): String? {
        val context = activity
        val plain = when (token) {
            RunLog.CLIMATE -> R.string.log_climate
            RunLog.PANORAMA -> R.string.log_panorama
            RunLog.APPS -> R.string.log_apps
            RunLog.SENSORS -> R.string.log_sensors
            RunLog.CAMERA -> R.string.log_camera
            else -> null
        }
        if (plain != null) return context.getString(plain)
        val parts = token.split(":", limit = 2)
        val id = runCatching { RuleId.valueOf(parts[0]) }.getOrNull() ?: return null
        val level = parts.getOrNull(1)?.toIntOrNull() ?: return null
        val label = context.getString(logLabel(id))
        return if (RuleCatalog.def(id).binary) label else context.getString(R.string.log_with_level, label, level)
    }

    private fun logLabel(id: RuleId): Int = when (id) {
        RuleId.DRIVER_HEAT -> R.string.log_driver_heat
        RuleId.PASSENGER_HEAT -> R.string.log_passenger_heat
        RuleId.REAR_LEFT_HEAT -> R.string.log_rear_left_heat
        RuleId.REAR_RIGHT_HEAT -> R.string.log_rear_right_heat
        RuleId.DRIVER_VENT -> R.string.log_driver_vent
        RuleId.PASSENGER_VENT -> R.string.log_passenger_vent
        RuleId.WHEEL -> R.string.log_wheel
        RuleId.WINDSHIELD -> R.string.log_windshield
        RuleId.WINDSHIELD_BLOW -> R.string.log_windshield_blow
        RuleId.REAR_DEFROST -> R.string.log_rear_defrost
        RuleId.RECIRC -> R.string.log_recirc
    }

    private fun panoramaPage(): LinearLayout {
        val context = activity
        val card = Widgets.card(context, palette)
        card.addView(Widgets.sectionTitle(context, context.getString(R.string.tab_panorama), palette))
        val toggle = switchRow(context.getString(R.string.panorama_open)) { checked ->
            if (binding) return@switchRow
            onEdit { it.copy(openPanorama = checked) }
        }
        panorama = toggle.second
        card.addView(toggle.first)
        card.addView(hint(context.getString(R.string.panorama_hint)))
        return card
    }

    private fun appsPage(): LinearLayout {
        val context = activity
        val column = columnPage()
        val card = Widgets.card(context, palette)
        card.addView(Widgets.sectionTitle(context, context.getString(R.string.tab_apps), palette))
        card.addView(hint(context.getString(R.string.apps_hint)))
        appsHost = columnPage()
        appsHost.addView(TextView(context).apply {
            text = context.getString(R.string.apps_loading)
            textSize = 15f
            setTextColor(palette.secondaryText)
        })
        card.addView(appsHost)
        column.addView(card)
        return column
    }

    private fun loadApps() {
        if (appsRequested) return
        appsRequested = true
        val context = activity
        Thread {
            val manager = context.packageManager
            val installed = manager.getInstalledApplications(0).mapNotNull { info ->
                if (info.packageName == context.packageName) return@mapNotNull null
                if (manager.getLaunchIntentForPackage(info.packageName) == null) return@mapNotNull null
                info.packageName to info.loadLabel(manager).toString()
            }
            val jeplay = installed.firstOrNull { it.first == LaunchApps.JEPLAY }
                ?: (LaunchApps.JEPLAY to "JePlay")
            val choices = listOf(jeplay) + installed
                .filter { it.first != LaunchApps.JEPLAY }
                .sortedBy { it.second.lowercase() }
            context.runOnUiThread {
                if (context.isDestroyed) return@runOnUiThread
                renderApps(choices)
            }
        }.start()
    }

    private fun renderApps(choices: List<Pair<String, String>>) {
        val context = activity
        appsHost.removeAllViews()
        if (choices.isEmpty()) {
            appsHost.addView(TextView(context).apply {
                text = context.getString(R.string.apps_empty)
                textSize = 15f
                setTextColor(palette.secondaryText)
            })
            return
        }
        val selected = snapshot?.settings?.launchPackages?.toSet().orEmpty()
        binding = true
        choices.forEach { (packageName, label) ->
            val row = switchRow(label) { checked ->
                if (binding) return@switchRow
                onEdit { settings ->
                    val next = if (checked) settings.launchPackages + packageName else settings.launchPackages - packageName
                    settings.copy(launchPackages = next.distinct())
                }
            }
            row.second.isChecked = packageName in selected
            appsHost.addView(row.first)
        }
        binding = false
    }

    private fun ruleCard(id: RuleId): RuleWidgets {
        val context = activity
        val spec = RuleCatalog.def(id)
        val card = Widgets.card(context, palette)
        card.addView(TextView(context).apply {
            text = context.getString(titleOf(id))
            textSize = 17f
            setTextColor(palette.primaryText)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        noteOf(id)?.let { card.addView(hint(context.getString(it))) }
        val relation = context.getString(if (spec.compare == Compare.BELOW) R.string.below else R.string.above)
        var setOffActive: (Boolean) -> Unit = {}
        val enabled = whenBlock(
            context.getString(R.string.enable_when),
            { checked ->
                if (binding) return@whenBlock
                setOffActive(checked)
                val slot = snapshot?.session?.activeDriver ?: 1
                onEdit { AutomationController.updateRule(it, slot, id) { rule -> rule.copy(enabled = checked) } }
            },
            context.getString(R.string.chip_temp),
            relation,
            spec.defaultThreshold,
            {
                snapshot?.let {
                    AutomationController.profile(it.settings, it.session.activeDriver)
                        .rules.first { rule -> rule.id == id }.thresholdC
                } ?: spec.defaultThreshold
            },
            { "$it°" },
            -40..50,
            1,
        ) { value ->
            val slot = snapshot?.session?.activeDriver ?: 1
            onEdit { AutomationController.updateRule(it, slot, id) { rule -> rule.copy(thresholdC = value) } }
        }
        val lights = if (!spec.binary) {
            LevelLights(context).apply {
                onPick = { picked ->
                    if (!binding) {
                        val slot = snapshot?.session?.activeDriver ?: 1
                        onEdit { AutomationController.updateRule(it, slot, id) { rule -> rule.copy(level = picked) } }
                    }
                }
            }
        } else {
            null
        }
        if (lights != null) {
            val levelRow = Widgets.h(context)
            levelRow.addView(TextView(context).apply {
                text = context.getString(R.string.level)
                textSize = 15f
                setTextColor(palette.secondaryText)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            levelRow.addView(lights)
            levelRow.addView(View(context), LinearLayout.LayoutParams(0, 0, 1f))
            enabled.root.addView(levelRow, Widgets.matchWidth(0).apply {
                topMargin = Widgets.dp(context, 8)
            })
        }
        card.addView(enabled.root, Widgets.matchWidth(Widgets.dp(context, 16)))
        var rememberedOff = 3
        val offValue = TextView(context).apply {
            text = context.getString(R.string.minutes, 3)
            textSize = 16f
            setTextColor(palette.primaryText)
            gravity = Gravity.CENTER
            minWidth = Widgets.dp(context, 72)
        }
        val readOff = {
            snapshot?.let {
                AutomationController.profile(it.settings, it.session.activeDriver)
                    .rules.first { rule -> rule.id == id }.offAfterMin
            } ?: rememberedOff
        }
        val writeOff = { minutes: Int ->
            val slot = snapshot?.session?.activeDriver ?: 1
            if (minutes > 0) rememberedOff = minutes
            onEdit { AutomationController.updateRule(it, slot, id) { rule -> rule.copy(offAfterMin = minutes) } }
        }
        val offToggle = Switch(context).apply {
            Widgets.applyLargeSwitch(this, palette)
            setOnCheckedChangeListener { _, checked ->
                if (binding) return@setOnCheckedChangeListener
                writeOff(if (checked) rememberedOff.coerceAtLeast(1) else 0)
            }
        }
        val offMinus = smallButton("–") {
            if (!binding) writeOff((readOff() - 1).coerceAtLeast(0))
        }
        val offPlus = smallButton("+") {
            if (!binding) writeOff((readOff() + 1).coerceAtMost(60))
        }
        val offAdjust = Widgets.h(context)
        offAdjust.addView(offMinus)
        offAdjust.addView(offValue)
        offAdjust.addView(offPlus)
        val offLine = Widgets.h(context)
        offLine.addView(TextView(context).apply {
            text = context.getString(R.string.run_for)
            textSize = 16f
            maxLines = 1
            setTextColor(palette.primaryText)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        offLine.addView(offAdjust)
        offLine.addView(offToggle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        })
        val offPanel = groupPanel()
        offPanel.addView(offLine)
        card.addView(offPanel)
        setOffActive = { active ->
            offPanel.alpha = if (active) 1f else 0.38f
            offToggle.isEnabled = active
            offMinus.isEnabled = active
            offPlus.isEnabled = active
        }
        setOffActive(false)
        return RuleWidgets(card, enabled.toggle, enabled.value, offToggle, offValue, lights, setOffActive) { minutes ->
            if (minutes > 0) rememberedOff = minutes
        }
    }

    private fun showDriverMenu() {
        val context = activity
        val drivers = snapshot?.settings?.drivers.orEmpty()
        if (drivers.isEmpty()) return
        val column = columnPage().apply {
            background = Widgets.rounded(palette.surface, palette.outline, 12f, context.resources.displayMetrics.density)
            setPadding(Widgets.dp(context, 8), Widgets.dp(context, 8), Widgets.dp(context, 8), Widgets.dp(context, 8))
        }
        val popup = PopupWindow(column, Widgets.dp(context, 260), LinearLayout.LayoutParams.WRAP_CONTENT, true)
        popup.elevation = 8f * context.resources.displayMetrics.density
        drivers.forEach { driver ->
            val item = TextView(context).apply {
                text = driver.name
                textSize = 16f
                setTextColor(if (driver.slot == snapshot?.session?.activeDriver) palette.accent else palette.primaryText)
                setPadding(Widgets.dp(context, 12), Widgets.dp(context, 12), Widgets.dp(context, 12), Widgets.dp(context, 12))
                setOnClickListener {
                    popup.dismiss()
                    onSelectDriver(driver.slot)
                }
            }
            column.addView(item, Widgets.matchWidth())
        }
        popup.showAsDropDown(driverButton)
    }

    private fun showDriverManager() {
        val context = activity
        val drivers = snapshot?.settings?.drivers.orEmpty()
        if (drivers.isEmpty()) return
        val names = drivers.associate { it.slot to it.name }.toMutableMap()
        var selected = drivers.firstOrNull { it.slot == snapshot?.session?.activeDriver }?.slot ?: drivers.first().slot
        val dialog = AlertDialog.Builder(context).create()
        val density = context.resources.displayMetrics.density
        val railWidth = Widgets.dp(context, 200)
        val stroke = density.roundToInt().coerceAtLeast(1)
        val overlap = stroke + 1
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false
            clipToPadding = false
            val pad = Widgets.dp(context, 16)
            setPadding(pad, pad, pad, pad)
        }
        val rail = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
            translationZ = 1f
            setPadding(0, Widgets.dp(context, 18), 0, 0)
        }
        val page = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = Widgets.rounded(palette.surface, palette.outline, 16f, density)
            val pad = Widgets.dp(context, 16)
            setPadding(pad, pad, pad, pad)
            minimumHeight = Widgets.dp(context, 248)
        }
        val tabs = mutableMapOf<Int, TextView>()
        fun joinedTab(): LayerDrawable {
            val radius = 12f * density
            val body = GradientDrawable().apply {
                setColor(palette.surface)
                setStroke(stroke, palette.outline)
                cornerRadii = floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius)
            }
            val cover = GradientDrawable().apply { setColor(palette.surface) }
            return LayerDrawable(arrayOf(body, cover)).apply {
                setLayerGravity(1, Gravity.END or Gravity.FILL_VERTICAL)
                setLayerWidth(1, stroke + 2)
            }
        }
        fun paintTabs() {
            tabs.forEach { (slot, tab) ->
                val on = slot == selected
                val params = tab.layoutParams as LinearLayout.LayoutParams
                tab.setTextColor(if (on) palette.accent else palette.primaryText)
                tab.background = if (on) joinedTab() else null
                params.width = if (on) railWidth + overlap else LinearLayout.LayoutParams.MATCH_PARENT
                params.marginEnd = if (on) -overlap else Widgets.dp(context, 10)
                tab.layoutParams = params
            }
        }
        fun showPage(driver: DriverProfile) {
            page.removeAllViews()
            val rename = Button(context).apply {
                text = context.getString(R.string.driver_rename)
                Widgets.stylePillButton(this, ButtonKind.SECONDARY, palette)
            }
            val field = EditText(context).apply {
                setText(names[driver.slot] ?: driver.name)
                hint = context.getString(R.string.driver_name)
                textSize = 18f
                setTextColor(palette.primaryText)
                setHintTextColor(palette.secondaryText)
                isSingleLine = true
                visibility = View.GONE
                background = Widgets.rounded(palette.button, palette.outline, 12f, resources.displayMetrics.density)
                val pad = Widgets.dp(context, 12)
                setPadding(pad, pad, pad, pad)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
                fun publish(raw: String) {
                    val typed = raw.trim()
                    if (typed.isEmpty()) return
                    names[driver.slot] = typed
                    tabs[driver.slot]?.text = typed
                    if (driver.slot == snapshot?.session?.activeDriver) driverButton.text = typed
                    onRenameDriver(driver.slot, typed)
                }
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable?) {
                        publish(s?.toString().orEmpty())
                    }
                })
                setOnFocusChangeListener { _, hasFocus ->
                    if (!hasFocus && text?.toString()?.trim().isNullOrEmpty()) {
                        setText("Водитель ${driver.slot}")
                    }
                }
            }
            rename.setOnClickListener {
                field.visibility = View.VISIBLE
                field.requestFocus()
                field.setSelection(field.text?.length ?: 0)
                context.getSystemService(InputMethodManager::class.java)
                    ?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
            }
            val device = Button(context).apply {
                val label = driver.bluetoothName.ifBlank { context.getString(R.string.bt_not_set) }
                text = context.getString(R.string.bt_device) + ": " + label
                Widgets.stylePillButton(this, ButtonKind.SECONDARY, palette)
                setOnClickListener { onBluetooth(driver.slot) }
            }
            val save = Button(context).apply {
                text = context.getString(R.string.driver_save)
                isSingleLine = false
                maxLines = 2
                gravity = Gravity.CENTER
                Widgets.stylePillButton(this, ButtonKind.SECONDARY, palette)
                setOnClickListener { onSaveSeats(driver.slot) }
            }
            page.addView(rename, Widgets.matchWidth())
            page.addView(field, Widgets.matchWidth(0).apply { topMargin = Widgets.dp(context, 8) })
            page.addView(device, Widgets.matchWidth(0).apply { topMargin = Widgets.dp(context, 8) })
            page.addView(save, Widgets.matchWidth(0).apply { topMargin = Widgets.dp(context, 8) })
            if (drivers.size > 1) {
                val delete = Button(context).apply {
                    text = context.getString(R.string.driver_delete)
                    Widgets.stylePillButton(this, ButtonKind.SECONDARY, palette)
                    setOnClickListener {
                        onDeleteDriver(driver.slot)
                        dialog.dismiss()
                    }
                }
                page.addView(delete, Widgets.matchWidth(0).apply { topMargin = Widgets.dp(context, 8) })
            }
        }
        drivers.forEach { driver ->
            val tab = TextView(context).apply {
                text = names[driver.slot]
                textSize = 16f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                val padX = Widgets.dp(context, 12)
                val padY = Widgets.dp(context, 14)
                setPadding(padX, padY, padX, padY)
                setOnClickListener {
                    selected = driver.slot
                    paintTabs()
                    showPage(driver)
                }
            }
            tabs[driver.slot] = tab
            rail.addView(tab, Widgets.matchWidth(Widgets.dp(context, 4)))
        }
        if (drivers.size < DriverProfiles.MAX) {
            val add = Button(context).apply {
                text = context.getString(R.string.driver_add)
                Widgets.stylePillButton(this, ButtonKind.PRIMARY, palette)
                setOnClickListener {
                    onAddDriver()
                    dialog.dismiss()
                }
            }
            rail.addView(add, Widgets.matchWidth(0).apply {
                topMargin = Widgets.dp(context, 8)
                marginEnd = Widgets.dp(context, 10)
            })
        }
        paintTabs()
        showPage(drivers.first { it.slot == selected })
        root.addView(rail, LinearLayout.LayoutParams(railWidth, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(page, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        dialog.setView(root)
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawable(GradientDrawable().apply {
                setColor(palette.surface)
                cornerRadius = 16f * context.resources.displayMetrics.density
            })
            clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
            setLayout(
                (context.resources.displayMetrics.widthPixels * 0.72f).toInt(),
                WindowManager.LayoutParams.WRAP_CONTENT,
            )
        }
    }

    private fun groupPanel(): LinearLayout =
        LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = Widgets.rounded(palette.button, palette.outline, 12f, resources.displayMetrics.density)
            val pad = Widgets.dp(context, 12)
            setPadding(pad, pad, pad, pad)
        }

    private fun whenBlock(
        label: String,
        onToggle: (Boolean) -> Unit,
        chip: String,
        relation: String,
        initial: Int,
        read: () -> Int,
        show: (Int) -> String,
        range: IntRange,
        step: Int,
        onValue: (Int) -> Unit,
    ): WhenWidgets {
        val context = activity
        val toggle = Switch(context).apply {
            Widgets.applyLargeSwitch(this, palette)
            setOnCheckedChangeListener { _, checked -> onToggle(checked) }
        }
        val value = TextView(context).apply {
            text = show(initial)
            textSize = 16f
            setTextColor(palette.primaryText)
            gravity = Gravity.CENTER
            minWidth = Widgets.dp(context, 72)
        }
        val move = { direction: Int ->
            if (!binding) onValue((read() + direction * step).coerceIn(range))
        }
        val adjust = Widgets.h(context)
        adjust.addView(smallButton("–") { move(-1) })
        adjust.addView(value)
        adjust.addView(smallButton("+") { move(1) })
        val line = Widgets.h(context)
        line.addView(TextView(context).apply {
            text = label
            textSize = 16f
            maxLines = 1
            setTextColor(palette.primaryText)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        line.addView(adjust)
        line.addView(toggle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
        })
        val condition = Widgets.h(context).apply {
            setPadding(0, Widgets.dp(context, 8), 0, 0)
        }
        condition.addView(TextView(context).apply {
            text = chip
            textSize = 13f
            maxLines = 1
            setTextColor(palette.secondaryText)
            val padX = Widgets.dp(context, 8)
            val padY = Widgets.dp(context, 3)
            setPadding(padX, padY, padX, padY)
            background = Widgets.rounded(android.graphics.Color.TRANSPARENT, palette.outline, 6f, resources.displayMetrics.density)
        })
        condition.addView(TextView(context).apply {
            text = relation
            textSize = 15f
            maxLines = 1
            setTextColor(palette.secondaryText)
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { marginStart = Widgets.dp(context, 8) })
        val panel = groupPanel()
        panel.addView(line)
        panel.addView(condition)
        return WhenWidgets(panel, toggle, value)
    }

    private fun switchRow(label: String, onChange: (Boolean) -> Unit): Pair<LinearLayout, Switch> {
        val context = activity
        val row = Widgets.h(context).apply {
            setPadding(0, Widgets.dp(context, 8), 0, Widgets.dp(context, 8))
        }
        row.addView(TextView(context).apply {
            text = label
            textSize = 16f
            setTextColor(palette.primaryText)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val toggle = Switch(context).apply {
            Widgets.applyLargeSwitch(this, palette)
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        }
        row.addView(toggle)
        return row to toggle
    }

    private fun stepper(
        label: String,
        initial: Int,
        read: () -> Int,
        format: ((Int) -> String)? = null,
        range: IntRange? = null,
        step: Int? = null,
        chip: String? = null,
        onValue: (Int) -> Unit,
    ): StepperWidgets {
        val context = activity
        val show = format ?: { degreesOrMinutes(label, it) }
        val row = Widgets.h(context)
        val title = TextView(context).apply {
            text = label
            textSize = 15f
            setTextColor(palette.secondaryText)
        }
        val labelBox = Widgets.h(context)
        if (chip != null) {
            labelBox.addView(TextView(context).apply {
                text = chip
                textSize = 13f
                maxLines = 1
                setTextColor(palette.secondaryText)
                val padX = Widgets.dp(context, 8)
                val padY = Widgets.dp(context, 3)
                setPadding(padX, padY, padX, padY)
                background = Widgets.rounded(android.graphics.Color.TRANSPARENT, palette.outline, 6f, resources.displayMetrics.density)
            })
            labelBox.addView(title, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = Widgets.dp(context, 8) })
        } else {
            labelBox.addView(title)
        }
        val value = TextView(context).apply {
            text = show(initial)
            textSize = 16f
            setTextColor(palette.primaryText)
            gravity = Gravity.CENTER
            minWidth = Widgets.dp(context, 72)
        }
        val move = { direction: Int ->
            if (!binding) {
                val next = if (range != null) {
                    (read() + direction * (step ?: 1)).coerceIn(range)
                } else {
                    nudge(label, read(), direction)
                }
                onValue(next)
            }
        }
        val minus = smallButton("–") { move(-1) }
        val plus = smallButton("+") { move(1) }
        row.addView(labelBox, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(minus)
        row.addView(value)
        row.addView(plus)
        return StepperWidgets(row, value, label)
    }

    private fun smallButton(label: String, click: () -> Unit): Button =
        Button(activity).apply {
            text = label
            Widgets.stylePillButton(this, ButtonKind.SECONDARY, palette)
            Widgets.lightWhilePressed(this, palette)
            minimumWidth = Widgets.dp(context, 48)
            setOnClickListener { click() }
        }

    private fun show(next: SettingsTab) {
        tab = next
        pages.forEach { (item, view) ->
            view.visibility = if (item == next) View.VISIBLE else View.GONE
        }
        railRows.forEach { (item, row) -> row.paint(item == next, palette) }
    }

    private fun scroll(child: View): ScrollView =
        ScrollView(activity).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            addView(child)
        }

    private fun columnPage(): LinearLayout =
        LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }

    private fun minutes(value: Int): String =
        if (value == 0) activity.getString(R.string.minutes_off) else activity.getString(R.string.minutes, value)

    private fun kmh(value: Int): String = activity.getString(R.string.kmh, SpeedRule.speed(value))

    private fun degreesOrMinutes(label: String, value: Int): String = when {
        isLimit(label) -> minutes(value)
        label == activity.getString(R.string.climate_fan) -> value.toString()
        else -> "$value°"
    }

    private fun stepOf(label: String): Int = if (isLimit(label)) 5 else 1

    private fun isLimit(label: String): Boolean =
        label == activity.getString(R.string.cooldown) || label == activity.getString(R.string.cutoff)

    private fun nudge(label: String, current: Int, direction: Int): Int {
        val next = current + direction * stepOf(label)
        return when (label) {
            activity.getString(R.string.cooldown), activity.getString(R.string.cutoff) -> next.coerceIn(0, 180)
            activity.getString(R.string.climate_temp) -> next.coerceIn(15, 31)
            activity.getString(R.string.climate_fan) -> next.coerceIn(1, 7)
            else -> next.coerceIn(-40, 50)
        }
    }

    private fun titleOf(id: RuleId): Int = when (id) {
        RuleId.DRIVER_HEAT -> R.string.rule_driver_heat
        RuleId.PASSENGER_HEAT -> R.string.rule_passenger_heat
        RuleId.REAR_LEFT_HEAT -> R.string.rule_rear_left_heat
        RuleId.REAR_RIGHT_HEAT -> R.string.rule_rear_right_heat
        RuleId.DRIVER_VENT -> R.string.rule_driver_vent
        RuleId.PASSENGER_VENT -> R.string.rule_passenger_vent
        RuleId.WHEEL -> R.string.rule_wheel
        RuleId.WINDSHIELD -> R.string.rule_windshield
        RuleId.WINDSHIELD_BLOW -> R.string.rule_windshield_blow
        RuleId.REAR_DEFROST -> R.string.rule_rear_defrost
        RuleId.RECIRC -> R.string.climate_recirc
    }

    private fun noteOf(id: RuleId): Int? = when (id) {
        RuleId.RECIRC -> R.string.rule_recirc_hint
        else -> null
    }

    private fun statusText(status: RunStatus): Int = when (status) {
        RunStatus.OFFLINE -> R.string.status_offline
        RunStatus.WAIT_IGNITION -> R.string.status_wait
        RunStatus.COOLDOWN -> R.string.status_cooldown
        RunStatus.CUTOFF -> R.string.status_cutoff
        RunStatus.NO_TEMP -> R.string.status_no_temp
        RunStatus.APPLIED -> R.string.status_applied
        RunStatus.IDLE -> R.string.status_idle
    }

    private class WhenWidgets(
        val root: LinearLayout,
        val toggle: Switch,
        val value: TextView,
    )

    private class RuleWidgets(
        val root: LinearLayout,
        val toggle: Switch,
        val threshold: TextView,
        val offToggle: Switch,
        val offAfter: TextView,
        val levels: LevelLights?,
        val setOffActive: (Boolean) -> Unit,
        val rememberOff: (Int) -> Unit,
    ) {
        fun bind(rule: Rule) {
            toggle.isChecked = rule.enabled
            threshold.text = "${rule.thresholdC}°"
            rememberOff(rule.offAfterMin)
            offToggle.isChecked = rule.offAfterMin > 0
            offAfter.text = offAfter.context.getString(R.string.minutes, rule.offAfterMin)
            levels?.level = rule.level
            setOffActive(rule.enabled)
        }
    }

    private class SpeedWidgets(
        val root: LinearLayout,
        val toggle: Switch,
        val value: TextView,
    )

    private class GateWidgets(
        val root: LinearLayout,
        val useTemp: Switch,
        val remote: Switch,
        val cooldown: TextView,
        val cutoff: TextView,
    )

    private class StepperWidgets(
        val root: LinearLayout,
        val value: TextView,
        val label: String,
    )

    private class RailRow(
        val root: LinearLayout,
        val bar: View,
        val icon: ImageView,
        val title: TextView,
    ) {
        fun paint(selected: Boolean, palette: AppPalette) {
            val density = root.resources.displayMetrics.density
            root.background = GradientDrawable().apply {
                setColor(if (selected) palette.button else android.graphics.Color.TRANSPARENT)
                cornerRadius = 12f * density
                if (selected) setStroke((density).toInt().coerceAtLeast(1), palette.outline)
            }
            bar.background = GradientDrawable().apply {
                setColor(if (selected) palette.accent else android.graphics.Color.TRANSPARENT)
                cornerRadius = 2f * density
            }
            val tint = if (selected) palette.accent else palette.primaryText
            val layers = icon.drawable as? LayerDrawable
            if (layers != null) {
                icon.imageTintList = null
                layers.getDrawable(0).setTint(tint)
            } else {
                icon.imageTintList = ColorStateList.valueOf(tint)
            }
            title.setTextColor(tint)
        }
    }
}

private enum class SettingsTab(val title: Int, val icon: Int) {
    GENERAL(R.string.tab_general, R.drawable.ic_tab_general),
    CLIMATE(R.string.tab_climate, R.drawable.ic_tab_climate),
    SEATS(R.string.tab_seats, R.drawable.ic_tab_seat),
    WHEEL(R.string.tab_wheel, R.drawable.ic_tab_wheel),
    GLASS(R.string.tab_glass, R.drawable.ic_tab_glass),
    PANORAMA(R.string.tab_panorama, R.drawable.ic_tab_panorama),
    PARKING(R.string.tab_parking, R.drawable.ic_tab_parking),
    APPS(R.string.tab_apps, R.drawable.ic_tab_apps),
    ABOUT(R.string.tab_about, R.drawable.ic_tab_about),
}

private const val SITE = "https://jeplay.ru/automatizator.html"

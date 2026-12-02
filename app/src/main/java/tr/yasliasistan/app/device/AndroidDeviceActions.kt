package tr.yasliasistan.app.device

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import tr.yasliasistan.app.R
import tr.yasliasistan.app.contacts.ContactsPermissionActivity
import tr.yasliasistan.app.contacts.hasContactsPermission
import tr.yasliasistan.app.session.DeviceActions
import tr.yasliasistan.app.session.DeviceResult
import tr.yasliasistan.core.clarify.PhoneEntry
import tr.yasliasistan.core.clarify.PhoneNumbers
import tr.yasliasistan.core.decision.Action
import tr.yasliasistan.core.decision.MessageChannel
import tr.yasliasistan.core.decision.SystemScreen
import tr.yasliasistan.app.accessibility.ScreenActions
import tr.yasliasistan.app.cloud.AppCloud
import tr.yasliasistan.app.privacy.AppConsents
import tr.yasliasistan.core.action.TaskOutcome
import tr.yasliasistan.core.consent.ConsentPurpose
import tr.yasliasistan.core.guide.GuideRecipes
import tr.yasliasistan.core.guide.ModeSwitch
import tr.yasliasistan.core.guide.RouteGoal
import tr.yasliasistan.core.guide.RouteSource
import tr.yasliasistan.core.guide.SettingsRoutes
import tr.yasliasistan.core.guide.SliderAdjust
import tr.yasliasistan.core.llm.CloudRouteAsker
import tr.yasliasistan.core.masking.MaskingSession
import tr.yasliasistan.core.decision.VolumeChange
import tr.yasliasistan.core.log.SafeLog
import tr.yasliasistan.core.masking.ContactName

/**
 * Android side of the G-37 actions, all through standard intents that need no new permission
 * (NFG-68): ACTION_DIAL only fills in the number (the user presses call), ACTION_SENDTO / the
 * WhatsApp chat link only open a new message (the user sends it). The number is read from the
 * address book for the chosen person at this moment only, kept in memory and never logged.
 */
class AndroidDeviceActions(
    context: Context,
    /** G-38: runs a confirmed model plan and reports its one sentence on the main thread; null = no runner. */
    private val plans: ((Action.RunPlan, (String) -> Unit) -> Boolean)? = null,
    /** U-4: masking for route questions (with the address book's names, like the planning layer). */
    private val masking: () -> MaskingSession = { MaskingSession() },
) : DeviceActions {
    private val context = context.applicationContext
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    override fun run(action: Action): DeviceResult = when (action) {
        is Action.CallContact -> withNumber(action.contact) { number ->
            open(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)), R.string.device_dialer_opened)
        }
        is Action.MessageContact -> withNumber(action.contact) { number -> message(number, action.channel) }
        is Action.AdjustVolume -> volume(action.change)
        is Action.OpenSystemScreen ->
            if (action.guide) {
                guide(action.screen)
            } else {
                GuideTask.takeHandover() // G-42: "sen yap" during a brightness guide: the screen itself is opened
                open(Intent(Settings.ACTION_DISPLAY_SETTINGS), R.string.device_screen_opened)
            }
        Action.RequestContactsPermission -> {
            ContactsPermissionActivity.start(context)
            DeviceResult.Done(context.getString(R.string.device_permission_opened))
        }
        is Action.OpenApp -> DeviceResult.Failed(null) // handled by SessionPorts.launch
        is Action.SendPhoto -> DeviceResult.Failed(null) // multi-step: runAsync
        is Action.RunPlan -> DeviceResult.Failed(null) // multi-step: runAsync
    }

    override fun runAsync(action: Action, done: (DeviceResult) -> Unit) {
        when (action) {
            is Action.SendPhoto -> WhatsAppPhotoTask(context).run(action, ::phoneEntries, done)
            // G-38: the layer's closing sentence ("Bitti.", "Durdum.", why it stopped) is said as the result.
            is Action.RunPlan -> if (plans?.invoke(action) { done(DeviceResult.Done(it)) } != true) done(DeviceResult.Failed(null))
            is Action.OpenSystemScreen ->
                if (action.screen == SystemScreen.TEXT_SIZE && !action.guide) textSizeForUser(action, done) else done(run(action))
            else -> done(run(action))
        }
    }

    /**
     * G-41 "Ben yapayım": the Settings recipe is shown step by step from wherever the user is; the
     * assistant opens nothing and touches nothing. Starts after the spoken result so they do not overlap.
     */
    private fun guide(screen: SystemScreen): DeviceResult {
        val finalLine = context.getString(
            if (screen == SystemScreen.TEXT_SIZE) R.string.guide_final_text_size else R.string.guide_final_brightness,
        )
        if (screen == SystemScreen.TEXT_SIZE) {
            main.postDelayed({ GuideTask.start(context, finalLine, ::textSizeGuide) }, GUIDE_START_DELAY_MS)
        } else {
            main.postDelayed(
                { GuideTask.start(context, GuideRecipes.settings(screen), finalLine, key = guideKey(screen), screen = screen) },
                GUIDE_START_DELAY_MS,
            )
        }
        return DeviceResult.Done(context.getString(R.string.guide_start))
    }

    /**
     * U-4 route sources for the text size: saved recipe, else one model question (device + goal, only
     * with cloud consent), else the offline A15 route. Recipes are saved only with the recipe consent.
     */
    private fun textSizeRoutes(asker: CloudRouteAsker) = SettingsRoutes(
        PhoneInfo.current(), asker, GuideMemory.routes,
    ) { AppConsents.isGranted(ConsentPurpose.RECIPE_MEMORY) }

    /** "Ben yapayım" text size (runs on the guide thread: the route question may go to the network). */
    private fun textSizeGuide(): GuideTask.Setup {
        val asker = CloudRouteAsker(AppCloud.client, masking)
        val routes = textSizeRoutes(asker)
        val route = routes.route(RouteGoal.TEXT_SIZE)
        SafeLog.event(TAG, "text size route ${route.source} steps=${route.steps.size}") // codes only
        SafeLog.content(TAG) { "route labels: ${route.labels}" }
        val goal = RouteGoal.TEXT_SIZE
        return GuideTask.Setup(
            route.steps,
            searchWords = if (route.source == RouteSource.OFFLINE) {
                GuideRecipes::searchWord
            } else {
                { step -> if (step.inPackage == GuideRecipes.SETTINGS_PACKAGE) goal.searchWord else null }
            },
            // Last fallback; asks nothing without cloud consent or proxy (CloudRouteAsker checks first).
            stepAsker = { screen -> asker.next(goal, screen) },
            onGoal = { taken -> if (taken != null) routes.saveSuccess(route, taken) },
            key = guideKey(SystemScreen.TEXT_SIZE),
            screen = SystemScreen.TEXT_SIZE,
        )
    }

    /**
     * U-4 "Sen yap" text size: the same route is run by the task runner (each label checked on the
     * live screen, risk gate, step checks) up to the page of the size bar; the user moves the bar.
     * If the route does not get there, the display settings are opened as before.
     */
    private fun textSizeForUser(action: Action.OpenSystemScreen, done: (DeviceResult) -> Unit) {
        val handed = GuideTask.takeHandover() // G-42 (FG-39): "sen yap" during the guide: only the steps left
        val runner = ScreenActions.runner ?: return done(run(action))
        Thread({
            val asker = CloudRouteAsker(AppCloud.client, masking)
            val routes = textSizeRoutes(asker)
            val route = try {
                routes.route(RouteGoal.TEXT_SIZE)
            } catch (e: RuntimeException) {
                null
            }
            if (route == null) {
                main.post { done(run(action)) }
                return@Thread
            }
            SafeLog.event(TAG, "text size task route ${route.source}")
            SafeLog.content(TAG) { "task route labels: ${route.labels}" }
            val goal = SettingsRoutes.goalStep(RouteGoal.TEXT_SIZE).planner as SliderAdjust
            val full = handed?.let { it + route.steps.filter { s -> s.planner is SliderAdjust } } ?: route.steps
            val steps = full.filter { it.planner !is SliderAdjust }
            runner.runTask(steps, switchable = true) { outcome ->
                if (runner.takeGuideSwitch()) {
                    // G-42 (FG-39): "ben yapayım": the guide shows the steps the assistant has not done yet.
                    val left = ModeSwitch.remaining(full, outcome.stepsDone)
                    val finalLine = context.getString(R.string.guide_final_text_size)
                    main.postDelayed({
                        GuideTask.start(context, left, finalLine, key = guideKey(SystemScreen.TEXT_SIZE), screen = SystemScreen.TEXT_SIZE)
                    }, GUIDE_START_DELAY_MS)
                    done(DeviceResult.Done(context.getString(R.string.guide_to_self)))
                    return@runTask
                }
                val reached = outcome is TaskOutcome.Completed && outcome.screen?.let(goal::find) != null
                when {
                    reached -> {
                        routes.saveSuccess(route, route.labels)
                        done(DeviceResult.Done(context.getString(R.string.device_text_size_reached)))
                    }
                    outcome is TaskOutcome.Stopped || outcome is TaskOutcome.Declined || outcome is TaskOutcome.Refused ||
                        outcome is TaskOutcome.HandedOver ->
                        done(outcome.message?.let { DeviceResult.Done(it) } ?: DeviceResult.Failed(null))
                    else -> done(open(Intent(Settings.ACTION_DISPLAY_SETTINGS), R.string.clarify_text_size))
                }
            }
        }, "assistant-route").start()
    }

    private fun message(number: String, channel: MessageChannel): DeviceResult = when (channel) {
        MessageChannel.Sms -> open(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)), R.string.device_message_opened)
        is MessageChannel.WhatsApp -> {
            val digits = PhoneNumbers.forWhatsApp(number)
            if (digits == null) {
                DeviceResult.Failed(null)
            } else {
                val link = Uri.parse("https://api.whatsapp.com/send?phone=$digits")
                open(Intent(Intent.ACTION_VIEW, link).setPackage(channel.app.packageName), R.string.device_message_opened)
            }
        }
    }

    private fun volume(change: VolumeChange): DeviceResult {
        val audio = context.getSystemService(AudioManager::class.java) ?: return DeviceResult.Failed(null)
        val direction = when (change) {
            VolumeChange.UP -> AudioManager.ADJUST_RAISE
            VolumeChange.DOWN -> AudioManager.ADJUST_LOWER
            VolumeChange.SHOW -> AudioManager.ADJUST_SAME
        }
        return try {
            val steps = if (change == VolumeChange.SHOW) 1 else VOLUME_STEPS
            repeat(steps) {
                audio.adjustSuggestedStreamVolume(direction, AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI)
            }
            DeviceResult.Done(context.getString(R.string.device_volume_done))
        } catch (e: SecurityException) {
            // Do Not Disturb can forbid ringer changes.
            SafeLog.event(TAG, "volume change refused", SafeLog.Level.WARN)
            DeviceResult.Failed(null)
        }
    }

    private inline fun withNumber(contact: ContactName, block: (String) -> DeviceResult): DeviceResult {
        val number = PhoneNumbers.pick(phoneEntries(contact)) ?: return DeviceResult.Failed(context.getString(R.string.device_no_number))
        return block(number)
    }

    private fun phoneEntries(contact: ContactName): List<PhoneEntry> {
        if (!hasContactsPermission(context)) return emptyList()
        val projection = arrayOf(Phone.NUMBER, Phone.TYPE, Phone.IS_SUPER_PRIMARY)
        return try {
            context.contentResolver.query(Phone.CONTENT_URI, projection, "${Phone.CONTACT_ID} = ?", arrayOf(contact.id), null)
                ?.use { c ->
                    val numberCol = c.getColumnIndexOrThrow(Phone.NUMBER)
                    val typeCol = c.getColumnIndexOrThrow(Phone.TYPE)
                    val primaryCol = c.getColumnIndexOrThrow(Phone.IS_SUPER_PRIMARY)
                    buildList {
                        while (c.moveToNext()) {
                            val number = c.getString(numberCol) ?: continue
                            add(PhoneEntry(number, c.getInt(typeCol) == Phone.TYPE_MOBILE, c.getInt(primaryCol) != 0))
                        }
                    }
                } ?: emptyList()
        } catch (e: SecurityException) {
            SafeLog.event(TAG, "number read refused", SafeLog.Level.WARN)
            emptyList()
        }
    }

    private fun open(intent: Intent, doneText: Int): DeviceResult = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        DeviceResult.Done(context.getString(doneText))
    } catch (e: ActivityNotFoundException) {
        SafeLog.event(TAG, "no app for device action", SafeLog.Level.WARN)
        DeviceResult.Failed(null)
    } catch (e: SecurityException) {
        SafeLog.event(TAG, "device action not allowed", SafeLog.Level.WARN)
        DeviceResult.Failed(null)
    }

    /** G-42 (FG-35): built-in task name for the guide's detail level (no personal data). */
    private fun guideKey(screen: SystemScreen) = "settings_${screen.name.lowercase()}"

    private companion object {
        const val TAG = "DeviceAction"

        /** The start sentence is said first; then the first step (as in the photo guide). */
        const val GUIDE_START_DELAY_MS = 4_000L

        /** Volume keys pressed per "sesi aç / kıs" command; the system panel shows the result. */
        const val VOLUME_STEPS = 2
    }
}

/*
 * SettingsFragment.kt
 * Implements the SettingsFragment fragment
 * A SettingsFragment displays the user accessible settings of the app
 *
 * This file is part of
 * VOXSCRIBE - Offline Voice-Input Keyboard for Android
 *
 * Copyright (c) 2026 - Y20K.org
 * Licensed under the MIT-License
 * http://opensource.org/licenses/MIT
 */


package org.y20k.voxscribe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.preference.ListPreference
import androidx.preference.Preference
import androidx.preference.PreferenceCategory
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.DynamicColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.y20k.voxscribe.helpers.AppThemeHelper
import org.y20k.voxscribe.helpers.DictionaryHelper
import org.y20k.voxscribe.helpers.ModelHelper
import org.y20k.voxscribe.helpers.NpuModelHelper
import org.y20k.voxscribe.helpers.PreferencesHelper
import java.util.Locale


/* Access flags for files the app may also hand to other apps for editing */
private const val READ_WRITE_FLAGS: Int = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION


/*
 * SettingsFragment class
 */
class SettingsFragment: PreferenceFragmentCompat () {

    /* The model file preference — its summary reflects the currently picked model */
    private lateinit var modelFilePreference: Preference

    /* The dictionary file preference — its summary shows the currently picked dictionary or what is wrong with it */
    private lateinit var dictionaryFilePreference: Preference

    /* The NPU model package preference — its summary reflects whether a complete package is installed */
    private lateinit var npuModelPreference: Preference

    /* The warning banner (hosted in the activity layout) shown when no usable model is selected */
    private var warningBanner: View? = null
    private var warningText: TextView? = null
    private var warningButton: MaterialButton? = null

    /* Launches the Storage Access Framework picker for the Whisper model file */
    private val modelPickerLauncher: ActivityResultLauncher<Array<String>> =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) onModelPicked(uri)
        }

    /* Launches the Storage Access Framework picker for the dictionary file */
    private val dictionaryPickerLauncher: ActivityResultLauncher<Array<String>> =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) onDictionaryPicked(uri)
        }

    /* Launches the Storage Access Framework tree picker for the NPU model package folder */
    private val npuTreePickerLauncher: ActivityResultLauncher<Uri?> =
        registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) onNpuModelPicked(uri)
        }

    /* Overrides onCreatePreferences from PreferenceFragmentCompat */
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        val context = preferenceManager.context
        val screen = preferenceManager.createPreferenceScreen(context)

        // category: general
        val generalCategory = PreferenceCategory(context).apply {
            title = getString(R.string.pref_general_category_title)
        }
        screen.addPreference(generalCategory)

        // theme picker: light / dark / follow-system; MainActivity's preference listener applies the chosen theme
        val themeSelection: ListPreference = ListPreference(context).apply {
            title = getString(R.string.pref_theme_selection_title)
            setIcon(R.drawable.ic_smartphone_24dp)
            key = Keys.PREF_THEME_SELECTION
            summary = "${getString(R.string.pref_theme_selection_summary)} ${PreferencesHelper.getCurrentTheme(context)}"
            entries = arrayOf(getString(R.string.pref_theme_selection_mode_device_default), getString(R.string.pref_theme_selection_mode_light), getString(R.string.pref_theme_selection_mode_dark))
            entryValues = arrayOf(Keys.STATE_THEME_FOLLOW_SYSTEM, Keys.STATE_THEME_LIGHT_MODE, Keys.STATE_THEME_DARK_MODE)
            setDefaultValue(Keys.STATE_THEME_FOLLOW_SYSTEM)
            setOnPreferenceChangeListener { _, newValue ->
                // reflect the new choice in the summary; MainActivity's preference listener applies the theme
                val index: Int = entryValues.indexOf(newValue)
                summary = "${getString(R.string.pref_theme_selection_summary)} ${entries[index]}"
                true
            }
        }
        generalCategory.addPreference(themeSelection)

        // dynamic colors toggle: turns "Dynamic Colors" on / off (Android 12+ only)
        val enableDynamicColors: SwitchPreferenceCompat = SwitchPreferenceCompat(context).apply {
            title = getString(R.string.pref_dynamic_colors_title)
            setIcon(R.drawable.ic_color_palette_24)
            key = Keys.PREF_DYNAMIC_COLORS
            summaryOn = getString(R.string.pref_dynamic_colors_summary_enabled)
            summaryOff = getString(R.string.pref_dynamic_colors_summary_disabled)
            isVisible = DynamicColors.isDynamicColorAvailable()
            setDefaultValue(PreferencesHelper.loadDynamicColorsEnabled())
            setOnPreferenceChangeListener { _, newValue ->
                // the change listener runs before the framework persists, so store the new value first — setupDynamicColors reads it back
                PreferencesHelper.saveDynamicColorsEnabled(newValue as Boolean)
                AppThemeHelper.setupDynamicColors(requireActivity().application)
                requireActivity().recreate()
                true
            }
        }
        generalCategory.addPreference(enableDynamicColors)

        // panel gestures toggle: turns cursor swipe and double tap on / off — its summary doubles as their documentation
        val enablePanelGestures: SwitchPreferenceCompat = SwitchPreferenceCompat(context).apply {
            title = getString(R.string.pref_panel_gestures_title)
            setIcon(R.drawable.ic_swipe_24)
            key = Keys.PREF_PANEL_GESTURES
            summaryOn = getString(R.string.pref_panel_gestures_summary_enabled)
            summaryOff = getString(R.string.pref_panel_gestures_summary_disabled)
            setDefaultValue(Keys.DEFAULT_PANEL_GESTURES)
        }
        generalCategory.addPreference(enablePanelGestures)

        // double tap mode toggle: keyboard-style Enter key (on) vs line break in multi-line fields only (off, the default)
        val enableDoubleTapEnterKey: SwitchPreferenceCompat = SwitchPreferenceCompat(context).apply {
            title = getString(R.string.pref_double_tap_enter_key_title)
            setIcon(R.drawable.ic_touch_double_24)
            key = Keys.PREF_DOUBLE_TAP_ENTER_KEY
            summaryOn = getString(R.string.pref_double_tap_enter_key_summary_enabled)
            summaryOff = getString(R.string.pref_double_tap_enter_key_summary_disabled)
            setDefaultValue(Keys.DEFAULT_DOUBLE_TAP_ENTER_KEY)
        }
        generalCategory.addPreference(enableDoubleTapEnterKey)

        // double tap mode is usable only while the panel gestures are on
        enableDoubleTapEnterKey.isEnabled = enablePanelGestures.isChecked
        enablePanelGestures.setOnPreferenceChangeListener { _, newValue ->
            enableDoubleTapEnterKey.isEnabled = newValue as Boolean
            true
        }

        // category: speech recognition
        val speechCategory = PreferenceCategory(context).apply {
            title = getString(R.string.pref_speech_recognition_category_title)
        }
        screen.addPreference(speechCategory)

        // mode toggle: automatic detection (on) vs two favourite languages (off, the default)
        val autoDetectSwitch = SwitchPreferenceCompat(context).apply {
            key = Keys.PREF_AUTO_DETECT_LANGUAGE
            title = getString(R.string.pref_auto_detect_language_title)
            setIcon(R.drawable.ic_robot_24)
            summary = getString(R.string.pref_auto_detect_language_summary)
            setDefaultValue(Keys.DEFAULT_AUTO_DETECT_LANGUAGE)
        }
        speechCategory.addPreference(autoDetectSwitch)

        // language pickers: values are the curated codes from Keys, names derived via Locale
        val languageCodes = Keys.SUPPORTED_LANGUAGE_CODES.toTypedArray()
        val languageNames = Keys.SUPPORTED_LANGUAGE_CODES.map { code ->
            Locale.forLanguageTag(code).displayLanguage.replaceFirstChar { it.uppercase() }
        }.toTypedArray()

        val languageOne = ListPreference(context).apply {
            key = Keys.PREF_LANGUAGE_ONE
            title = getString(R.string.pref_language_one_title)
            setIcon(R.drawable.ic_flag_circle_24)
            entries = languageNames
            entryValues = languageCodes
            setDefaultValue(Keys.DEFAULT_LANGUAGE_ONE)
            summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
        }
        speechCategory.addPreference(languageOne)

        val languageTwo = ListPreference(context).apply {
            key = Keys.PREF_LANGUAGE_TWO
            title = getString(R.string.pref_language_two_title)
            setIcon(R.drawable.ic_flag_circle_filled_24)
            entries = languageNames
            entryValues = languageCodes
            setDefaultValue(Keys.DEFAULT_LANGUAGE_TWO)
            summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
        }
        speechCategory.addPreference(languageTwo)

        // language pickers are usable only in favourite-languages mode (switch off)
        val setLanguagePickersEnabled = { autoDetect: Boolean ->
            languageOne.isEnabled = !autoDetect
            languageTwo.isEnabled = !autoDetect
        }
        setLanguagePickersEnabled(autoDetectSwitch.isChecked)
        autoDetectSwitch.setOnPreferenceChangeListener { _, newValue ->
            setLanguagePickersEnabled(newValue as Boolean)
            true
        }

        // category: model
        val modelCategory = PreferenceCategory(context).apply {
            title = getString(R.string.pref_model_category_title)
        }
        screen.addPreference(modelCategory)

        // whether the NPU engine is the active one right now — decides which engine-specific rows show
        val npuActive: Boolean = NpuBridge.available && PreferencesHelper.loadNpuEngineEnabled()

        // transcription engine picker (the main toggle, kept first): CPU (whisper.cpp) or the Qualcomm
        // Hexagon NPU. The summary provider shows the current choice so the active engine is visible at
        // a glance; the whole row only shows where the engine library is available on this architecture
        val engineSelection: ListPreference = ListPreference(context).apply {
            title = getString(R.string.pref_engine_title)
            setIcon(R.drawable.ic_smartphone_24dp)
            key = Keys.PREF_NPU_ENGINE
            entries = arrayOf(getString(R.string.pref_engine_cpu), getString(R.string.pref_engine_npu))
            entryValues = arrayOf(Keys.STATE_NPU_ENGINE_CPU, Keys.STATE_NPU_ENGINE_NPU)
            setDefaultValue(Keys.DEFAULT_NPU_ENGINE)
            summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
            isVisible = NpuBridge.available
            setOnPreferenceChangeListener { _, newValue ->
                val npuOn: Boolean = NpuBridge.available && newValue == Keys.STATE_NPU_ENGINE_NPU
                // show only the rows belonging to the engine just selected
                modelFilePreference.isVisible = !npuOn
                findPreference<ListPreference>(Keys.PREF_NPU_VARIANT)?.isVisible = npuOn
                npuModelPreference.isVisible = npuOn
                // re-evaluate the warning banner — switching engines changes which model gates it;
                // the just-chosen engine is passed explicitly, the listener runs before the new value is persisted
                refreshModelState(npuOn)
                true
            }
        }
        modelCategory.addPreference(engineSelection)

        // CPU model file picker (only relevant while the CPU engine is active): launches SAF, persists the read grant
        modelFilePreference = Preference(context).apply {
            title = getString(R.string.pref_model_file_title)
            setIcon(R.drawable.ic_file_24)
            isPersistent = false
            isVisible = !npuActive
            setOnPreferenceClickListener {
                modelPickerLauncher.launch(arrayOf("*/*"))
                true
            }
        }
        modelCategory.addPreference(modelFilePreference)
        updateModelSummary()

        // NPU model variant (only relevant while the NPU engine is active): small (w8a16) or turbo (fp16)
        val npuVariant: ListPreference = ListPreference(context).apply {
            title = getString(R.string.pref_npu_variant_title)
            setIcon(R.drawable.ic_smartphone_24dp)
            key = Keys.PREF_NPU_VARIANT
            entries = arrayOf(getString(R.string.pref_npu_variant_small), getString(R.string.pref_npu_variant_turbo))
            entryValues = arrayOf(Keys.NPU_VARIANT_SMALL, Keys.NPU_VARIANT_TURBO)
            setDefaultValue(Keys.DEFAULT_NPU_VARIANT)
            isVisible = npuActive
            summaryProvider = ListPreference.SimpleSummaryProvider.getInstance()
        }
        modelCategory.addPreference(npuVariant)

        // NPU model package installer (only relevant while the NPU engine is active): picks the package
        // folder and copies its four files into the app dir
        npuModelPreference = Preference(context).apply {
            title = getString(R.string.pref_npu_model_title)
            setIcon(R.drawable.ic_file_24)
            isPersistent = false
            isVisible = npuActive
            setOnPreferenceClickListener {
                npuTreePickerLauncher.launch(null)
                true
            }
        }
        modelCategory.addPreference(npuModelPreference)
        updateNpuModelSummary()

        // info action: download guidance (applies to both engines)
        val modelInfo = Preference(context).apply {
            title = getString(R.string.pref_model_info_title)
            summary = getString(R.string.pref_model_info_summary)
            setIcon(R.drawable.ic_dialog_24)
            isPersistent = false
            setOnPreferenceClickListener {
                showModelInfoDialog()
                true
            }
        }
        modelCategory.addPreference(modelInfo)

        // category: dictionary
        val dictionaryCategory = PreferenceCategory(context).apply {
            title = getString(R.string.pref_dictionary_category_title)
        }
        screen.addPreference(dictionaryCategory)

        // dictionary file picker: launches SAF, persists the access grant, stores URI + display name — with a file selected it offers to replace or remove it
        dictionaryFilePreference = Preference(context).apply {
            title = getString(R.string.pref_dictionary_file_title)
            setIcon(R.drawable.ic_dictionary_24)
            isPersistent = false
            setOnPreferenceClickListener {
                if (PreferencesHelper.loadDictionaryUri().isEmpty()) {
                    dictionaryPickerLauncher.launch(arrayOf("*/*"))
                } else {
                    showDictionaryDialog()
                }
                true
            }
        }
        dictionaryCategory.addPreference(dictionaryFilePreference)
        updateDictionarySummary()

        // A future "Post-processing" category (V2 seam) slots in here, below the
        // speech-recognition category — see PROJECT_BRIEF "Future work". Not built in V1.

        // category: setup — enable Voxscribe and switch to it
        val setupCategory = PreferenceCategory(context).apply {
            title = getString(R.string.pref_setup_category_title)
        }
        screen.addPreference(setupCategory)

        // enable keyboard: opens the system on-screen keyboard settings so the user can turn Voxscribe on
        val enableKeyboard = Preference(context).apply {
            title = getString(R.string.pref_enable_keyboard_title)
            summary = getString(R.string.pref_enable_keyboard_summary)
            setIcon(R.drawable.ic_settings_24)
            isPersistent = false
            setOnPreferenceClickListener {
                runCatching { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
                true
            }
        }
        setupCategory.addPreference(enableKeyboard)

        // switch keyboard: shows the system input-method picker to select Voxscribe as the active keyboard
        val switchKeyboard = Preference(context).apply {
            title = getString(R.string.pref_switch_keyboard_title)
            summary = getString(R.string.pref_switch_keyboard_summary)
            setIcon(R.drawable.ic_keyboard_24)
            isPersistent = false
            setOnPreferenceClickListener {
                val inputMethodManager =
                    requireContext().getSystemService(InputMethodManager::class.java)
                inputMethodManager?.showInputMethodPicker()
                true
            }
        }
        setupCategory.addPreference(switchKeyboard)

        // microphone permission: opens this app's system settings page (App info → Permissions) so the user
        // can grant RECORD_AUDIO — the same target the input-panel trampoline uses on a permanent denial
        val microphonePermission = Preference(context).apply {
            title = getString(R.string.pref_microphone_permission_title)
            summary = getString(R.string.pref_microphone_permission_summary)
            setIcon(R.drawable.ic_mic_24)
            isPersistent = false
            setOnPreferenceClickListener {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().packageName, null)
                )
                runCatching { startActivity(intent) }
                true
            }
        }
        setupCategory.addPreference(microphonePermission)

        // category: about
        val aboutCategory = PreferenceCategory(context).apply {
            title = getString(R.string.pref_about_category_title)
        }
        screen.addPreference(aboutCategory)

        // app version: tap the row to copy the version string to the clipboard
        val appVersion = Preference(context).apply {
            title = getString(R.string.pref_app_version_title)
            setIcon(R.drawable.ic_info_24)
            summary = "${getString(R.string.pref_app_version_summary)} ${getAppVersion()} (${getString(R.string.app_version_name)})"
            setOnPreferenceClickListener {
                val clipData: ClipData = ClipData.newPlainText(getString(R.string.pref_app_version_title), summary)
                val clipboardManager: ClipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboardManager.setPrimaryClip(clipData)
                // Android 13+ shows its own copy confirmation, so only toast on older versions
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, R.string.toast_message_copied_to_clipboard, Toast.LENGTH_LONG).show()
                }
                true
            }
        }
        aboutCategory.addPreference(appVersion)


        preferenceScreen = screen
    }

    /* Overrides onViewCreated — caches the activity's warning-banner views and wires its action button */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val activity = requireActivity()
        warningBanner = activity.findViewById(R.id.model_warning_banner)
        warningText = activity.findViewById(R.id.model_warning_text)
        warningButton = activity.findViewById(R.id.model_warning_button)
        // the banner's action follows the active engine: install the NPU package or pick a CPU model file
        warningButton?.setOnClickListener {
            if (NpuBridge.available && PreferencesHelper.loadNpuEngineEnabled()) {
                npuTreePickerLauncher.launch(null)
            } else {
                modelPickerLauncher.launch(arrayOf("*/*"))
            }
        }
    }

    /* Overrides onDestroyView — drops references to the activity's banner views */
    override fun onDestroyView() {
        warningBanner = null
        warningText = null
        warningButton = null
        super.onDestroyView()
    }

    /* Re-checks model and dictionary whenever settings become visible — surfaces a file changed, deleted or moved behind the app's back */
    override fun onResume() {
        super.onResume()
        refreshModelState()
        refreshDictionaryState()
    }

    /* Checks the stored model off the main thread and updates the warning banner with the result.
       npuEngineEnabled defaults to the persisted engine setting; the engine picker passes the
       just-chosen value explicitly, because its change listener runs before that value is persisted */
    private fun refreshModelState(npuEngineEnabled: Boolean = PreferencesHelper.loadNpuEngineEnabled() && NpuBridge.available) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            // with the NPU engine selected the CPU model file is irrelevant — gate on the installed package instead
            val state: ModelHelper.ModelState = if (npuEngineEnabled) {
                if (NpuModelHelper.installState(context) == NpuModelHelper.InstallState.INSTALLED) {
                    ModelHelper.ModelState.VALID
                } else {
                    ModelHelper.ModelState.NOT_SELECTED
                }
            } else {
                withContext(Dispatchers.IO) { ModelHelper.checkModel(context) }
            }
            applyModelState(state, npuEngineEnabled)
        }
    }

    /* Shows or hides the warning banner and sets a message matching the model's problem;
       with the NPU engine selected, the missing-package case gets its own message and button */
    private fun applyModelState(state: ModelHelper.ModelState, npuEngineEnabled: Boolean) {
        val message: Int? = if (npuEngineEnabled && state == ModelHelper.ModelState.NOT_SELECTED) {
            R.string.banner_npu_package_missing
        } else when (state) {
            ModelHelper.ModelState.VALID -> null
            ModelHelper.ModelState.NOT_SELECTED -> R.string.banner_model_missing
            ModelHelper.ModelState.UNREADABLE -> R.string.banner_model_unreadable
            ModelHelper.ModelState.INVALID_FORMAT -> R.string.banner_model_invalid
        }
        warningBanner?.visibility = if (message != null) View.VISIBLE else View.GONE
        if (message != null) warningText?.setText(message)
        warningButton?.setText(if (npuEngineEnabled) R.string.banner_npu_install_button else R.string.banner_model_choose_button)
        // keep the model-file summary honest on re-entry: a stored-but-unusable model (e.g. its file was deleted) must not keep showing its name
        when (state) {
            ModelHelper.ModelState.UNREADABLE, ModelHelper.ModelState.INVALID_FORMAT ->
                modelFilePreference.summary = getString(R.string.pref_model_file_summary_invalid)
            else -> updateModelSummary()
        }
    }

    /* Checks the stored dictionary off the main thread and updates its summary with the result */
    private fun refreshDictionaryState() {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val dictionary: DictionaryHelper.Dictionary = withContext(Dispatchers.IO) { DictionaryHelper.readDictionary(context) }
            applyDictionaryState(dictionary)
        }
    }

    /* Shows the dictionary's name and number of entries (plus a note if not all are used), or the reason why it can't be used */
    private fun applyDictionaryState(dictionary: DictionaryHelper.Dictionary) {
        when (dictionary.state) {
            DictionaryHelper.DictionaryState.NOT_SELECTED -> updateDictionarySummary()
            DictionaryHelper.DictionaryState.VALID -> {
                val count: Int = dictionary.entryCount
                val usedCount: Int = dictionary.entries.size
                val nameAndCount: String = resources.getQuantityString(
                    R.plurals.pref_dictionary_file_summary_entries, count, PreferencesHelper.loadDictionaryDisplayName(), count
                )
                dictionaryFilePreference.summary = if (usedCount < count) {
                    "$nameAndCount\n${resources.getQuantityString(R.plurals.pref_dictionary_file_summary_partly_used, usedCount, usedCount)}"
                } else {
                    nameAndCount
                }
            }
            else -> dictionaryFilePreference.summary = getDictionaryFaultMessage(dictionary)
        }
    }

    /* Returns the message for a dictionary that can't be used (empty string if there is nothing wrong with it) */
    private fun getDictionaryFaultMessage(dictionary: DictionaryHelper.Dictionary): String {
        return when (dictionary.state) {
            DictionaryHelper.DictionaryState.VALID, DictionaryHelper.DictionaryState.NOT_SELECTED -> ""
            DictionaryHelper.DictionaryState.UNREADABLE -> getString(R.string.dictionary_fault_unreadable)
            DictionaryHelper.DictionaryState.NOT_TEXT -> getString(R.string.dictionary_fault_not_text)
            DictionaryHelper.DictionaryState.EMPTY -> getString(R.string.dictionary_fault_empty)
            DictionaryHelper.DictionaryState.ENTRY_TOO_LONG ->
                getString(R.string.dictionary_fault_entry_too_long, dictionary.lineNumber, Keys.MAX_DICTIONARY_ENTRY_LENGTH)
            DictionaryHelper.DictionaryState.TOO_LARGE ->
                getString(R.string.dictionary_fault_too_large, Keys.MAX_DICTIONARY_FILE_BYTES / 1024)
        }
    }

    /* Shows a dialog with Whisper model download guidance */
    private fun showModelInfoDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.model_info_dialog_title)
            .setMessage(R.string.model_info_dialog_message)
            .setPositiveButton(R.string.model_info_open_button) { _, _ ->
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(getString(R.string.model_info_url)))
                runCatching { startActivity(intent) }
            }
            .setNegativeButton(R.string.dialog_button_close, null)
            .show()
    }

    /* Shows a dialog that offers to edit, replace or remove the selected dictionary */
    private fun showDictionaryDialog() {
        val actions: Array<String> = arrayOf(
            getString(R.string.dictionary_dialog_edit),
            getString(R.string.dictionary_dialog_choose_file),
            getString(R.string.dictionary_dialog_remove)
        )
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.pref_dictionary_file_title)
            .setItems(actions) { _, index ->
                when (index) {
                    0 -> editDictionary()
                    1 -> dictionaryPickerLauncher.launch(arrayOf("*/*"))
                    else -> removeDictionary()
                }
            }
            .setNegativeButton(R.string.dialog_button_close, null)
            .show()
    }

    /* Handles a model file picked via SAF: validates it off the main thread, then either stores it or rejects it (keeping the previous model) */
    private fun onModelPicked(uri: Uri) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val state: ModelHelper.ModelState = withContext(Dispatchers.IO) { ModelHelper.checkModel(context, uri) }
            if (state == ModelHelper.ModelState.VALID) {
                storeModel(uri)
            } else {
                // a non-model file is never saved — the previously selected model (if any) stays put
                Toast.makeText(context, R.string.toast_model_invalid, Toast.LENGTH_SHORT).show()
            }
            refreshModelState()
        }
    }

    /* Persists read access to a validated model file and stores its URI + display name */
    private fun storeModel(uri: Uri) {
        replaceFileAccess(PreferencesHelper.loadModelUri(), uri)
        val displayName = queryDisplayName(uri) ?: uri.lastPathSegment.orEmpty()
        PreferencesHelper.saveModel(uri.toString(), displayName)
        updateModelSummary()
    }

    /* Handles an NPU model folder picked via SAF: copies the package files into the app dir (the ONNX
       wrappers need real filesystem paths), then refreshes the summary — blocking I/O runs off the main thread */
    private fun onNpuModelPicked(uri: Uri) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val installed: Boolean = NpuModelHelper.installFromTree(context, uri)
            Toast.makeText(
                context,
                if (installed) R.string.toast_npu_model_installed else R.string.toast_npu_model_incomplete,
                Toast.LENGTH_LONG
            ).show()
            updateNpuModelSummary()
            // the banner gates on the installed package while the NPU engine is selected — re-check it now
            refreshModelState()
        }
    }

    /* Reflects the NPU package install state on the preference summary */
    private fun updateNpuModelSummary() {
        if (!::npuModelPreference.isInitialized) return
        val installed: Boolean = NpuModelHelper.installState(requireContext().applicationContext) == NpuModelHelper.InstallState.INSTALLED
        npuModelPreference.summary = getString(
            if (installed) R.string.pref_npu_model_summary_installed else R.string.pref_npu_model_summary_missing
        )
    }

    /* Handles a dictionary file picked via SAF: checks it off the main thread, then either stores it or rejects it (keeping the previous dictionary) */
    private fun onDictionaryPicked(uri: Uri) {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val dictionary: DictionaryHelper.Dictionary = withContext(Dispatchers.IO) { DictionaryHelper.readDictionary(context, uri) }
            if (dictionary.state == DictionaryHelper.DictionaryState.VALID) {
                storeDictionary(uri)
            } else {
                // a faulty file is never saved — the previously selected dictionary (if any) stays put
                Toast.makeText(context, getDictionaryFaultMessage(dictionary), Toast.LENGTH_LONG).show()
            }
            refreshDictionaryState()
        }
    }

    /* Persists access to a checked dictionary file and stores its URI + display name */
    private fun storeDictionary(uri: Uri) {
        replaceFileAccess(PreferencesHelper.loadDictionaryUri(), uri, withWriteAccess = true)
        val displayName = queryDisplayName(uri) ?: uri.lastPathSegment.orEmpty()
        PreferencesHelper.saveDictionary(uri.toString(), displayName)
        updateDictionarySummary()
    }

    /* Opens the selected dictionary file in a text editor, also a faulty one — onResume picks up the changes */
    private fun editDictionary() {
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val dictionary: DictionaryHelper.Dictionary = withContext(Dispatchers.IO) { DictionaryHelper.readDictionary(context) }
            if (dictionary.state == DictionaryHelper.DictionaryState.UNREADABLE) {
                applyDictionaryState(dictionary)
                Toast.makeText(context, getDictionaryFaultMessage(dictionary), Toast.LENGTH_LONG).show()
            } else if (!openInEditor(Uri.parse(PreferencesHelper.loadDictionaryUri()))) {
                Toast.makeText(context, R.string.toast_dictionary_no_editor, Toast.LENGTH_LONG).show()
            }
        }
    }

    /* Hands a picked text file to a text editor, returns whether one took it */
    private fun openInEditor(uri: Uri): Boolean {
        // passing on write access that was never granted would throw a SecurityException
        val writeAccess: Boolean = requireContext().contentResolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
        // no fallback to VIEW: it also reaches apps that only show the file or import a copy
        val intent = Intent(Intent.ACTION_EDIT).apply {
            setDataAndType(uri, "text/plain")
            addFlags(if (writeAccess) READ_WRITE_FLAGS else Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching { startActivity(intent) }.isSuccess
    }

    /* Forgets the selected dictionary and releases the access to its file — the file itself stays untouched */
    private fun removeDictionary() {
        releaseFileAccess(PreferencesHelper.loadDictionaryUri())
        PreferencesHelper.removeDictionary()
        refreshDictionaryState()
    }

    /* Keeps access to a newly picked file (write access only if asked for and granted) and releases the access to the one it replaces */
    private fun replaceFileAccess(previousUri: String, uri: Uri, withWriteAccess: Boolean = false) {
        val resolver = requireContext().contentResolver
        if (previousUri.isNotEmpty() && previousUri != uri.toString()) releaseFileAccess(previousUri)
        // keep access to the new file across app restarts and reboots
        val writeAccessKept = withWriteAccess && runCatching {
            resolver.takePersistableUriPermission(uri, READ_WRITE_FLAGS)
        }.isSuccess
        if (!writeAccessKept) {
            runCatching {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    /* Releases a file's persistable grant so it does not leak (SAF caps persisted grants) */
    private fun releaseFileAccess(uriString: String) {
        runCatching {
            requireContext().contentResolver.releasePersistableUriPermission(Uri.parse(uriString), READ_WRITE_FLAGS)
        }
    }

    /* Reflects the stored model display name in the model file preference summary */
    private fun updateModelSummary() {
        val displayName = PreferencesHelper.loadModelDisplayName()
        modelFilePreference.summary =
            displayName.ifEmpty { getString(R.string.pref_model_file_summary_none) }
    }

    /* Reflects the stored dictionary display name in the dictionary file preference summary */
    private fun updateDictionarySummary() {
        val displayName = PreferencesHelper.loadDictionaryDisplayName()
        dictionaryFilePreference.summary =
            displayName.ifEmpty { getString(R.string.pref_dictionary_file_summary_none) }
    }

    /* Resolves a content URI's display name via OpenableColumns */
    private fun queryDisplayName(uri: Uri): String? {
        val projection = arrayOf(OpenableColumns.DISPLAY_NAME)
        return requireContext().contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else {
                null
            }
        }
    }

    /* Retrieves the app version name from the package manager */
    private fun getAppVersion(): String {
        val context = preferenceManager.context
        val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
        } else {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        return packageInfo.versionName ?: ""
    }

}
